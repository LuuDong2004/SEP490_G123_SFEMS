package com.g123.sfems.domain.organization;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Cơ quan quản lý hoặc trường còn hoạt động hay đã ngưng. API gửi và nhận dạng chữ thường.
 * Đơn vị còn bản ghi trỏ tới thì không xoá được (khoá ngoại {@code RESTRICT}), dùng ngưng hoạt động thay cho xoá.
 */
public enum OrgStatus {

    /** Đang hoạt động, mặc định cho bản ghi mới. */
    ACTIVE("active"),

    /** Đã ngưng, giữ lại vì bản ghi khác còn trỏ vào. */
    INACTIVE("inactive");

    private final String value;

    OrgStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static OrgStatus from(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        for (OrgStatus status : values()) {
            if (status.value.equalsIgnoreCase(raw) || status.name().equalsIgnoreCase(raw)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Trạng thái đơn vị không hợp lệ: " + raw);
    }
}
