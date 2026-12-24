package com.g123.sfems.domain.security.user;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** Trạng thái tài khoản, chỉ {@link #ACTIVE} đăng nhập được. API gửi và nhận dạng chữ thường. */
public enum UserStatus {

    ACTIVE("active"),

    /** Quản trị viên tắt, ví dụ người đã nghỉ việc. */
    INACTIVE("inactive"),

    /** Khoá vì lý do an toàn, quản trị viên phải mở lại. */
    LOCKED("locked");

    private final String value;

    UserStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static UserStatus from(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        for (UserStatus status : values()) {
            if (status.value.equalsIgnoreCase(raw) || status.name().equalsIgnoreCase(raw)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Trạng thái tài khoản không hợp lệ: " + raw);
    }
}
