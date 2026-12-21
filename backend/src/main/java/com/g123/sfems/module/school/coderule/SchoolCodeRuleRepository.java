package com.g123.sfems.module.school.coderule;

import com.g123.sfems.domain.school.coderule.SchoolCodeRule;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Không lọc theo phạm vi dòng, nên chỉ gọi qua {@link SchoolCodeService}, nơi đã kiểm quyền trên trường. */
public interface SchoolCodeRuleRepository extends JpaRepository<SchoolCodeRule, Long> {

    List<SchoolCodeRule> findBySchoolId(Long schoolId);

    Optional<SchoolCodeRule> findBySchoolIdAndTarget(Long schoolId, String target);
}
