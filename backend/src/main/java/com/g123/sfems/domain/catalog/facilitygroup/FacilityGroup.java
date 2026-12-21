package com.g123.sfems.domain.catalog.facilitygroup;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Khối CSVC theo danh mục của Sở: khối phụ trợ, khối phòng học tập, khu sân chơi… Mỗi loại CSVC thuộc một khối. */
@Entity
@Table(name = "facility_groups")
public class FacilityGroup extends CatalogEntity {

    /** Mã cấp học áp dụng, cách nhau dấu phẩy, trống là mọi cấp. Xem {@link FacilityLevels}. */
    @Column(name = "levels", length = 40)
    private String levels;

    public String getLevels() {
        return levels;
    }

    public void setLevels(String levels) {
        this.levels = levels;
    }
}
