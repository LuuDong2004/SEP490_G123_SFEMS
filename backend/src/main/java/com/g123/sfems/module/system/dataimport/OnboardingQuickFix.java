package com.g123.sfems.module.system.dataimport;

import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.enums.StaffPosition;
import com.g123.sfems.domain.catalog.originsource.OriginRule;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.g123.sfems.shared.validation.FieldRule;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * "Sửa nhanh" ở vùng chờ nhập dữ liệu: gợi ý cách sửa theo luật cho các lỗi thường gặp (mã trùng hoặc sai dạng, phòng viết
 * khác hoặc còn thiếu, năm ghi "2019-2020", giá trị ngoài danh sách…).
 *
 * <p>Lớp này chỉ trả gợi ý. Người dùng xem, sửa rồi nhận thì giao diện gọi API sửa dòng như sửa tay. Gợi ý không chắc mang cờ
 * {@code review} để không tích sẵn.
 */
@Service
public class OnboardingQuickFix {

    /** Ô giả: nhận gợi ý này là bỏ dòng, không sửa ô nào. */
    public static final String SKIP = "_skip";
    /** Ô giả: dòng được giữ nguyên trong nhóm trùng mã, chỉ để hộp gợi ý hiện đủ nhóm. Áp dụng thì không làm gì. */
    public static final String KEEP = "_keep";

    private static final Pattern CODE = Pattern.compile("^[A-Za-z0-9._-]+$");
    private static final Pattern YEAR = Pattern.compile("(19|20)\\d{2}");
    /** Các trang có cột "Mã phòng" tham chiếu sang trang Phòng. */
    private static final Set<OnboardingSheet> ROOM_REFS = Set.of(OnboardingSheet.EQUIPMENT,
            OnboardingSheet.EQUIPMENT_OUTSIDE, OnboardingSheet.CLASS);

    /** Phòng nên thêm vào trang Phòng vì có dòng đang dùng mã đó. Khối nhà, tầng, loại phòng chép từ {@code basedOn}. */
    public record NewRoom(String code, String building, String floor, String roomType, String basedOn, int usedBy) {
    }

    /**
     * Một gợi ý sửa.
     *
     * @param fieldLabel tên ô khi gợi ý sửa dòng của trang khác, còn lại null
     * @param rowNo      số dòng khi gợi ý sửa dòng của trang khác, còn lại null
     * @param review     chỉ là phỏng đoán nên không tích sẵn
     * @param options    các giá trị hợp lệ của ô nếu ô chỉ nhận một danh sách
     */
    public record Suggestion(long rowId, String field, String from, String to, String reason, String fieldLabel,
            Integer rowNo, boolean review, List<String> options) {

        public Suggestion(long rowId, String field, String from, String to, String reason) {
            this(rowId, field, from, to, reason, null, null, false, List.of());
        }
    }

    public record Result(List<Suggestion> suggestions, List<NewRoom> newRooms) {
    }

    /** Một mã khối nhà trên trang Phòng khớp với một dòng của trang Khối nhà. */
    private record BuildingAlias(OnboardingService.StagedRow building, String code, List<Long> rooms) {
    }

    private static final List<String> FACILITY_CONDITIONS = List.of("Tốt", "Bình thường", "Cần sửa chữa", "Xuống cấp", "Hư hỏng nặng");
    private static final List<String> EQUIPMENT_CONDITIONS = List.of("Tốt", "Trung bình", "Kém");
    private static final Pattern DAMAGE_WORDS = Pattern.compile("THAM|DOT|NUT|BONG|ROP|MOC|XUONG_CAP");
    private static final Pattern BROKEN_WORDS = Pattern.compile("HU_NANG|HU_HONG|HONG_NANG|KHONG_SU_DUNG|NGUY_HIEM|SAP");
    /** Hoá chất thường ở thể lỏng theo tên. Còn lại (muối, kim loại, bột) tính theo gam. */
    private static final Pattern LIQUID_WORDS = Pattern.compile(
            "^(DUNG_DICH|NUOC|AXIT|ACID|THUOC_THU|AXETON|CON_|ETANOL|ETHANOL)");
    /** Không đo bằng khối lượng hay thể tích, để người dùng tự chọn đơn vị. */
    private static final Pattern COUNTED_WORDS = Pattern.compile("^GIAY_");

    private final OnboardingService onboarding;
    private final JdbcTemplate jdbc;

    public OnboardingQuickFix(OnboardingService onboarding, JdbcTemplate jdbc) {
        this.onboarding = onboarding;
        this.jdbc = jdbc;
    }

