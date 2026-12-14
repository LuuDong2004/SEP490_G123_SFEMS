package com.g123.sfems.module.security.user.api.dto;

/** Cơ sở của tài khoản trường. Không gửi: giữ nguyên. {@code {"id": null}}: cả trường. {@code {"id": 3}}: chỉ cơ sở 3. */
public record CampusRef(Long id) {
}
