package com.g123.sfems.module.organization.school.api.dto;

/** Phường/xã trong payload của trường. Khi sửa, không gửi {@code ward} là để nguyên, {@code {"id": null}} là xoá. */
public record WardRef(Long id) {
}
