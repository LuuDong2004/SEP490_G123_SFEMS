package com.g123.sfems.shared.web.portal;

import com.g123.sfems.domain.security.user.UserType;

/**
 * Cổng API theo loại tài khoản: {@code /api/admin/**}, {@code /api/so/**}, {@code /api/school/**}. Sai loại tài khoản thì
 * {@code SecurityConfig} trả 403 trước khi kiểm quyền.
 */
public enum Portal {
    ADMIN("admin", UserType.SYSTEM),
    SO("so", UserType.SO),
    SCHOOL("school", UserType.SCHOOL);

    private final String prefix;
    private final UserType userType;

    Portal(String prefix, UserType userType) {
        this.prefix = prefix;
        this.userType = userType;
    }

    /** Đoạn đường dẫn của cổng: {@code /api/<prefix>/...}. */
    public String prefix() {
        return prefix;
    }

    /** Loại tài khoản được vào cổng này. */
    public UserType userType() {
        return userType;
    }

    /** Mẫu đường dẫn {@code /api/<prefix>/**} cho SecurityConfig. */
    public String pattern() {
        return "/api/" + prefix + "/**";
    }
}
