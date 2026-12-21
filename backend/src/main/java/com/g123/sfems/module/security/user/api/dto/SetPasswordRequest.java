package com.g123.sfems.module.security.user.api.dto;

import com.g123.sfems.shared.security.PasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body của {@code POST /users/{id}/password}: quản trị viên đặt mật khẩu cho người khác, không cần mật khẩu cũ.
 * Tự đổi mật khẩu của mình đi qua {@code POST /api/auth/change-password}.
 */
public record SetPasswordRequest(
        @NotBlank(message = "Vui lòng nhập mật khẩu")
        @Size(max = 128, message = "Mật khẩu tối đa 128 ký tự")
        String password) {

    /** Bỏ khoảng trắng. */
    public SetPasswordRequest {
        password = PasswordPolicy.strip(password);
    }
}
