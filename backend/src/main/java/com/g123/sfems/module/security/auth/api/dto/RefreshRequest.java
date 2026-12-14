package com.g123.sfems.module.security.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body của {@code POST /auth/refresh}. Token đi trong body vì lúc này header Authorization trống hoặc mang token đã hết hạn. */
public record RefreshRequest(
        @NotBlank(message = "Thiếu mã làm mới phiên đăng nhập")
        @Size(max = 512, message = "Mã làm mới phiên đăng nhập không hợp lệ")
        String refreshToken) {
}
