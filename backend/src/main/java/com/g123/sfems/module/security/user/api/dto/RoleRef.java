package com.g123.sfems.module.security.user.api.dto;

import jakarta.validation.constraints.NotNull;

/** Vai gán cho tài khoản. Chỉ đọc {@code id}, các ô khác form gửi kèm bị bỏ qua. */
public record RoleRef(@NotNull(message = "Thiếu mã vai trò") Long id) {
}
