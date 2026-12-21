package com.g123.sfems.module.catalog.base.dto;

/**
 * Tham chiếu tới bản ghi khác trong body, dạng {@code {"id": 3}}. Khi sửa có ba trường hợp: không gửi khoá là để
 * nguyên, {@code {"id": null}} là bỏ tham chiếu, {@code {"id": 3}} là gán.
 * Form có thể gửi nguyên đối tượng kèm mã, tên, chỉ {@code id} được đọc.
 */
public record IdRef(Long id) {
}