    public Result fixes(long batchId, String sheetKey) {
        OnboardingSheet sheet = OnboardingSheet.of(sheetKey);
        if (sheet == null) {
            return new Result(List.of(), List.of());
        }
        // `rows` kiểm luôn phạm vi người gọi, không thấy lô thì trả 404.
        List<OnboardingService.StagedRow> rows = onboarding.rows(batchId, sheet.key()).stream().filter(r -> !r.skipped()).toList();
        List<Suggestion> out = new ArrayList<>();
        Set<String> taken = new HashSet<>();

        boolean hasCode = sheet.columns().stream().anyMatch(c -> c.key().equals("code"));
        if (hasCode) {
            rows.forEach(r -> {
                String c = r.data().get("code");
                if (c != null) {
                    taken.add(c.trim().toUpperCase());
                }
            });
            // Mã học sinh chỉ duy nhất trong một lớp, hai lớp cùng mã không phải trùng.
            codeFixes(rows, taken, out, sheet == OnboardingSheet.STUDENT
                    ? r -> Objects.toString(r.data().get("class"), "").trim().toUpperCase() + "|" : r -> "");
        }

        if (sheet == OnboardingSheet.BUILDING || sheet == OnboardingSheet.ROOM) {
            buildingFixes(batchId, sheet, out);
        }

        for (OnboardingService.StagedRow r : rows) {
            for (OnboardingValidator.Message m : r.messages()) {
                if (!"error".equals(m.level())) {
                    continue;
                }
                if ("condition".equals(m.field())) {
                    conditionFix(sheet, r, out);
                } else if ("unit".equals(m.field()) && m.text().startsWith("Hoá chất ngoài danh mục")) {
                    out.add(chemicalUnitFix(r));
                } else if ("roomType".equals(m.field())) {
                    roomTypeFix(r, out);
                } else if ("funding".equals(m.field())) {
                    out.add(fundingFix(r));
                } else if (("manager".equals(m.field()) || "teacher".equals(m.field())) && m.text().startsWith("Không có cán bộ")) {
                    String v = Objects.toString(r.data().get(m.field()), "").trim();
                    out.add(new Suggestion(r.id(), m.field(), v, "",
                            "Không có cán bộ mã \"" + v + "\" — để trống, khai sau"));
                } else if ("year".equals(m.field()) && sheet == OnboardingSheet.CLASS) {
                    // Bộ kiểm đã đọc được mọi cách ghi năm học. Còn lỗi nghĩa là năm học chưa có trên hệ thống, nên không
                    // lấy "năm đầu" như cột năm sử dụng.
                    continue;
                } else if ("year".equals(m.field())) {
                    String v = Objects.toString(r.data().get("year"), "");
                    Matcher y = YEAR.matcher(v);
                    if (y.find() && !y.group().equals(v.trim())) {
                        out.add(new Suggestion(r.id(), "year", v, y.group(), "Lấy năm đầu tiên trong \"" + v + "\""));
                    }
                } else if ("phone".equals(m.field())) {
                    String v = Objects.toString(r.data().get("phone"), "");
                    String to = phoneFix(v);
                    if (to != null && !to.equals(v.trim())) {
                        out.add(new Suggestion(r.id(), "phone", v, to, PHONE_FIX));
                    }
                } else if (sheet == OnboardingSheet.STAFF && "type".equals(m.field())) {
                    out.add(staffTypeFix(r));
                } else if (sheet == OnboardingSheet.STAFF && "position".equals(m.field())) {
                    Suggestion s = staffPositionFix(r, m.text());
                    if (s != null) {
                        out.add(s);
                    }
                } else if (sheet == OnboardingSheet.STAFF && "subjects".equals(m.field())
                        && m.text().startsWith("Cán bộ không mang môn")) {
                    out.add(new Suggestion(r.id(), "type", Objects.toString(r.data().get("type"), ""), TEACHER,
                            "Có môn giảng dạy nên là Giáo viên (hoặc xoá môn nếu đúng là cán bộ)", null, null, true,
                            STAFF_TYPES));
                } else if ("email".equals(m.field())) {
                    String v = Objects.toString(r.data().get("email"), "");
                    String to = emailFix(v);
                    if (to != null && !to.equals(v.trim())) {
                        out.add(new Suggestion(r.id(), "email", v, to, EMAIL_FIX));
                    }
                } else if ("quantity".equals(m.field()) && m.text().startsWith("Số lượng phải lớn hơn 0")) {
                    out.add(new Suggestion(r.id(), SKIP, Objects.toString(r.data().get("quantity"), ""), "Bỏ dòng",
                            "Số lượng bằng 0 — không còn thiết bị này"));
                }
            }
        }

        if (sheet == OnboardingSheet.ROOM) {
            followRenames(batchId, rows, out, OnboardingSheet.EQUIPMENT, "room", "Mã phòng ở trang Thiết bị");
            followRenames(batchId, rows, out, OnboardingSheet.EQUIPMENT_OUTSIDE, "room", "Mã phòng ở trang Thiết bị ngoài danh mục");
            followRenames(batchId, rows, out, OnboardingSheet.CLASS, "room", "Mã phòng ở trang Lớp học");
        } else if (sheet == OnboardingSheet.BUILDING) {
            followRenames(batchId, rows, out, OnboardingSheet.ROOM, "building", "Mã khối nhà ở trang Phòng");
        }
        List<NewRoom> newRooms = ROOM_REFS.contains(sheet) ? roomRefFixes(batchId, rows, out) : List.of();
        // Mỗi ô chỉ giữ gợi ý đầu tiên.
        Set<String> seen = new HashSet<>();
        out.removeIf(s -> !SKIP.equals(s.field()) && !KEEP.equals(s.field()) && s.rowNo() == null
                && !seen.add(s.rowId() + "|" + s.field()));
        return new Result(out, newRooms);
    }


