package com.g123.sfems.module.security.user.api.dto;

/** Cơ quan quản lý của tài khoản. Không gửi: giữ nguyên. {@code {"id": null}}: bỏ cơ quan. {@code {"id": n}}: gán. */
public record ManagingBodyRef(Long id) {
}
