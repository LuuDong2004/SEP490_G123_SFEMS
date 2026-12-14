package com.g123.sfems.module.security.user.api.dto;

/**
 * Trường của tài khoản. Bọc trong đối tượng để phân biệt ba trường hợp:
 * không gửi {@code school}: giữ nguyên. {@code {"id": null}}: bỏ trường. {@code {"id": 3}}: gán trường 3.
 * Tài khoản không thuộc trường nào thì không thấy dữ liệu trường nào.
 */
public record SchoolRef(Long id) {
}