    static final String TEACHER = "Giáo viên";
    static final String STAFF_MEMBER = "Cán bộ";
    private static final List<String> STAFF_TYPES = List.of(TEACHER, STAFF_MEMBER);
    private static final List<String> POSITIONS = Arrays.stream(StaffPosition.values())
            .map(StaffPosition::label).toList();
    private static final Pattern TEACHER_WORDS = Pattern.compile("(^|_)(GV|GVBM|GVCN|GIAO_VIEN|GIANG_VIEN|TEACHER)(_|$)");
    private static final Pattern STAFF_WORDS = Pattern.compile("(^|_)(CB|CBQL|CBNV|NV|CAN_BO|NHAN_VIEN|KE_TOAN|VAN_THU"
            + "|THU_VIEN|THU_KHO|THIET_BI|Y_TE|BAO_VE|PHUC_VU|LAO_CONG|TAP_VU|QUAN_LY|HIEU_TRUONG|HIEU_PHO|STAFF)(_|$)");

    /** Loại cán bộ ghi khác "Giáo viên", "Cán bộ": đoán theo chữ. Không được thì có môn dạy là giáo viên, và cần xem lại. */
    private static Suggestion staffTypeFix(OnboardingService.StagedRow r) {
        String v = Objects.toString(r.data().get("type"), "");
        String f = ImportValues.fold(v);
        String to = TEACHER_WORDS.matcher(f).find() ? TEACHER : STAFF_WORDS.matcher(f).find() ? STAFF_MEMBER : null;
        boolean guess = to == null;
        if (guess) {
            boolean teaches = r.data().get("mainSubject") != null || r.data().get("subjects") != null;
            to = teaches ? TEACHER : STAFF_MEMBER;
        }
        return new Suggestion(r.id(), "type", v, to, guess
                ? "Loại chỉ nhận Giáo viên hoặc Cán bộ — đoán theo cột môn, xem lại"
                : "Loại chỉ nhận Giáo viên hoặc Cán bộ — \"" + v + "\" là " + to.toLowerCase(), null, null, guess,
                STAFF_TYPES);
    }

    /** Chức vụ ghi tắt (HT, PHT…) thì đưa về tên trong danh sách. Chức vụ không hợp với loại cán bộ thì gợi ý đổi loại. */
    private static Suggestion staffPositionFix(OnboardingService.StagedRow r, String error) {
        String v = Objects.toString(r.data().get("position"), "");
        String type = Objects.toString(r.data().get("type"), "");
        if (error.contains("chỉ dành cho Giáo viên")) {
            return new Suggestion(r.id(), "type", type, TEACHER, "Chức vụ " + v + " là của giáo viên — đổi loại thành "
                    + "Giáo viên", null, null, true, STAFF_TYPES);
        }
        if (error.startsWith("Giáo viên không mang chức vụ")) {
            return new Suggestion(r.id(), "type", type, STAFF_MEMBER, "Chức vụ " + v + " không phải của giáo viên — đổi "
                    + "loại thành Cán bộ", null, null, true, STAFF_TYPES);
        }
        if (!error.contains("không hợp lệ")) {
            return null;
        }
        String to = staffPosition(v);
        boolean guess = to == null;
        return new Suggestion(r.id(), "position", v, guess ? StaffPosition.KHAC.label() : to, guess
                ? "Chức vụ không có trong danh sách — chọn đúng chức vụ, không rõ thì Khác"
                : "Chức vụ ghi tắt / khác tên — đưa về tên trong danh sách", null, null, guess, POSITIONS);
    }

    /** Tên chức vụ trong danh sách theo cách ghi thường gặp, {@code null} khi không đoán được. */
    static String staffPosition(String text) {
        String f = "_" + ImportValues.fold(text) + "_";
        StaffPosition p = hasWord(f, "PHO_HIEU_TRUONG", "PHT", "HIEU_PHO") ? StaffPosition.PHO_HIEU_TRUONG
                : hasWord(f, "HIEU_TRUONG", "HT") ? StaffPosition.HIEU_TRUONG
                : hasWord(f, "TO_TRUONG", "TT", "TTCM", "TO_PHO") ? StaffPosition.TO_TRUONG
                : f.contains("_THIET_BI_") ? StaffPosition.CAN_BO_THIET_BI
                : f.contains("_THU_VIEN_") ? StaffPosition.NHAN_VIEN_THU_VIEN
                : f.contains("_KE_TOAN_") ? StaffPosition.KE_TOAN
                : f.contains("_THU_KHO_") ? StaffPosition.THU_KHO
                : f.contains("_VAN_THU_") ? StaffPosition.VAN_THU
                : hasWord(f, "GV", "GVBM", "GVCN", "GIAO_VIEN") ? StaffPosition.GIAO_VIEN
                : hasWord(f, "NV", "NHAN_VIEN", "BAO_VE", "Y_TE", "PHUC_VU", "LAO_CONG", "TAP_VU") ? StaffPosition.NHAN_VIEN
                : null;
        return p == null ? null : p.label();
    }

