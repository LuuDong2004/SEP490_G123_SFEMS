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
 * Xem trước và cấp mã theo {@link CodeRule}. {@link #peek} chỉ xem mã kế tiếp, {@link #reserve} tăng bộ đếm.
 * {@link #reserve} là một lệnh {@code UPDATE ... RETURNING} nên hai người lưu cùng lúc nhận hai số khác nhau.
 * Lệnh chạy trong transaction của người gọi, lưu thất bại thì bộ đếm cũng lùi lại.
 */
@Component
public class CodeGenerator {

    private final JdbcTemplate jdbc;

    public CodeGenerator(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Số lần tối đa bỏ qua mã đã có khi tìm số kế tiếp, tránh lặp vô tận. */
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

    /** Mã kế tiếp còn trống trong bảng, không tăng bộ đếm. */
    @Transactional(readOnly = true)
    public Optional<String> peek(String target) {
        return rule(target).map(r -> nextFree(target, r.prefix(), r.suffix(), r.numberLength(), r.current()).code());
    }

    /** Số và mã kế tiếp mà {@link #resolveOnCreate} sẽ cấp. */
    public record Next(long number, String code) {
    }

    /**
     * Số kế tiếp còn trống tính từ {@code current}, bỏ qua mã đã có như {@link #reserveFree}, nên mã hiện trên form khớp
     * với mã được cấp. Đọc mã đã có một lần rồi dò trong bộ nhớ.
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
     * Mã sẽ lưu cho bản ghi mới. Để trống hoặc giữ nguyên mã gợi ý thì cấp số mới, có thể khác số gợi ý nếu vừa có người
     * lấy trước. Tự nhập mã khác thì dùng mã đó và không tăng bộ đếm.
     */
    @Transactional
    public String resolveOnCreate(String target, String requestedCode) {
        String code = requestedCode == null ? "" : requestedCode.trim();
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
     * Cấp số kế tiếp, bỏ qua các mã đã có người nhập tay.
     * Chỗ tự cấp mã nên gọi hàm này thay cho {@link #reserve}, vì {@link #reserve} có thể trả mã đã tồn tại.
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
     * Bảng đích có cột {@code code} không. Phải kiểm trước vì trong PostgreSQL một câu SQL lỗi làm hỏng cả transaction.
     * Tên bảng được nối vào câu SQL nên chỉ nhận chữ thường, số, gạch dưới.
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

    /** Một mã đã cấp và phần số của nó. */
    public record Issued(long number, String code) {
    }

    /**
     * Mã có số lớn nhất trong bảng {@code target} theo khuôn {@code prefix<số>suffix}, không phân biệt hoa thường.
     * Dùng để không cho đặt quy tắc lùi xuống dưới số đã cấp.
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
