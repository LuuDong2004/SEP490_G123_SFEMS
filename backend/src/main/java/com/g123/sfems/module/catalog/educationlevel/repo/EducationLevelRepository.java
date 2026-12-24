package com.g123.sfems.module.catalog.educationlevel.repo;

import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.shared.data.SecuredRepository;
import java.util.Optional;

public interface EducationLevelRepository extends SecuredRepository<EducationLevel, Long> {

    /**
     * Tìm theo mã để kiểm trùng, không phân biệt hoa thường. Không lọc phạm vi dòng vì mã là duy nhất trên toàn bảng.
     */
    Optional<EducationLevel> findByCodeIgnoreCase(String code);

    /** Tìm theo tên để kiểm trùng tên, không phân biệt hoa thường. */
    Optional<EducationLevel> findFirstByNameIgnoreCase(String name);
}
