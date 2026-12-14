package com.g123.sfems.module.school.procurement;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Cấp mã kế hoạch mua sắm {@code KHMS-<năm ngân sách>-<3 chữ số>}. Kế hoạch không gắn trường nên không dùng được bảng
 * {@code document_number_sequences}, thay bằng advisory lock của PostgreSQL theo năm để hai người lập không trùng mã.
 */
final class PlanCodes {

    private static final Pattern CODE_NUMBER = Pattern.compile("-(\\d+)$");

    private PlanCodes() {
    }

    /** Phải gọi trong giao dịch sẽ lưu kế hoạch mang mã này. */
    static String next(JdbcTemplate jdbc, int year) {
        // Khoá theo cặp (loại mã, năm), tự nhả khi giao dịch kết thúc.
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtext('procurement_plans.code'), ?)", year);
        String prefix = "KHMS-" + year + "-";
        int max = 0;
        for (String code : jdbc.queryForList("SELECT code FROM procurement_plans WHERE code LIKE ?", String.class,
                prefix + "%")) {
            Matcher m = CODE_NUMBER.matcher(code);
            if (m.find()) {
                max = Math.max(max, Integer.parseInt(m.group(1)));
            }
        }
        return prefix + String.format("%03d", max + 1);
    }
}
