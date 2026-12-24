package com.g123.sfems.domain.catalog.subject;

import com.g123.sfems.domain.base.BaseEntity;
import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Một môn học ở một cấp học, kèm loại bắt buộc hay tự chọn. Dòng con của {@link Subject}, chỉ sửa qua môn học.
 * Mỗi môn chỉ có một dòng ở mỗi cấp (unique {@code (subject_id, education_level_id)}).
 */
@Entity
@Table(name = "subject_education_levels")
public class SubjectEducationLevel extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    /** {@code EAGER} vì DTO đọc sau khi transaction đã đóng. */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "education_level_id", nullable = false)
    private EducationLevel educationLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "subject_type", nullable = false, length = 32)
    private SubjectType subjectType = SubjectType.BAT_BUOC;

    @Column(name = "sort_order")
    private Integer sortOrder;

    protected SubjectEducationLevel() {
        // JPA
    }

    public SubjectEducationLevel(Subject subject, EducationLevel educationLevel) {
        this.subject = subject;
        this.educationLevel = educationLevel;
    }

    public Subject getSubject() {
        return subject;
    }

    public EducationLevel getEducationLevel() {
        return educationLevel;
    }

    public SubjectType getSubjectType() {
        return subjectType;
    }

    public void setSubjectType(SubjectType subjectType) {
        this.subjectType = subjectType == null ? SubjectType.BAT_BUOC : subjectType;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
