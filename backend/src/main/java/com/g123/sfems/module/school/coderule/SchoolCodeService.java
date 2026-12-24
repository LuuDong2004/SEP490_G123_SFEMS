package com.g123.sfems.module.school.coderule;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.base.SchoolOwnedEntity;
import com.g123.sfems.domain.school.coderule.SchoolCodeRule;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.validation.FieldRule;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sinh mã cho phòng, khối nhà, cơ sở, cán bộ, tổ bộ môn theo quy tắc của từng trường ({@link SchoolCodeRule}) hoặc mặc
 * định. Không có bộ đếm: số kế tiếp = số lớn nhất đang có cùng ký hiệu đầu + 1, không nhỏ hơn số bắt đầu.
 */
@Service
public class SchoolCodeService {

    /** Các loại được sinh mã. Khoá là tên bảng, được ghép thẳng vào SQL nên phải là danh sách cố định. */
    public static final Map<String, String> TARGETS = new LinkedHashMap<>();

    static {
        TARGETS.put("rooms", "Phòng");
        TARGETS.put("buildings", "Khối nhà");
        TARGETS.put("campuses", "Cơ sở");
        TARGETS.put("staff", "Cán bộ, giáo viên");
        TARGETS.put("subject_teams", "Tổ bộ môn");
    }

    private static final Pattern SAFE_PREFIX = Pattern.compile("^[A-Za-z0-9._-]{0,20}$");

    private final SchoolCodeRuleRepository rules;
    private final SchoolService schools;
    private final JdbcTemplate jdbc;

    public SchoolCodeService(SchoolCodeRuleRepository rules, SchoolService schools, JdbcTemplate jdbc) {
        this.rules = rules;
        this.schools = schools;
        this.jdbc = jdbc;
    }

    /** Quy tắc đang áp cho một loại. {@code custom = false} là quy tắc mặc định. */
    public record Effective(String target, String label, String prefix, int numberLength, int startNumber, boolean custom) {
    }

    /** Quy tắc kèm mã kế tiếp, cho màn quản lý quy tắc. */
    public record RuleView(
            String target, String label, String prefix, int numberLength, int startNumber, boolean custom, String next) {
    }

    private RuleView view(Long schoolId, Effective e) {
        return new RuleView(e.target(), e.label(), e.prefix(), e.numberLength(), e.startNumber(), e.custom(),
                compute(schoolId, e.target()));
    }

    // ------------------------------------------------------------------ đọc / sửa quy tắc

    @Transactional(readOnly = true)
    public List<RuleView> rulesOf(Long schoolId) {
        schools.get(schoolId);
        Map<String, SchoolCodeRule> own = new LinkedHashMap<>();
        rules.findBySchoolId(schoolId).forEach(r -> own.put(r.getTarget(), r));
        return TARGETS.keySet().stream().map(t -> view(schoolId, effective(t, own.get(t)))).toList();
    }

    @Transactional
    public RuleView save(Long schoolId, String target, String prefix, Integer numberLength, Integer startNumber) {
        requireTarget(target);
        School school = schools.get(schoolId);
        String cleaned = prefix == null ? null : prefix.trim();
        if (cleaned != null && !SAFE_PREFIX.matcher(cleaned).matches()) {
            throw new FieldValidationException("prefix", "Ký hiệu chỉ gồm chữ không dấu, số và . _ - (tối đa 20 ký tự)");
        }
        int length = numberLength == null ? 2 : numberLength;
        if (length < 1 || length > 6) {
            throw new FieldValidationException("numberLength", "Độ dài phần số từ 1 đến 6");
        }
        int start = startNumber == null ? 1 : startNumber;
        if (start < 0) {
            throw new FieldValidationException("startNumber", "Số bắt đầu không được âm");
        }
        // Số bắt đầu không được dài hơn phần số, vd. phần số 2 chữ số mà bắt đầu từ 100.
        int top = (int) Math.pow(10, length) - 1;
        if (start > top) {
            throw new FieldValidationException("startNumber",
                    "Số bắt đầu tối đa %d với phần số %d chữ số".formatted(top, length));
        }
        // Mã sinh ra phải vừa độ dài ô mã của loại đó, không thì bị chặn lúc lưu bản ghi.
        int max = codeMax(target);
        int used = (cleaned == null ? 0 : cleaned.length()) + length;
        if (used > max) {
            throw new FieldValidationException("prefix", "Ký hiệu cộng phần số dài %d ký tự — mã %s tối đa %d ký tự"
                    .formatted(used, TARGETS.get(target).toLowerCase(Locale.ROOT), max));
        }
        SchoolCodeRule rule = rules.findBySchoolIdAndTarget(schoolId, target).orElseGet(SchoolCodeRule::new);
        rule.setSchool(school);
        rule.setTarget(target);
        rule.setPrefix(cleaned == null || cleaned.isEmpty() ? null : cleaned);
        rule.setNumberLength(length);
        rule.setStartNumber(start);
        rules.saveAndFlush(rule);
        return view(schoolId, effective(target, rule));
    }

