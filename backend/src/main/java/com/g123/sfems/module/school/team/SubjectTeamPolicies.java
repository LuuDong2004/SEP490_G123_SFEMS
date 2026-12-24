package com.g123.sfems.module.school.team;

import com.g123.sfems.domain.school.team.SubjectTeam;
import com.g123.sfems.module.school.base.SchoolOwnedPolicies;
import org.springframework.stereotype.Component;

/** Phân quyền dòng của tổ bộ môn theo trường. */
@Component
public class SubjectTeamPolicies extends SchoolOwnedPolicies<SubjectTeam> {

    @Override
    public String resource() {
        return "subject_teams";
    }

    @Override
    public Class<SubjectTeam> entityClass() {
        return SubjectTeam.class;
    }
}
