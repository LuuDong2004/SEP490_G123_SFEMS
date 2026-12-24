package com.g123.sfems.module.catalog.grade;

import com.g123.sfems.domain.catalog.grade.Grade;
import com.g123.sfems.module.catalog.base.CatalogRepository;

/** Truy cập danh mục khối lớp. */
public interface GradeRepository extends CatalogRepository<Grade> {

    /** Kiểm trùng tên khối trong một cấp học. {@code selfId} là khối đang sửa, {@code -1} khi tạo. */
    boolean existsByEducationLevelIdAndNameIgnoreCaseAndIdNot(Long educationLevelId, String name, Long selfId);
}
