package com.g123.sfems.domain.catalog.grade;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Khối lớp, từ Lớp 1 tới Lớp 12. Mỗi khối thuộc một cấp học. */
@Entity
@Table(name = "grades")
public class Grade extends CatalogEntity {

    /** Mã khối theo chương trình dạy học (ví dụ 6), khác với mã danh mục. */
    @Column(name = "teaching_code", length = 32)
    private String teachingCode;

    /**
     * Cấp học, có thể trống. {@code EAGER} vì DTO được dựng sau khi transaction đã đóng ({@code open-in-view=false}).
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "education_level_id")
    private EducationLevel educationLevel;

    public String getTeachingCode() {
        return teachingCode;
    }

    public void setTeachingCode(String teachingCode) {
        this.teachingCode = teachingCode;
    }

    public EducationLevel getEducationLevel() {
        return educationLevel;
    }

    public void setEducationLevel(EducationLevel educationLevel) {
        this.educationLevel = educationLevel;
    }
}
