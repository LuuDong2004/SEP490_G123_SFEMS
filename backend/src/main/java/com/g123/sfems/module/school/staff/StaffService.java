package com.g123.sfems.module.school.staff;

import com.g123.sfems.domain.catalog.enums.StaffPosition;
import com.g123.sfems.domain.catalog.subject.Subject;
import com.g123.sfems.domain.school.facility.Campus;
import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.domain.school.staff.StaffType;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.catalog.base.CampusRule;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.subject.SubjectService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.base.SchoolOwnedService;
import com.g123.sfems.module.school.facility.CampusScope;
import com.g123.sfems.module.school.facility.CampusService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.web.ListParams;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nghiệp vụ cán bộ, giáo viên. Môn chính luôn nằm trong các môn giảng dạy, chưa chọn thì tự thêm. */
@Service
public class StaffService extends SchoolOwnedService<Staff, StaffRequest, StaffPatchRequest> {

    private final SubjectService subjects;
    private final StaffRepository repository;
    private final RowLevelSecurity scopes;

    public StaffService(
            StaffRepository repository,
            RowLevelSecurity rowLevel,
            SchoolService schools,
            RowLevelPrincipalResolver principals,
            SubjectService subjects) {
        super(repository, rowLevel, Staff.class, Staff::new, "Cán bộ", schools, principals);
        this.subjects = subjects;
        this.repository = repository;
        this.scopes = rowLevel;
    }

    /** Cán bộ trong phạm vi ghi của người gọi, ngoài phạm vi thì báo 404. */
    @Transactional(readOnly = true)
    public Staff getWritable(Long id) {
        return repository.findOne(scopes.byId(Staff.class, Action.WRITE, id).and(campusRead()))
                .orElseThrow(() -> new ResourceNotFoundException("Staff", id));
    }

    /** Gắn tài khoản vừa cấp cho cán bộ, chỉ {@code StaffAccountService} gọi. */
    @Transactional
    public Staff linkAccount(Long staffId, User account) {
        Staff staff = getWritable(staffId);
        staff.setAccount(account);
        return repository.persist(staff);
    }

    /** Bổ nhiệm hoặc thôi chức vụ lãnh đạo cần quyền riêng. Tác vụ hệ thống không có người gọi thì không chặn. */
    private static void requireMayAssignPosition(StaffPosition wanted, StaffPosition current) {
        boolean leadershipChange = wanted != current && (isLeadership(wanted) || isLeadership(current));
        if (!leadershipChange || CurrentUser.id().isEmpty()) {
            return;
        }
        if (!CurrentUser.has("staff:assign_leadership")) {
            throw new FieldValidationException("position",
                    "Chỉ người có quyền quản lý chức vụ lãnh đạo mới đổi được chức vụ Hiệu trưởng / Phó hiệu trưởng");
        }
    }

    private static boolean isLeadership(StaffPosition position) {
        return position == StaffPosition.HIEU_TRUONG || position == StaffPosition.PHO_HIEU_TRUONG;
    }

    /**
     * Giáo viên chỉ mang chức vụ đứng lớp, cán bộ chỉ mang chức vụ không đứng lớp.
     * Hiệu trưởng, Phó hiệu trưởng thuộc loại nào cũng được.
     */
    private static void requireTypeMatchesPosition(StaffType type, StaffPosition position) {
        if (position == null || position == StaffPosition.HIEU_TRUONG || position == StaffPosition.PHO_HIEU_TRUONG) {
            return;
        }
        boolean teaching = position == StaffPosition.GIAO_VIEN || position == StaffPosition.TO_TRUONG;
        if (teaching && type != StaffType.TEACHER) {
            throw new FieldValidationException("position",
                    "Chức vụ " + position.label() + " chỉ dành cho loại Giáo viên — chọn loại Giáo viên hoặc đổi chức vụ");
        }
        if (!teaching && type == StaffType.TEACHER) {
            throw new FieldValidationException("position",
                    "Loại Giáo viên không thể mang chức vụ " + position.label() + " — chọn loại Cán bộ hoặc đổi chức vụ");
        }
    }

    /** Cán bộ không dạy nên không có môn chính và môn giảng dạy. */
    private static void requireNoTeachingSubjects(List<IdRef> subjects, IdRef mainSubject) {
        boolean hasSubjects = subjects != null && subjects.stream().anyMatch(s -> s != null && s.id() != null);
        boolean hasMain = mainSubject != null && mainSubject.id() != null;
        if (hasSubjects || hasMain) {
            throw new FieldValidationException(hasMain ? "mainSubject" : "subjects",
                    "Môn giảng dạy chỉ dành cho loại Giáo viên — cán bộ không chọn môn");
        }
    }

    /** Đánh dấu đang nhập từ tệp. Tệp không có cột Môn chính nên lúc này được để trống môn chính và chức vụ. */
    private static final ThreadLocal<Boolean> IMPORTING = ThreadLocal.withInitial(() -> false);

