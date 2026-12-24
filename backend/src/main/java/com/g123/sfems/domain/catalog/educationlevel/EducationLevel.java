package com.g123.sfems.domain.catalog.educationlevel;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Cấp học: Tiểu học, THCS, THPT.
 * Cấp học quyết định trường do Sở hay UBND quản lý, nên cũng ảnh hưởng tới phân quyền dòng.
 */
@Entity
@Table(name = "education_levels")
public class EducationLevel extends CatalogEntity {

    /** Tên rút gọn cho chỗ hẹp: cột lưới, chip, nhãn in. */
    @Column(name = "short_name", length = 64)
    private String shortName;

    protected EducationLevel() {
        // JPA
    }

    public EducationLevel(String code, String name) {
        setCode(code);
        setName(name);
    }

    public String getShortName() {
        return shortName;
    }

    public void setShortName(String shortName) {
        this.shortName = shortName;
    }
}
