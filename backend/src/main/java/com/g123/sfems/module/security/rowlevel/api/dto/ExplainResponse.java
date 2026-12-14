package com.g123.sfems.module.security.rowlevel.api.dto;

import java.util.List;

/**
 * Giải thích vì sao một tài khoản thấy được những dòng đang thấy: chính sách nào áp dụng, kết quả gộp là gì.
 *
 * @param warnings các chỗ hở, ví dụ vai không có phạm vi ở resource mặc định {@code FULL} thì không bị giới hạn
 */
public record ExplainResponse(
        Principal principal,
        String resource,
        String action,
        String defaultScope,
        List<Rule> scopes,
        List<Rule> filters,
        String effective,
        List<String> warnings) {

    public record Principal(
            long userId,
            Long schoolId,
            List<String> roleCodes) {
    }

    /**
     * @param source nơi khai chính sách: {@code runtime#11} (trong CSDL) hoặc {@code code:<tên>} (trong mã nguồn)
     * @param reads  điều kiện sau khi biên dịch, đúng như lúc chạy, có thể khác cách người dùng viết
     */
    public record Rule(
            String source,
            String role,
            String name,
            String reads,
            /** Điều kiện kiểm sau khi ghi, null khi giống {@code reads}. */
            String checks,
            boolean applies) {
    }
}
