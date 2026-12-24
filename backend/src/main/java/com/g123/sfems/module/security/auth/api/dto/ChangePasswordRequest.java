package com.g123.sfems.module.security.auth.api.dto;

import com.g123.sfems.shared.security.PasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body của {@code POST /auth/change-password}: người dùng tự đổi mật khẩu.
 * Bắt nhập mật khẩu hiện tại để người ngồi vào máy đang mở sẵn phiên không chiếm được tài khoản.
 */
public record ChangePasswordRequest(
        @NotBlank(message = "Vui lòng nhập mật khẩu hiện tại")
        @Size(max = 128, message = "Mật khẩu tối đa 128 ký tự")
        String currentPassword,

        @NotBlank(message = "Vui lòng nhập mật khẩu mới")
        @Size(max = 128, message = "Mật khẩu tối đa 128 ký tự")
        String newPassword) {

    /** Bỏ khoảng trắng của cả hai mật khẩu. */
    public ChangePasswordRequest {
        currentPassword = PasswordPolicy.strip(currentPassword);
        newPassword = PasswordPolicy.strip(newPassword);
    }
}
