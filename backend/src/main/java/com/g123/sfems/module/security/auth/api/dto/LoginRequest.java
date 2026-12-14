package com.g123.sfems.module.security.auth.api.dto;

import com.g123.sfems.shared.security.PasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body của {@code POST /auth/login}. Ô {@code username} nhận cả tên đăng nhập lẫn email.
 * Không báo sai định dạng để không gợi ý cho người dò mật khẩu.
 */
public record LoginRequest(
        @NotBlank(message = "Vui lòng nhập tên đăng nhập hoặc email")
        @Size(max = 254, message = "Tên đăng nhập hoặc email tối đa 254 ký tự")
        String username,

        @NotBlank(message = "Vui lòng nhập mật khẩu")
        @Size(max = 128, message = "Mật khẩu tối đa 128 ký tự")
        String password,

        /** Mã 6 số gửi qua email, chỉ cần khi tài khoản đã bật. */
        @Size(max = 64, message = "Mã xác thực không hợp lệ")
        String code,

        /**
         * Khu đăng nhập: {@code business} (mặc định, màn {@code /login}) không nhận tài khoản quản trị,
         * {@code admin} (màn {@code /admin/login}) chỉ nhận tài khoản quản trị.
         */
        @Pattern(regexp = AREA_ADMIN + "|" + AREA_BUSINESS, message = "Khu đăng nhập không hợp lệ")
        String area) {

    public static final String AREA_ADMIN = "admin";
    public static final String AREA_BUSINESS = "business";

    /** Bỏ khoảng trắng của mật khẩu giống lúc đặt, để hai bên so cùng một chuỗi. */
    public LoginRequest {
        username = username == null ? null : username.trim();
        password = PasswordPolicy.strip(password);
        area = area == null || area.isBlank() ? AREA_BUSINESS : area.trim();
    }

    public boolean adminArea() {
        return AREA_ADMIN.equals(area);
    }
}
