package com.g123.sfems.module.security.rowlevel.api.dto;

import java.util.List;

/**
 * Những gì một chính sách trên resource được khai: cột, phép so, khoá ngữ cảnh. Giao diện dựng ô chọn từ đây, không có ô
 * gõ biểu thức tự do, nên không lập được chính sách sai cú pháp.
 *
 * @param designTime chính sách khai trong mã nguồn, chỉ xem, để người quản trị thấy đủ các luật đang chạy
 */
public record PolicyMetadataResponse(
        String resource,
        String defaultScope,
        List<Field> fields,
        List<Context> context,
        List<String> notCheckSafe,
        List<DesignTime> designTime) {

    /**
     * @param type        tên kiểu để giao diện vẽ ô nhập: {@code enum}, {@code long}, {@code date}…
     * @param values      các giá trị của enum
     * @param warnNotNull cột có thể null nên khi dùng phép phủ định phải nhắc thêm nhánh {@code isNull}
     */
    public record Field(
            String path,
            String type,
            boolean nullable,
            List<String> values,
            List<String> operators,
            boolean warnNotNull) {
    }

    public record Context(String key, String type, boolean collection) {
    }

    /** Chính sách khai trong mã nguồn, không sửa được từ giao diện. */
    public record DesignTime(String kind, String action, String role, String name) {
    }
}
