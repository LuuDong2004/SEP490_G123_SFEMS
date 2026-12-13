package com.g123.sfems.module.catalog.coderule;

import com.g123.sfems.domain.catalog.coderule.CodeRule;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Xem trước và chốt mã theo {@link CodeRule}.
 *
 * <ul>
 *   <li>{@link #peek} — mã kế tiếp, KHÔNG tăng bộ đếm: điền sẵn ô mã ở form
 *       tạo mới, người dùng vẫn sửa được.</li>
 *   <li>{@link #reserve} — tăng bộ đếm và trả về mã mới, gọi lúc lưu.</li>
 * </ul>
 *
 * <p>{@link #reserve} là MỘT lệnh {@code UPDATE ... RETURNING}: database khoá
 * dòng quy tắc trong lúc tăng, nên hai người lưu cùng lúc nhận hai số khác
 * nhau mà không cần optimistic lock + thử lại. Lệnh chạy trong
 * transaction của người gọi — lưu thất bại thì bộ đếm cũng lùi lại.
 *
 * <p>Bộ đếm BỎ QUA mã đã có trong bảng: ai đó gõ tay DVT005 thì tới lượt số 5 máy cấp DVT006 thay vì
 * vấp trùng mã ở lần lưu đó — và mãi mãi về sau, vì bộ đếm cứ dừng ở 5.
 */
@Component
public class CodeGenerator {

    private final JdbcTemplate jdbc;

    public CodeGenerator(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Số lần tối đa bỏ qua mã đã có khi tìm số kế tiếp — chặn vòng lặp vô tận trên một bảng kín số. */
    private static final int MAX_SKIP = 1000;
    private static final Pattern TABLE = Pattern.compile("^[a-z][a-z0-9_]*$");

    private record Rule(String prefix, String suffix, int numberLength, long current) {
    }

    private Optional<Rule> rule(String target) {
        return jdbc.query(
                "SELECT prefix, suffix, number_length, current_number FROM code_rules WHERE target = ? AND active",
                (rs, i) -> new Rule(rs.getString("prefix"), rs.getString("suffix"),
                        rs.getInt("number_length"), rs.getLong("current_number")),
                target).stream().findFirst();
    }

    /** Mã kế tiếp CÒN TRỐNG trong bảng — không tăng bộ đếm. */
    @Transactional(readOnly = true)
    public Optional<String> peek(String target) {
        return rule(target).map(r -> nextFree(target, r.prefix(), r.suffix(), r.numberLength(), r.current()).code());
    }

    /** Số và mã kế tiếp mà {@link #resolveOnCreate} sẽ cấp. */
    public record Next(long number, String code) {
    }

    /**
     * Số kế tiếp CÒN TRỐNG tính từ bộ đếm {@code current}, bỏ qua mã đã có trong bảng — cùng cách
     * {@link #reserveFree} cấp thật, nên "Mã tiếp theo" ở màn quy tắc và mã điền sẵn ở form tạo mới luôn khớp mã
     * được cấp. Đọc mã đã có MỘT lần rồi dò trong bộ nhớ: danh sách quy tắc tính cho mọi dòng.
     */
    @Transactional(readOnly = true)
    public Next nextFree(String target, String prefix, String suffix, Integer numberLength, long current) {
        Set<String> taken = hasCodeColumn(target)
                ? new HashSet<>(jdbc.queryForList(
                        "SELECT LOWER(code) FROM " + target + " WHERE code IS NOT NULL", String.class))
                : Set.of();
        for (long n = current + 1; n <= current + MAX_SKIP; n++) {
            String code = CodeRule.format(prefix, suffix, numberLength, n);
            if (!taken.contains(code.toLowerCase(Locale.ROOT))) {
                return new Next(n, code);
            }
        }
        return new Next(current + 1, CodeRule.format(prefix, suffix, numberLength, current + 1));
    }

    @Transactional
    public Optional<String> reserve(String target) {
        List<String> rows = jdbc.query(
                "UPDATE code_rules SET current_number = current_number + 1"
                        + " WHERE target = ? AND active"
                        + " RETURNING prefix, suffix, number_length, current_number",
                (rs, i) -> CodeRule.format(
                        rs.getString("prefix"), rs.getString("suffix"),
                        rs.getInt("number_length"), rs.getLong("current_number")),
                target);
        return rows.stream().findFirst();
    }

    /**
     * Mã sẽ lưu cho một bản ghi mới: người dùng giữ nguyên mã gợi ý thì chốt
     * số (có thể ra số khác nếu vừa có người chốt trước); tự gõ mã khác thì
     * dùng mã đó và bộ đếm không bị tiêu.
     */
    @Transactional
    public String resolveOnCreate(String target, String requestedCode) {
        String code = requestedCode == null ? "" : requestedCode.trim();
        // Để trống là để máy cấp — như một client API bỏ hẳn khoá `code`.
        if (code.isEmpty()) {
            return reserveFree(target).orElse(code);
        }
        Optional<String> suggested = peek(target);
        if (suggested.isPresent() && suggested.get().equalsIgnoreCase(code)) {
            return reserveFree(target).orElse(code);
        }
        return code;
    }

    /**
     * Chốt số kế tiếp, bỏ qua các số mà mã của nó đã có người gõ tay. Nơi tự cấp mã không qua form (thêm trường để
     * trống mã, nhập trường từ tệp) gọi hàm này thay cho {@link #reserve}: bộ đếm lùi sau mã đã có thì
     * {@link #reserve} trả đúng mã đã có và lần lưu vấp trùng.
     */
    @Transactional
    public Optional<String> reserveFree(String target) {
        boolean checkable = hasCodeColumn(target);
        for (int i = 0; i < MAX_SKIP; i++) {
            Optional<String> code = reserve(target);
            if (code.isEmpty() || !checkable || !taken(target, code.get())) {
                return code;
            }
        }
        return reserve(target);
    }

    /**
     * Bảng đích có cột {@code code} không. Kiểm trước khi đọc: một câu SQL lỗi trong PostgreSQL làm hỏng cả
     * giao dịch của người gọi. Tên bảng chỉ nhận chữ thường, số, gạch dưới — nó được nối vào câu SQL.
     */
    private boolean hasCodeColumn(String target) {
        if (target == null || !TABLE.matcher(target).matches()) {
            return false;
        }
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM information_schema.columns"
                        + " WHERE table_schema = current_schema() AND table_name = ? AND column_name = 'code')",
                Boolean.class, target));
    }

    /** Mã lớn nhất đã có trong bảng đích theo đúng khuôn tiền tố + số + hậu tố. */
    public record Issued(long number, String code) {
    }

    /**
     * Số lớn nhất mà một mã trong bảng {@code target} đang mang theo khuôn {@code prefix<số>suffix} (không phân biệt
     * hoa thường) — để quy tắc không bị đặt lùi xuống dưới số đã cấp. Bảng không có cột mã thì rỗng.
     */
    @Transactional(readOnly = true)
    public Optional<Issued> largestIssued(String target, String prefix, String suffix) {
        if (!hasCodeColumn(target)) {
            return Optional.empty();
        }
        Pattern shape = Pattern.compile(Pattern.quote(prefix == null ? "" : prefix) + "(\\d{1,18})"
                + Pattern.quote(suffix == null ? "" : suffix), Pattern.CASE_INSENSITIVE);
        Issued best = null;
        for (String code : jdbc.queryForList("SELECT code FROM " + target + " WHERE code IS NOT NULL", String.class)) {
            var m = shape.matcher(code.trim());
            if (m.matches()) {
                long n = Long.parseLong(m.group(1));
                if (best == null || n > best.number()) {
                    best = new Issued(n, code.trim());
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private boolean taken(String target, String code) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM " + target + " WHERE LOWER(code) = LOWER(?))", Boolean.class, code));
    }
}
