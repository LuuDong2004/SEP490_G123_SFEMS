package com.g123.sfems.domain.catalog.schoolyear;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

/**
 * Năm học, ví dụ "Năm học 2025-2026" từ 05/09/2025 tới 31/05/2026.
 * Chỉ có một năm học hiện hành: database có unique index theo {@code is_current}, service tự bỏ cờ của năm cũ khi
 * đánh dấu năm mới.
 */
@Entity
@Table(name = "school_years")
public class SchoolYear extends CatalogEntity {

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** Tên cột là {@code is_current}: {@code current} là từ khoá SQL. */
    @Column(name = "is_current", nullable = false)
    private Boolean current = Boolean.FALSE;

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public Boolean getCurrent() {
        return current;
    }

    public void setCurrent(Boolean current) {
        this.current = current == null ? Boolean.FALSE : current;
    }
}
