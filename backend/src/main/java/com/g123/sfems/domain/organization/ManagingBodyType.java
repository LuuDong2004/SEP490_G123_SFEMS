package com.g123.sfems.domain.organization;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Loại cơ quan quản lý của trường. Sở quản lý trực tiếp THPT, UBND phường / xã quản lý Tiểu học và THCS.
 * Chính sách phân quyền dòng dựa vào loại này: Sở đọc mọi trường, UBND đọc trường trên địa bàn mình.
 */
public enum ManagingBodyType {

    /** Sở Giáo dục và Đào tạo. Quản lý trực tiếp các trường THPT. */
    SO("so"),

    /** UBND phường / xã. Quản lý các trường Tiểu học và THCS trên địa bàn. */
    UBND("ubnd"),

    /** Cơ quan khác, ví dụ tổ chức chủ quản trường ngoài công lập. */
    KHAC("khac");

    private final String value;

    ManagingBodyType(String value) {
        this.value = value;
    }

    /** API gửi và nhận dạng chữ thường. */
    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static ManagingBodyType from(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        for (ManagingBodyType type : values()) {
            if (type.value.equalsIgnoreCase(raw) || type.name().equalsIgnoreCase(raw)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Loại cơ quan quản lý không hợp lệ: " + raw);
    }
}
