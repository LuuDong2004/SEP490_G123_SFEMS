package com.g123.sfems.module.organization.school.repo;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.shared.data.SecuredRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;

/**
 * Truy cập trường. Các hàm kiểm trùng dưới đây không lọc phạm vi dòng, vì phải thấy cả trường người gọi không xem được.
 */
public interface SchoolRepository extends SecuredRepository<School, Long> {

    Optional<School> findByCodeIgnoreCase(String code);

    /** Mọi mã hai ký tự đang dùng, để cấp mã mới không trùng. */
    @Query("SELECT upper(s.shortCode) FROM School s WHERE s.shortCode IS NOT NULL")
    List<String> findAllShortCodes();

    /** Trường đang giữ mã hai ký tự này, không phân biệt hoa thường. */
    @Query("SELECT s FROM School s WHERE upper(s.shortCode) = upper(:shortCode)")
    List<School> findByShortCode(String shortCode);

    /** Kiểm trùng mã định danh Bộ GD&ĐT, vì cột này không có unique index. */
    List<School> findByMoetCodeIgnoreCase(String moetCode);
}
