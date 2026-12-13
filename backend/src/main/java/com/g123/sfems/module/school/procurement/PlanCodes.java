package com.g123.sfems.module.school.procurement;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Mã kế hoạch mua sắm {@code KHMS-<năm ngân sách>-<3 chữ số>}: số lớn nhất đang có của năm + 1.
 *
 * <p>Kế hoạch là của Sở, không gắn trường, nên không dùng được bảng đếm {@code document_number_sequences} (khoá theo
 * trường). Thay vào đó khoá tư vấn của PostgreSQL theo năm ngân sách, giữ tới hết giao dịch lập kế hoạch: người thứ hai
 * chờ người thứ nhất ghi xong rồi mới đọc số lớn nhất, nên hai người lập cùng lúc không nhận cùng một mã.
 */
final class PlanCodes {

    private static final Pattern CODE_NUMBER = Pattern.compile("-(\\d+)$");

    private PlanCodes() {
    }

    /** Phải gọi trong giao dịch sẽ ghi kế hoạch mang mã này. */
    static String next(JdbcTemplate jdbc, int year) {
        // Khoá hai khoá số (loại mã, năm) để không đụng khoá tư vấn khác; tự nhả khi giao dịch kết thúc.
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
