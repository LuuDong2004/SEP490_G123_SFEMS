package com.g123.sfems.module.school.team;

import com.g123.sfems.domain.school.team.SubjectTeam;
import com.g123.sfems.module.school.base.SchoolOwnedRepository;
import java.util.Optional;

public interface SubjectTeamRepository extends SchoolOwnedRepository<SubjectTeam> {

    /** Tổ đang có cán bộ này. Không lọc phạm vi dòng vì mỗi người chỉ thuộc một tổ. */
    Optional<SubjectTeam> findFirstByMembersId(Long staffId);
}