    /**
     * Chuỗi {@code wrapped} có một trong các cụm {@code words} đứng riêng giữa hai dấu "_" không.
     * Dùng {@code contains} thay cho regex để tránh thử lui chậm trên chuỗi dài.
     */
    private static boolean hasWord(String wrapped, String... words) {
        for (String w : words) {
            if (wrapped.contains("_" + w + "_")) {
                return true;
            }
        }
        return false;
    }

    /** Tên đã chuẩn hoá có chữ KHO đứng riêng không. */
    private static boolean namesStore(String normalized) {
        return hasWord("_" + normalized + "_", "KHO");
    }

    /**
     * Phần chữ trong cặp ngoặc cuối, {@code null} khi không có hoặc chuỗi có xuống dòng. Dùng {@code lastIndexOf} thay cho regex
     * để tránh thử lui chậm.
     */
    private static String parenthesized(String v) {
        if (v.chars().anyMatch(OnboardingQuickFix::lineBreak)) {
            return null;
        }
        int close = v.lastIndexOf(')');
        int open = close < 2 ? -1 : v.lastIndexOf('(', close - 2);
        return open < 0 ? null : v.substring(open + 1, close);
    }

    private static final String EMAIL_FIX = "Email có dấu cách, chữ hoa, chữ có dấu hoặc dấu phẩy — đưa về dạng chuẩn";
    private static final Pattern EMAIL = Pattern.compile("^[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}$");

