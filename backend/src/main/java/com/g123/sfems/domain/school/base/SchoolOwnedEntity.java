package com.g123.sfems.domain.school.base;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.domain.organization.School;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;

/**
 * Dữ liệu thuộc một trường (cán bộ, cơ sở, khối nhà, phòng…). Trường bắt buộc, phân quyền dòng dựa trên
 * {@code school.id = user.schoolId}.
 * Mã chỉ cần duy nhất trong một trường: unique {@code (school_id, code)}.
 */
@MappedSuperclass
public abstract class SchoolOwnedEntity extends CatalogEntity {

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "school_id", nullable = false)
    private School school;

    public School getSchool() {
        return school;
    }

    public void setSchool(School school) {
        this.school = school;
    }
}
