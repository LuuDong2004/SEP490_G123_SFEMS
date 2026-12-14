package com.g123.sfems.module.school.staff;

import com.g123.sfems.domain.catalog.enums.StaffPosition;
import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.module.school.base.SchoolOwnedRepository;
import java.util.List;

public interface StaffRepository extends SchoolOwnedRepository<Staff> {

    /** Người khác cùng trường đang giữ chức vụ này. Tạo mới thì truyền {@code selfId} là -1. */
    boolean existsBySchoolIdAndPositionAndIdNot(Long schoolId, StaffPosition position, Long selfId);

    boolean existsBySchoolIdAndEmailIgnoreCaseAndIdNot(Long schoolId, String email, Long selfId);

    /** Các cán bộ khác của trường có số điện thoại, nơi gọi tự so sau khi bỏ dấu ngăn cách. */
    List<Staff> findBySchoolIdAndPhoneIsNotNullAndIdNot(Long schoolId, Long selfId);
}
