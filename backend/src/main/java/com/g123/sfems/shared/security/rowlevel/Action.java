package com.g123.sfems.shared.security.rowlevel;

import java.util.Locale;

/** Các hành động của chính sách phân quyền dòng, trùng với nửa sau của mã quyền. */
public enum Action {

    /** Dòng nào được xem, tạo mệnh đề {@code USING}. */
    READ,

    /** Dòng nào được ghi và trạng thái nào được phép sau khi ghi, tạo cả {@code USING} và {@code WITH CHECK}. */
    WRITE,

    /** Dòng nào được xoá, chỉ có {@code USING}. */
    DELETE;

    /** Dạng chữ thường lưu ở {@code row_level_policy.action} và dùng trong API. */
    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Đọc từ chuỗi, không phân biệt hoa thường.
     *
     * @throws IllegalArgumentException nếu không phải một trong ba hành động
     */
    public static Action from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("An action is required (read, write or delete)");
        }
        return Action.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
