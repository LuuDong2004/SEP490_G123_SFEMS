package com.g123.sfems.module.organization.departmentofeducation.repo;

import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.shared.data.SecuredRepository;
import java.util.Optional;

public interface DepartmentOfEducationRepository
        extends SecuredRepository<DepartmentOfEducation, Long> {

    /**
     * Tìm theo mã để kiểm trùng. Không lọc phạm vi dòng vì mã là duy nhất trên toàn bảng, kể cả dòng người gọi không thấy.
     */
    Optional<DepartmentOfEducation> findByCodeIgnoreCase(String code);

    java.util.List<DepartmentOfEducation> findByNameIgnoreCase(String name);
}
