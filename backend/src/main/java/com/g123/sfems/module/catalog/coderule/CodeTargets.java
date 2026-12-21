package com.g123.sfems.module.catalog.coderule;

import java.util.Set;

/**
 * Các danh mục được gắn quy tắc sinh mã, theo tên resource (cũng là tên bảng, xem {@code CatalogService#codeTarget()}).
 * Phường / xã không có ở đây vì dùng mã hành chính của Nhà nước.
 */
public final class CodeTargets {

    public static final Set<String> ALL = Set.of(
            "education_levels",
            "room_types",
            "school_years",
            "grades",
            "subjects",
            "equipment_types",
            "units",
            "origin_sources",
            "acquisition_methods",
            "equipment_standards",
            "equipment_norms",
            "equipment_catalogs",
            // Mã trường tự cấp khi Sở thêm trường.
            "schools");

    private CodeTargets() {
    }
}