    /** Tạo cán bộ từ một dòng tệp nhập, chỉ {@code StaffImport} gọi. */
    @Transactional
    public Staff createImported(StaffRequest request) {
        IMPORTING.set(true);
        try {
            return create(request);
        } finally {
            IMPORTING.remove();
        }
    }

    /** Giáo viên phải có môn chính vì định mức theo giáo viên tính theo môn. */
    private static void requireMainSubject(StaffType type, boolean hasMain) {
        if (IMPORTING.get()) {
            return;
        }
        if (type == StaffType.TEACHER && !hasMain) {
            throw new FieldValidationException("mainSubject", "Môn chính là bắt buộc với giáo viên");
        }
    }

    /**
     * Mỗi trường một Hiệu trưởng, email và số điện thoại không trùng trong trường.
     * Chỉ kiểm ô vừa đổi, để hồ sơ cũ bị trùng vẫn sửa được ô khác.
     */
    private void requireUnique(Staff item, StaffPosition position, String email, String phone,
            boolean changedPosition, boolean changedEmail, boolean changedPhone) {
        Long schoolId = item.getSchool().getId();
        long self = item.getId() == null ? -1L : item.getId();
        if (changedPosition && position == StaffPosition.HIEU_TRUONG
                && repository.existsBySchoolIdAndPositionAndIdNot(schoolId, position, self)) {
            throw new FieldValidationException("position", "Trường đã có Hiệu trưởng — mỗi trường chỉ một Hiệu trưởng");
        }
        if (changedEmail && email != null && repository.existsBySchoolIdAndEmailIgnoreCaseAndIdNot(schoolId, email, self)) {
            throw new FieldValidationException("email", "Email đã dùng cho cán bộ khác của trường");
        }
        String digits = phoneDigits(phone);
        if (changedPhone && digits != null && repository.findBySchoolIdAndPhoneIsNotNullAndIdNot(schoolId, self).stream()
                .anyMatch(s -> digits.equals(phoneDigits(s.getPhone())))) {
            throw new FieldValidationException("phone", "Số điện thoại đã dùng cho cán bộ khác của trường");
        }
    }

    private static String phoneDigits(String phone) {
        if (phone == null) {
            return null;
        }
        String d = phone.replaceAll("[ .()-]", "");
        if (d.startsWith("+84")) {
            d = "0" + d.substring(3);
        }
        return d.isEmpty() ? null : d;
    }

    /** Tạo hồ sơ kèm phân công của năm học hiện tại, xem {@link StaffAssignmentService#syncFromStaff}. */
    @Override
    @Transactional
    public Staff create(StaffRequest request) {
        Staff saved = super.create(request);
        assignments.syncFromStaff(saved);
        return saved;
    }

    /** Mã cán bộ không đổi được sau khi tạo. */
    @Override
    @Transactional
    public Staff update(Long id, StaffPatchRequest request) {
        if (request.code() != null && !request.code().trim().equalsIgnoreCase(getWritable(id).getCode())) {
            throw new FieldValidationException("code", "Mã cán bộ không đổi được sau khi tạo");
        }
        Staff saved = super.update(id, request);
        assignments.syncFromStaff(saved);
        return saved;
    }

    @Override
    protected void applyCreateOwned(Staff item, StaffRequest request) {
        requireMayAssignPosition(request.position(), null);
        StaffType createdType = request.staffType();
        requireTypeMatchesPosition(createdType, request.position());
        if (createdType == StaffType.STAFF) {
            requireNoTeachingSubjects(request.subjects(), request.mainSubject());
        }
        requireMainSubject(createdType, request.mainSubject() != null && request.mainSubject().id() != null);
        requireUnique(item, request.position(), blankToNull(request.email()), blankToNull(request.phone()), true, true, true);
        item.setStaffType(request.staffType());
        item.setPosition(request.position());
        item.setDepartment(blankToNull(request.department()));
        item.setPhone(blankToNull(request.phone()));
        item.setEmail(blankToNull(request.email()));
        if (request.subjects() != null) {
            syncSubjects(item, request.subjects());
        }
        setMainSubject(item, request.mainSubject());
        if (request.campus() != null && request.campus().id() != null) {
            setCampus(item, request.campus().id());
        } else {
            // Để trống là cơ sở chính, nên tài khoản một cơ sở tạo cán bộ thì mặc định lấy cơ sở của mình.
            Long pinned = campusScope.pinnedCampusIn(item.getSchool().getId());
            if (pinned != null) {
                setCampus(item, pinned);
            }
        }
    }

    /** Cơ sở làm việc phải cùng trường và còn dùng. Cơ sở đang gán đã ngừng thì vẫn giữ được. */
    private void setCampus(Staff item, Long campusId) {
        Campus campus = campuses.get(campusId);
        if (!Objects.equals(item.getCampus() == null ? null : item.getCampus().getId(), campus.getId())
                && !Boolean.TRUE.equals(campus.getActive())) {
            throw new FieldValidationException("campus", "Cơ sở \"" + campus.getName() + "\" đã ngừng dùng");
        }
        requireSameSchool(item, campus, "campus");
        item.setCampus(campus);
    }