    /** Xoá quy tắc riêng, trường quay về quy tắc mặc định. */
    @Transactional
    public RuleView reset(Long schoolId, String target) {
        requireTarget(target);
        schools.get(schoolId);
        rules.findBySchoolIdAndTarget(schoolId, target).ifPresent(rules::delete);
        rules.flush();
        return view(schoolId, effective(target, null));
    }

    // ------------------------------------------------------------------ cấp mã

    /** Mã kế tiếp để điền sẵn form, không giữ chỗ. */
    @Transactional(readOnly = true)
    public String next(Long schoolId, String target) {
        requireTarget(target);
        schools.get(schoolId);
        return compute(schoolId, target);
    }

    /**
     * Mã sẽ lưu cho bản ghi mới. Để trống thì cấp mã kế tiếp, nhập mã đã có trong trường thì báo trùng kèm mã còn
     * trống.
     */
    public String resolveOnCreate(SchoolOwnedEntity item, String requested) {
        String target = targetOf(item);
        if (target == null || item.getSchool() == null) {
            return requested;
        }
        Long schoolId = item.getSchool().getId();
        // Khoá theo (loại, trường) tới hết giao dịch, để hai lần tạo song song không cùng tính ra một số.
        jdbc.queryForList("SELECT 1 FROM pg_advisory_xact_lock(hashtext(?), ?)", Integer.class,
                "school_code:" + target, Math.toIntExact(schoolId));
        String fresh = compute(schoolId, target);
        if (fresh == null) {
            return requested;
        }
        if (requested == null || requested.isBlank()) {
            return fresh;
        }
        boolean taken = codesStartingWith(schoolId, target, requested.trim()).stream()
                .anyMatch(c -> c.equalsIgnoreCase(requested.trim()));
        if (taken) {
            throw new FieldValidationException("code",
                    "Mã %s đã có trong trường — mã kế tiếp còn trống là %s.".formatted(requested.trim(), fresh));
        }
        return requested;
    }

    private String compute(Long schoolId, String target) {
        Effective rule = effective(target, rules.findBySchoolIdAndTarget(schoolId, target).orElse(null));
        String prefix = nullToEmpty(rule.prefix());
        int next = Math.max(rule.startNumber(), maxNumber(schoolId, target, prefix) + 1);
        return prefix + pad(next, rule.numberLength());
    }

    private int maxNumber(Long schoolId, String target, String prefix) {
        Pattern tail = Pattern.compile("^" + Pattern.quote(prefix.toUpperCase(Locale.ROOT)) + "(\\d{1,9})$");
        int max = 0;
        for (String code : codesStartingWith(schoolId, target, prefix)) {
            Matcher m = tail.matcher(code);
            if (m.matches()) {
                max = Math.max(max, Integer.parseInt(m.group(1)));
            }
        }
        return max;
    }

    private List<String> codesStartingWith(Long schoolId, String target, String prefix) {
        // target chỉ là một trong các tên bảng cố định của TARGETS nên ghép thẳng vào SQL được.
        return jdbc.queryForList(
                "SELECT upper(code) FROM " + target + " WHERE school_id = ? AND upper(code) LIKE ? ESCAPE '\\'",
                String.class,
                schoolId,
                escapeLike(prefix.toUpperCase(Locale.ROOT)) + "%");
    }

    // ------------------------------------------------------------------ mặc định

    private Effective effective(String target, SchoolCodeRule own) {
        String label = TARGETS.get(target);
        if (own != null) {
            return new Effective(target, label, own.getPrefix(), own.getNumberLength(), own.getStartNumber(), true);
        }
        return switch (target) {
            case "rooms" -> new Effective(target, label, "PH", 4, 1, false);
            case "buildings" -> new Effective(target, label, "NHA-", 2, 1, false);
            case "campuses" -> new Effective(target, label, "CS", 2, 1, false);
            case "subject_teams" -> new Effective(target, label, "TO", 2, 1, false);
            default -> new Effective(target, label, "CB", 4, 1, false);
        };
    }

    private static String targetOf(SchoolOwnedEntity item) {
        Table table = item.getClass().getAnnotation(Table.class);
        String name = table == null ? null : table.name();
        return name != null && TARGETS.containsKey(name) ? name : null;
    }

    /** Độ dài tối đa của mã theo từng loại, phải khớp form và service của loại đó. */
    public static int codeMax(String target) {
        return switch (target) {
            case "rooms", "staff" -> 20;
            default -> FieldRule.CODE.max();
        };
    }

    private static void requireTarget(String target) {
        if (!TARGETS.containsKey(target)) {
            throw new FieldValidationException("target", "Loại này không có quy tắc mã của trường");
        }
    }

    private static String pad(int n, int length) {
        String s = String.valueOf(n);
        return s.length() >= length ? s : "0".repeat(length - s.length()) + s;
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
