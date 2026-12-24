package com.g123.sfems.module.school.facility;

import com.g123.sfems.domain.school.facility.Campus;
import com.g123.sfems.module.school.base.SchoolOwnedRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CampusRepository extends SchoolOwnedRepository<Campus> {

    /**
     * Bỏ đánh dấu cơ sở chính của mọi cơ sở khác cùng trường. Không lọc phạm vi người gọi vì mỗi trường chỉ một cơ sở
     * chính.
     */
    @Modifying
    @Query("update Campus c set c.primaryCampus = false"
            + " where c.school.id = :schoolId and c.primaryCampus = true and c.id <> :keepId")
    int clearPrimaryExcept(@Param("schoolId") Long schoolId, @Param("keepId") Long keepId);
}
