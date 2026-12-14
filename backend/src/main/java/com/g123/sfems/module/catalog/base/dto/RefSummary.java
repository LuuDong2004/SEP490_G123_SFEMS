package com.g123.sfems.module.catalog.base.dto;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.domain.catalog.base.SystemKeyed;
import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;

/** Một mục danh mục rút gọn, trả kèm bản ghi trỏ tới nó để hiện tên ở bảng và ô chọn. */
public record RefSummary(Long id, String code, String name, String systemKey) {

    public RefSummary(Long id, String code, String name) {
        this(id, code, name, null);
    }

    /** Kèm khoá hệ thống nếu có, frontend so theo khoá ({@code KHO}, {@code TAP_TRUNG}…) chứ không so mã. */
    public static RefSummary of(CatalogEntity item) {
        return item == null ? null : new RefSummary(item.getId(), item.getCode(), item.getName(),
                item instanceof SystemKeyed keyed ? keyed.getSystemKey() : null);
    }

    public static RefSummary of(EducationLevel level) {
        return level == null ? null : new RefSummary(level.getId(), level.getCode(), level.getName());
    }
}