    private CampusService campuses;
    private CampusScope campusScope;
    private StaffAssignmentService assignments;

    @Autowired
    void setAssignments(StaffAssignmentService assignments) {
        this.assignments = assignments;
    }

    @Autowired
    void setCampuses(CampusService campuses, CampusScope campusScope) {
        this.campuses = campuses;
        this.campusScope = campusScope;
    }

    @Override
    protected CampusRule<Staff> campusRule() {
        return campusScope.staff();
    }

    @Override
    protected void applyUpdateOwned(Staff item, StaffPatchRequest request) {
        // Chỉ kiểm khi đổi Loại hoặc Chức vụ, để hồ sơ cũ chưa đúng vẫn sửa được ô khác.
        StaffType newType = request.staffType() != null ? request.staffType() : item.getStaffType();
        StaffPosition newPosition = request.position() != null ? request.position() : item.getPosition();
        if (newType != item.getStaffType() || newPosition != item.getPosition()) {
            requireTypeMatchesPosition(newType, newPosition);
        }
        // Đổi từ Giáo viên sang Cán bộ thì gỡ các môn đang có và không nhận môn mới.
        boolean changedToStaff = newType == StaffType.STAFF && item.getStaffType() != StaffType.STAFF;
        if (changedToStaff) {
            requireNoTeachingSubjects(request.subjects(), request.mainSubject());
        }
        // Chức vụ và môn chính bắt buộc, xét theo giá trị sau khi sửa.
        if (newPosition == null) {
            throw new FieldValidationException("position", "Vui lòng chọn chức vụ");
        }
        boolean hasMain = request.mainSubject() != null
                ? request.mainSubject().id() != null
                : item.getMainSubject() != null;
        requireMainSubject(newType, hasMain);
        String newEmail = request.email() != null ? blankToNull(request.email()) : item.getEmail();
        String newPhone = request.phone() != null ? blankToNull(request.phone()) : item.getPhone();
        requireUnique(item, newPosition, newEmail, newPhone,
                newPosition != item.getPosition(),
                newEmail != null && !newEmail.equalsIgnoreCase(item.getEmail()),
                newPhone != null && !Objects.equals(phoneDigits(newPhone), phoneDigits(item.getPhone())));
        if (request.staffType() != null) {
            item.setStaffType(request.staffType());
        }
        if (request.position() != null) {
            requireMayAssignPosition(request.position(), item.getPosition());
            item.setPosition(request.position());
        }
        if (request.department() != null) {
            item.setDepartment(blankToNull(request.department()));
        }
        if (request.phone() != null) {
            item.setPhone(blankToNull(request.phone()));
        }
        if (request.email() != null) {
            item.setEmail(blankToNull(request.email()));
        }
        if (request.subjects() != null) {
            syncSubjects(item, request.subjects());
        }
        if (request.mainSubject() != null) {
            setMainSubject(item, request.mainSubject());
        }
        if (request.campus() != null) {
            if (request.campus().id() == null) {
                item.setCampus(null);
            } else {
                setCampus(item, request.campus().id());
            }
        }
        if (changedToStaff) {
            item.getSubjects().clear();
            item.setMainSubject(null);
        }
    }

    /** Lọc thêm theo môn chính và loại cán bộ. */
    @Override
    protected Specification<Staff> ownedFilters(ListParams params) {
        return CatalogSpecifications.<Staff>referenceFilter(params, "mainSubject").and(typeFilter(params));
    }

    /** Lọc theo loại cán bộ. Giá trị không hợp lệ thì không có dòng nào. */
    private static Specification<Staff> typeFilter(ListParams params) {
        List<Specification<Staff>> specs = params.filters().stream()
                .filter(c -> c.field().equals("staffType") && c.value() != null)
                .map(c -> {
                    StaffType type;
                    try {
                        type = StaffType.from(c.value());
                    } catch (IllegalArgumentException e) {
                        type = null;
                    }
                    StaffType wanted = type;
                    return (Specification<Staff>) (root, q, cb) ->
                            wanted == null ? cb.disjunction() : cb.equal(root.get("staffType"), wanted);
                })
                .toList();
        return Specification.allOf(specs);
    }

    private void syncSubjects(Staff item, List<IdRef> refs) {
        Set<Long> ids = refs.stream()
                .filter(Objects::nonNull)
                .map(IdRef::id)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        item.getSubjects().removeIf(s -> !ids.contains(s.getId()));
        Set<Long> have = item.getSubjects().stream().map(Subject::getId).collect(Collectors.toSet());
        for (Long id : ids) {
            if (!have.contains(id)) {
                item.getSubjects().add(subjects.get(id));
            }
        }
    }

    private void setMainSubject(Staff item, IdRef ref) {
        Subject main = ref == null || ref.id() == null ? null : subjects.get(ref.id());
        item.setMainSubject(main);
        if (main != null && item.getSubjects().stream().noneMatch(s -> s.getId().equals(main.getId()))) {
            item.getSubjects().add(main);
        }
    }
}