    /** Sửa email có dấu cách, chữ hoa, chữ có dấu hoặc dấu phẩy thay dấu chấm. {@code null} khi sửa xong vẫn không hợp lệ. */
    static String emailFix(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = Normalizer.normalize(raw, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').replaceAll("\\s+", "").replace(',', '.')
                .toLowerCase(java.util.Locale.ROOT);
        s = StringUtils.trimTrailingCharacter(s, '.');
        return EMAIL.matcher(s).matches() ? s : null;
    }

    /**
     * Trang Phòng ghi mã khối nhà không có, trong khi trang Khối nhà có khối viết gần giống (KA và Khu A). Gợi ý đổi mã ở trang
     * Khối nhà, vì chỉ sửa một dòng là hết lỗi cho mọi phòng.
     */
    private void buildingFixes(long batchId, OnboardingSheet sheet, List<Suggestion> out) {
        List<OnboardingService.StagedRow> buildings = onboarding.rows(batchId, OnboardingSheet.BUILDING.key()).stream()
                .filter(r -> !r.skipped() && r.data().get("code") != null).toList();
        List<OnboardingService.StagedRow> rooms = onboarding.rows(batchId, OnboardingSheet.ROOM.key()).stream()
                .filter(r -> !r.skipped()).toList();
        List<BuildingAlias> aliases = buildingAliases(buildings, rooms);
        String reason = "Trang Phòng ghi mã khối nhà khác trang Khối nhà — đổi mã khối nhà cho khớp";
        for (BuildingAlias a : aliases) {
            OnboardingService.StagedRow b = a.building();
            String from = b.data().get("code").trim();
            if (sheet == OnboardingSheet.BUILDING) {
                // Thay gợi ý chuẩn hoá ("Khu A" thành "Khu-A"), vì chuẩn hoá xong phòng vẫn không khớp.
                out.removeIf(s -> s.rowId() == b.id() && "code".equals(s.field()));
                out.add(new Suggestion(b.id(), "code", from, a.code(), reason));
            } else {
                out.add(new Suggestion(b.id(), "code", from, a.code(),
                        "%s (%d phòng hết lỗi)".formatted(reason, aliases.stream().mapToInt(x -> x.rooms().size()).sum()),
                        "Mã khối nhà", b.rowNo(), false, List.of()));
            }
        }
    }

    /**
     * Đổi mã ở trang này thì các dòng trang khác đang ghi mã cũ phải đổi theo, nếu không sẽ sinh lỗi "không có phòng". Một mã cũ
     * tách thành nhiều mã thì chọn phòng có chữ "kho" trong tên, không có thì chọn phòng đầu và để người dùng xem lại.
     */
    private void followRenames(long batchId, List<OnboardingService.StagedRow> rows, List<Suggestion> out,
            OnboardingSheet other, String field, String fieldLabel) {
        Map<Long, OnboardingService.StagedRow> byId = rows.stream()
                .collect(Collectors.toMap(OnboardingService.StagedRow::id, r -> r));
        Map<String, List<Suggestion>> renamed = new LinkedHashMap<>();
        for (Suggestion s : out) {
            if ("code".equals(s.field()) && byId.containsKey(s.rowId()) && !s.from().equals(s.to())) {
                renamed.computeIfAbsent(s.from(), k -> new ArrayList<>()).add(s);
            }
        }
        if (renamed.isEmpty()) {
            return;
        }
        List<Suggestion> follow = new ArrayList<>();
        for (OnboardingService.StagedRow r : onboarding.rows(batchId, other.key())) {
            String value = Objects.toString(r.data().get(field), "").trim();
            List<Suggestion> targets = renamed.get(value);
            if (r.skipped() || targets == null) {
                continue;
            }
            List<Suggestion> stores = targets.stream()
                    .filter(t -> namesStore(OnboardingValidator.norm(
                            Objects.toString(byId.get(t.rowId()).data().get("name"), ""))))
                    .toList();
            boolean sure = targets.size() == 1 || stores.size() == 1;
            String to = (stores.size() == 1 ? stores.get(0) : targets.get(0)).to();
            follow.add(new Suggestion(r.id(), field, value, to,
                    "%s: các dòng đang ghi mã cũ \"%s\"".formatted(fieldLabel, value), fieldLabel, r.rowNo(), !sure, List.of()));
        }
        out.addAll(follow);
    }

    /** Hoá chất ngoài danh mục thiếu đơn vị: thể lỏng gợi ý Mililít, còn lại Gam, loại đếm được thì để người dùng chọn. */
    private Suggestion chemicalUnitFix(OnboardingService.StagedRow r) {
        List<String> units = jdbc.queryForList("SELECT name FROM units WHERE active ORDER BY name", String.class);
        String kind = chemicalUnit(Objects.toString(r.data().get("name"), ""));
        if (kind == null) {
            return new Suggestion(r.id(), "unit", "", "", "Chưa có đơn vị tính — chọn đơn vị", null, null, true, units);
        }
        String to = units.stream().filter(u -> OnboardingValidator.fold(u).equals(OnboardingValidator.fold(kind))).findFirst().orElse("");
        return new Suggestion(r.id(), "unit", "", to,
                "Hoá chất chưa có đơn vị tính — theo tên gợi ý " + kind + ", xem lại số lượng có đúng đơn vị này không",
                null, null, to.isEmpty(), units);
    }

    /** Đơn vị gợi ý theo tên hoá chất, {@code null} khi không đoán được. */
    static String chemicalUnit(String name) {
        String f = OnboardingValidator.fold(name.strip());
        if (COUNTED_WORDS.matcher(f).find()) {
            return null;
        }
        return LIQUID_WORDS.matcher(f).find() ? "Mililít" : "Gam";
    }

    /** Ghép mã lạ trên trang Phòng với khối nhà, chỉ khi khớp đúng một khối và khối đó chưa ghép với mã khác. */
    private static List<BuildingAlias> buildingAliases(List<OnboardingService.StagedRow> buildings, List<OnboardingService.StagedRow> rooms) {
        Set<String> known = buildings.stream().map(b -> b.data().get("code").trim().toUpperCase()).collect(Collectors.toSet());
        Map<String, List<Long>> unknown = new LinkedHashMap<>();
        for (OnboardingService.StagedRow r : rooms) {
            String ref = Objects.toString(r.data().get("building"), "").trim();
            boolean error = r.messages().stream().anyMatch(m -> "error".equals(m.level()) && "building".equals(m.field()));
            if (error && !ref.isEmpty() && !known.contains(ref.toUpperCase())) {
                unknown.computeIfAbsent(ref, k -> new ArrayList<>()).add(r.id());
            }
        }
        List<BuildingAlias> out = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        unknown.forEach((ref, ids) -> {
            List<OnboardingService.StagedRow> hits = buildings.stream()
                    .filter(b -> sameBuilding(ref, b.data().get("code")) || sameBuilding(ref, b.data().get("name"))).toList();
            if (hits.size() == 1 && CODE.matcher(ref).matches() && used.add(hits.get(0).id())) {
                out.add(new BuildingAlias(hits.get(0), ref, ids));
            }
        });
        return out;
    }

    /** "KA" khớp "Khu A" (chữ đầu các từ), "Khu-A" khớp "Khu A" (chỉ khác dấu). */
    static boolean sameBuilding(String ref, String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String wanted = key(ref);
        if (wanted.equals(key(text))) {
            return true;
        }
        String initials = Arrays.stream(normalizeCode(text).split("[^A-Za-z0-9]+"))
                .filter(w -> !w.isEmpty()).map(w -> w.substring(0, 1)).collect(Collectors.joining());
        return initials.length() >= 2 && wanted.equals(initials.toUpperCase());
    }

    /** Hiện trạng, tình trạng ghi theo mô tả thì đưa về giá trị trong danh sách, mô tả chép sang ghi chú để không mất. */
    private static void conditionFix(OnboardingSheet sheet, OnboardingService.StagedRow r, List<Suggestion> out) {
        String v = Objects.toString(r.data().get("condition"), "").trim();
        boolean equipment = sheet.equipment();
        String to = equipment ? equipmentCondition(v) : facilityCondition(v);
        if (to == null) {
            return;
        }
        String label = equipment ? "Tình trạng" : "Hiện trạng";
        out.add(new Suggestion(r.id(), "condition", v, to, label + " ghi ngoài danh sách — đưa về giá trị của hệ thống",
                null, null, false, equipment ? EQUIPMENT_CONDITIONS : FACILITY_CONDITIONS));
        if (!equipment && Objects.toString(r.data().get("note"), "").isBlank()) {
            String inside = parenthesized(v);
            String note = inside == null ? v : inside.trim();
            out.add(new Suggestion(r.id(), "note", "", note, "Giữ mô tả " + label.toLowerCase() + " vào ghi chú"));
        }
    }

    static String facilityCondition(String text) {
        String f = OnboardingValidator.fold(text);
        if (BROKEN_WORDS.matcher(f).find()) {
            return "Hư hỏng nặng";
        }
        if (DAMAGE_WORDS.matcher(f).find()) {
            return f.contains("NANG") ? "Xuống cấp" : "Cần sửa chữa";
        }
        return f.startsWith("TOT") ? "Tốt" : f.startsWith("BINH_THUONG") ? "Bình thường" : null;
    }

    static String equipmentCondition(String text) {
        String f = OnboardingValidator.fold(text);
        return BROKEN_WORDS.matcher(f).find() || f.startsWith("HU") || f.startsWith("HONG") ? "Kém" : f.startsWith("TOT") ? "Tốt" : null;
    }

    /** Tìm loại phòng có chung từ khoá với chữ đã ghi (bỏ chữ "phòng"), ví dụ "Phòng Kho" thành "Nhà kho". */
    private void roomTypeFix(OnboardingService.StagedRow r, List<Suggestion> out) {
        String v = Objects.toString(r.data().get("roomType"), "").trim();
        List<String> types = jdbc.queryForList("SELECT name FROM room_types WHERE active AND school_id IS NULL ORDER BY name",
                String.class);
        Set<String> words = Arrays.stream(OnboardingValidator.fold(v).split("_+"))
                .filter(w -> w.length() > 1 && !"PHONG".equals(w)).collect(Collectors.toSet());
        List<String> hits = types.stream()
                .filter(t -> Arrays.stream(OnboardingValidator.fold(t).split("_+")).anyMatch(words::contains)).toList();
        out.add(new Suggestion(r.id(), "roomType", v, hits.size() == 1 ? hits.get(0) : "",
                "Loại phòng ghi ngoài danh mục — chọn loại đúng", null, null, hits.size() != 1, types));
    }

    /**
     * Nguồn kinh phí ngoài danh sách. Nguồn hình thành cho phép thì ghi "Chưa xác định nguồn". Không cho phép thì chỉ là phỏng
     * đoán, để người dùng chọn lại.
     */
    private static Suggestion fundingFix(OnboardingService.StagedRow r) {
        String v = Objects.toString(r.data().get("funding"), "").trim();
        String originText = OnboardingValidator.fold(Objects.toString(r.data().get("origin"), ""));
        OriginRule origin = Arrays.stream(OriginRule.values())
                // So theo tên hoặc theo mã, để tệp ghi tên cũ "Mua sắm" (mã MUA_SAM) vẫn nhận ra.
                .filter(o -> OnboardingValidator.fold(o.label()).equals(originText) || o.name().equals(originText))
                .findFirst().orElse(null);
        List<String> options = (origin == null ? Arrays.asList(FundingSource.values()) : origin.fundingSources()).stream()
                .map(FundingSource::label).toList();
        if (origin == null || origin.allows(FundingSource.UNDETERMINED)) {
            return new Suggestion(r.id(), "funding", v, FundingSource.UNDETERMINED.label(),
                    "Nguồn kinh phí \"" + v + "\" không có trong danh sách — ghi chưa xác định", null, null, false,
                    origin == null ? options : append(options, FundingSource.UNDETERMINED.label()));
        }
        String guess = options.contains(FundingSource.REVENUE.label()) ? FundingSource.REVENUE.label() : options.get(0);
        return new Suggestion(r.id(), "funding", v, guess,
                "Nguồn kinh phí \"" + v + "\" không có trong danh sách — chọn nguồn đúng cho " + origin.label(), null, null, true, options);
    }

    private static List<String> append(List<String> list, String value) {
        List<String> out = new ArrayList<>(list);
        if (!out.contains(value)) {
            out.add(value);
        }
        return out;
    }

    /**
     * Sửa mã sai dạng và mã trùng. Trong một nhóm cùng mã:
     * <ul>
     *   <li>các dòng giống hệt nhau là nhập thừa: giữ dòng đầu, bỏ các dòng còn lại</li>
     *   <li>các dòng khác nhau là nhiều thứ dùng chung mã: thêm hậu tố "-1", "-2"…, tránh mã đã có</li>
     * </ul>
     * Dòng được giữ nguyên cũng có một gợi ý ({@link #KEEP}) để hộp gợi ý hiện đủ cả nhóm.
     */
    private static void codeFixes(List<OnboardingService.StagedRow> rows, Set<String> taken, List<Suggestion> out,
            java.util.function.Function<OnboardingService.StagedRow, String> scope) {
        Map<String, List<OnboardingService.StagedRow>> groups = new LinkedHashMap<>();
        Map<Long, String> target = new HashMap<>();
        for (OnboardingService.StagedRow r : rows) {
            String c = r.data().get("code");
            if (c == null || c.isBlank()) {
                continue;
            }
            // Chỉ chuẩn hoá khi bộ kiểm báo sai dạng, vì tên lớp (6A1, 10CĐIA) được phép có chữ có dấu.
            boolean badFormat = r.messages().stream().anyMatch(m -> "code".equals(m.field()) && m.text().contains("chỉ gồm"));
            String fixed = badFormat ? normalizeCode(c) : c.trim();
            if (fixed.isEmpty()) {
                continue;
            }
            target.put(r.id(), fixed);
            groups.computeIfAbsent(scope.apply(r) + fixed.toUpperCase(), k -> new ArrayList<>()).add(r);
        }
        for (List<OnboardingService.StagedRow> group : groups.values()) {
            OnboardingService.StagedRow head = group.get(0);
            String code = head.data().get("code").trim();
            if (group.size() == 1) {
                String to = target.get(head.id());
                if (!to.equals(code)) {
                    out.add(new Suggestion(head.id(), "code", code, to, BAD_FORMAT));
                }
                continue;
            }
            String reason = "Mã \"" + code + "\" lặp lại ở các dòng "
                    + group.stream().map(g -> String.valueOf(g.rowNo())).collect(Collectors.joining(", "));
            // Gom các dòng giống hệt nhau, dòng đầu mỗi cụm được giữ.
            Map<String, OnboardingService.StagedRow> firstOf = new LinkedHashMap<>();
            List<OnboardingService.StagedRow> extras = new ArrayList<>();
            for (OnboardingService.StagedRow r : group) {
                if (firstOf.putIfAbsent(sameness(r), r) != null) {
                    extras.add(r);
                }
            }
            List<OnboardingService.StagedRow> keep = new ArrayList<>(firstOf.values());
            for (int i = 0; i < keep.size(); i++) {
                OnboardingService.StagedRow r = keep.get(i);
                String from = r.data().get("code").trim();
                String to = target.get(r.id());
                if (keep.size() > 1) {
                    // Nhiều thứ khác nhau cùng một mã: mỗi cái một mã riêng.
                    String base = to;
                    int n = i + 1;
                    do {
                        to = base + "-" + n++;
                    } while (taken.contains(to.toUpperCase()));
                    taken.add(to.toUpperCase());
                }
                out.add(new Suggestion(r.id(), to.equals(from) ? KEEP : "code", from, to, reason));
            }
            for (OnboardingService.StagedRow r : extras) {
                OnboardingService.StagedRow same = firstOf.get(sameness(r));
                out.add(new Suggestion(r.id(), SKIP, r.data().get("code").trim(),
                        "Giống hệt dòng " + same.rowNo(), reason));
            }
        }
    }

    private static final String PHONE_FIX = "Số điện thoại mất số 0 đầu (Excel bỏ số 0) hoặc ghi 84… — đưa về dạng 0…";

    /**
     * Sửa số điện thoại bị Excel bỏ số 0 đầu ("912345678" thành "0912345678") hoặc ghi "84…". Không ra số hợp lệ thì trả null.
     */
    static String phoneFix(String raw) {
        String d = raw.replaceAll("[^0-9+]", "");
        if (d.startsWith("+84")) {
            d = "0" + d.substring(3);
        } else if (d.startsWith("84") && d.length() >= 11) {
            d = "0" + d.substring(2);
        } else if (!d.startsWith("0") && (d.length() == 9 || d.length() == 10)) {
            d = "0" + d;
        }
        return FieldRule.PHONE.violation(d, 0) == null ? d : null;
    }

    private static final String BAD_FORMAT ="Mã có dấu cách, ngoặc hoặc chữ có dấu — chỉ được chữ không dấu, số, . _ -";

    /** Khoá so hai dòng giống hệt nhau: mọi ô như nhau, không kể khoảng trắng thừa và hoa thường. */
    private static String sameness(OnboardingService.StagedRow r) {
        StringBuilder key = new StringBuilder();
        new TreeMap<>(r.data()).forEach((k, v) -> key.append(k).append('=')
                .append(v == null ? "" : v.trim().replaceAll("\\s+", " ").toUpperCase()).append('\u0001'));
        return key.toString();
    }

    /**
     * Cột "Mã phòng" trỏ tới phòng không có. Có phòng mã viết gần giống hoặc trùng tên thì gợi ý mã đó. Không có thì đề xuất thêm
     * phòng vào trang Phòng, chép khối nhà, tầng, loại từ phòng có mã gần nhất (A.014 theo A.013).
     */
    private List<NewRoom> roomRefFixes(long batchId, List<OnboardingService.StagedRow> rows, List<Suggestion> out) {
        List<OnboardingService.StagedRow> roomRows = onboarding.rows(batchId, OnboardingSheet.ROOM.key()).stream()
                .filter(r -> !r.skipped() && r.data().get("code") != null).toList();
        long schoolId = onboarding.get(batchId).school().id();
        Map<String, String> known = new LinkedHashMap<>();
        roomRows.forEach(r -> known.putIfAbsent(key(r.data().get("code")), r.data().get("code").trim()));
        jdbc.queryForList("SELECT code FROM rooms WHERE school_id = ?", String.class, schoolId)
                .forEach(c -> known.putIfAbsent(key(c), c));

        Map<String, Integer> missing = new LinkedHashMap<>();
        for (OnboardingService.StagedRow r : rows) {
            boolean roomError = r.messages().stream().anyMatch(m -> "error".equals(m.level()) && "room".equals(m.field()));
            String room = r.data().get("room");
            if (!roomError || room == null || room.isBlank()) {
                continue;
            }
            String match = known.get(key(room));
            if (match != null && !match.equals(room.trim())) {
                out.add(new Suggestion(r.id(), "room", room, match, "Trang Phòng có mã \"" + match + "\""));
                continue;
            }
            if (match != null) {
                continue;
            }
            // Dòng ghi tên phòng thay cho mã: tìm phòng có tên mở đầu bằng chữ đã ghi.
            String wanted = OnboardingValidator.norm(room);
            List<OnboardingService.StagedRow> byName = roomRows.stream()
                    .filter(x -> x.data().get("name") != null && OnboardingValidator.norm(x.data().get("name")).startsWith(wanted))
                    .toList();
            // Nhiều phòng cùng tên đầu thì ưu tiên phòng tên có chữ "kho", rồi phòng loại kho.
            List<OnboardingService.StagedRow> namedStores = byName.stream()
                    .filter(x -> namesStore(OnboardingValidator.norm(x.data().get("name")))).toList();
            List<OnboardingService.StagedRow> typedStores = byName.stream()
                    .filter(x -> OnboardingValidator.norm(Objects.toString(x.data().get("roomType"), "")).startsWith("KHO")).toList();
            OnboardingService.StagedRow pick = byName.size() == 1 ? byName.get(0)
                    : namedStores.size() == 1 ? namedStores.get(0)
                    : typedStores.size() == 1 ? typedStores.get(0) : null;
            if (pick != null) {
                String code = pick.data().get("code").trim();
                out.add(new Suggestion(r.id(), "room", room, code, byName.size() == 1
                        ? "Phòng \"" + pick.data().get("name") + "\" mang mã " + code
                        : "\"" + room.trim() + "\" có " + byName.size() + " phòng — chọn phòng kho \"" + pick.data().get("name") + "\""));
            } else {
                missing.merge(room.trim(), 1, Integer::sum);
            }
        }

        List<NewRoom> result = new ArrayList<>();
        missing.forEach((code, used) -> {
            String fixed = CODE.matcher(code).matches() ? code : normalizeCode(code);
            OnboardingService.StagedRow near = nearest(roomRows, fixed);
            if (near != null) {
                result.add(new NewRoom(fixed, near.data().get("building"), near.data().get("floor"), near.data().get("roomType"),
                        near.data().get("code"), used));
            }
        });
        return result;
    }

    /** Tách mã thành {tiền tố, dãy số cuối}, {@code null} khi mã không kết thúc bằng số. Duyệt tay để tránh thử lui của regex. */
    private static String[] numbered(String code) {
        int i = code.length();
        while (i > 0 && code.charAt(i - 1) >= '0' && code.charAt(i - 1) <= '9') {
            i--;
        }
        String prefix = code.substring(0, i);
        if (i == code.length() || prefix.chars().anyMatch(OnboardingQuickFix::lineBreak)) {
            return null;
        }
        return new String[] {prefix, code.substring(i)};
    }

    /** Các ký tự xuống dòng mà dấu chấm của regex không khớp. */
    private static boolean lineBreak(int c) {
        return c == '\n' || c == '\r' || c == '\u0085' || c == ' ' || c == ' ';
    }

    /** Phòng có mã gần nhất: cùng tiền tố, số chênh ít nhất. */
    private static OnboardingService.StagedRow nearest(List<OnboardingService.StagedRow> rooms, String code) {
        String[] m = numbered(code);
        if (m == null) {
            return null;
        }
        String prefix = m[0].toUpperCase();
        long n = Long.parseLong(m[1].length() > 12 ? m[1].substring(0, 12) : m[1]);
        return rooms.stream()
                .filter(r -> r.data().get("building") != null)
                .map(r -> {
                    String[] x = numbered(r.data().get("code").trim());
                    if (x == null || !x[0].equalsIgnoreCase(prefix) || x[1].length() > 12) {
                        return null;
                    }
                    return Map.entry(r, Math.abs(Long.parseLong(x[1]) - n));
                })
                .filter(Objects::nonNull)
                .min(Map.Entry.<OnboardingService.StagedRow, Long>comparingByValue()
                        .thenComparing(e -> e.getKey().rowNo(), Comparator.naturalOrder()))
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    /** Khoá so mã: bỏ dấu, chỉ giữ chữ và số, không phân biệt hoa thường. */
    private static String key(String code) {
        return normalizeCode(code).replaceAll("[^A-Za-z0-9]", "").toUpperCase();
    }

    /** Mã hợp lệ gần nhất: bỏ dấu tiếng Việt, cụm ký tự không hợp lệ thành một dấu gạch nối. */
    static String normalizeCode(String code) {
        if (code == null) {
            return "";
        }
        String s = Normalizer.normalize(code.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D');
        String dashed = s.replaceAll("[^A-Za-z0-9._-]+", "-");
        // Dùng StringUtils thay cho regex ^-+|-+$ vì regex này chậm trên dãy gạch dài.
        dashed = StringUtils.trimTrailingCharacter(StringUtils.trimLeadingCharacter(dashed, '-'), '-');
        return dashed.replaceAll("-{2,}", "-");
    }
}
