package com.g123.sfems.module.security.role.api.dto;

import jakarta.validation.constraints.NotNull;

/** Quyền gán cho vai. Là đối tượng có {@code id} vì ô chọn nhiều của giao diện gửi lại nguyên đối tượng. */
public record PermissionRef(@NotNull(message = "Thiếu mã quyền") Long id) {
}
