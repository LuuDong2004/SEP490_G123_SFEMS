package com.g123.sfems.module.school.team;

import com.g123.sfems.domain.catalog.subject.Subject;
import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.domain.school.team.SubjectTeam;
import com.g123.sfems.module.catalog.base.CampusRule;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.subject.SubjectService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.domain.school.staff.StaffType;
import com.g123.sfems.module.school.base.SameName;
import com.g123.sfems.module.school.base.SchoolOwnedService;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.module.school.facility.CampusScope;
import com.g123.sfems.module.school.staff.StaffService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Nghiệp vụ tổ bộ môn. Tổ trưởng và thành viên phải là giáo viên cùng trường, tổ trưởng luôn là thành viên.
 * Một giáo viên chỉ thuộc một tổ, thêm vào tổ này thì tự rời tổ cũ.
 */
@Service
public class SubjectTeamService
        extends SchoolOwnedService<SubjectTeam, SubjectTeamRequest, SubjectTeamPatchRequest> {

    private final SubjectTeamRepository teams;
    private final StaffService staff;
    private final SubjectService subjects;

    public SubjectTeamService(
            SubjectTeamRepository repository,
            RowLevelSecurity rowLevel,
            SchoolService schools,
            RowLevelPrincipalResolver principals,
            StaffService staff,
            SubjectService subjects) {
        super(repository, rowLevel, SubjectTeam.class, SubjectTeam::new, "Tổ bộ môn", schools, principals);
        this.teams = repository;
        this.staff = staff;
        this.subjects = subjects;
    }

    private CampusScope campusScope;

    @Autowired
    void setCampusScope(CampusScope campusScope) {
        this.campusScope = campusScope;
    }

    @Override
    protected CampusRule<SubjectTeam> campusRule() {
        return campusScope.subjectTeams();
    }

    @Override
    protected void applyCreateOwned(SubjectTeam item, SubjectTeamRequest request) {
        setLeader(item, request.leader());
        if (request.subjects() != null) {
            syncSubjects(item, request.subjects());
        }
        if (request.members() != null) {
            syncMembers(item, request.members());
        }
        keepLeaderInTeam(item);
        requireNameFree(item);
    }

    @Override
    protected void applyUpdateOwned(SubjectTeam item, SubjectTeamPatchRequest request) {
        if (request.leader() != null) {
            setLeader(item, request.leader());
        }
        if (request.subjects() != null) {
            syncSubjects(item, request.subjects());
        }
        if (request.members() != null) {
            syncMembers(item, request.members());
        }
        keepLeaderInTeam(item);
        if (request.name() != null || request.active() != null) {
            requireNameFree(item);
        }
    }

    private void setLeader(SubjectTeam item, IdRef ref) {
        Staff leader = ref == null || ref.id() == null ? null : staff.get(ref.id());
        requireSameSchool(item, leader, "leader");
        // Chỉ kiểm khi đổi tổ trưởng, để tổ cũ chưa đúng vẫn sửa được ô khác.
        if (leader != null && (item.getLeader() == null || !item.getLeader().getId().equals(leader.getId()))) {
            requireTeacher(leader, "leader");
        }
        item.setLeader(leader);
    }

    /** Chỉ giáo viên mới được vào tổ bộ môn. */
    private static void requireTeacher(Staff person, String field) {
        if (person.getStaffType() != StaffType.TEACHER) {
            throw new FieldValidationException(field,
                    "%s không phải giáo viên — tổ trưởng/thành viên phải là giáo viên".formatted(person.getName()));
        }
    }

    /** Tên tổ không trùng trong trường. */
    private void requireNameFree(SubjectTeam item) {
        if (SameName.taken(entityManager(), SubjectTeam.class, item, "school", item.getSchool().getId())) {
            throw new FieldValidationException("name", "Trường đã có tổ \"%s\"".formatted(item.getName().trim()));
        }
    }

    private void keepLeaderInTeam(SubjectTeam item) {
        Staff leader = item.getLeader();
        if (leader != null && item.getMembers().stream().noneMatch(m -> m.getId().equals(leader.getId()))) {
            leaveOtherTeam(item, leader);
            item.getMembers().add(leader);
        }
    }

    private void syncSubjects(SubjectTeam item, List<IdRef> refs) {
        Set<Long> ids = ids(refs);
        item.getSubjects().removeIf(s -> !ids.contains(s.getId()));
        Set<Long> have = item.getSubjects().stream().map(Subject::getId).collect(Collectors.toSet());
        for (Long id : ids) {
            if (!have.contains(id)) {
                item.getSubjects().add(subjects.get(id));
            }
        }
    }

    private void syncMembers(SubjectTeam item, List<IdRef> refs) {
        Set<Long> ids = ids(refs);
        item.getMembers().removeIf(m -> !ids.contains(m.getId()));
        Set<Long> have = item.getMembers().stream().map(Staff::getId).collect(Collectors.toSet());
        for (Long id : ids) {
            if (have.contains(id)) {
                continue;
            }
            Staff member = staff.get(id);
            requireSameSchool(item, member, "members");
            requireTeacher(member, "members");
            leaveOtherTeam(item, member);
            item.getMembers().add(member);
        }
    }

    /** Gỡ người này khỏi tổ khác trước khi thêm vào tổ này. */
    private void leaveOtherTeam(SubjectTeam item, Staff member) {
        teams.findFirstByMembersId(member.getId())
                .filter(other -> !other.getId().equals(item.getId()))
                .ifPresent(other -> {
                    other.getMembers().removeIf(m -> m.getId().equals(member.getId()));
                    if (other.getLeader() != null && other.getLeader().getId().equals(member.getId())) {
                        other.setLeader(null);
                    }
                    // Flush ngay vì unique (staff_id) không cho một người ở hai tổ, kể cả trong cùng giao dịch.
                    teams.flush();
                });
    }

    private static Set<Long> ids(List<IdRef> refs) {
        return refs.stream()
                .filter(Objects::nonNull)
                .map(IdRef::id)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
