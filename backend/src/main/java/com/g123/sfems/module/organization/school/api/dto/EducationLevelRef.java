package com.g123.sfems.module.organization.school.api.dto;

/**
 * Cấp học trong payload của trường. Khi sửa, không gửi {@code educationLevel} là để nguyên, {@code {"id": null}} thì báo lỗi.
 */
public record EducationLevelRef(Long id) {
}
