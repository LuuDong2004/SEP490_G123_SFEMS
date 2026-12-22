package com.g123.sfems.module.school.schoolclass;

import com.g123.sfems.module.catalog.base.CampusRule;
import org.springframework.beans.factory.annotation.Autowired;
import com.g123.sfems.module.school.facility.CampusScope;
import com.g123.sfems.domain.catalog.grade.Grade;
import com.g123.sfems.domain.school.schoolclass.SchoolClass;
import jakarta.persistence.FlushModeType;
import com.g123.sfems.domain.school.staff.StaffType;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.grade.GradeService;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.base.SchoolOwnedService;
import com.g123.sfems.module.school.facility.RoomService;
import com.g123.sfems.module.school.staff.StaffService;
import com.g123.sfems.module.school.yearprofile.SchoolYearLock;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghiệp vụ lớp học. Giáo viên chủ nhiệm và phòng học phải cùng trường với lớp, tên lớp không trùng trong một năm học
 * của trường.
 */
@Service
public class SchoolClassService
        extends SchoolOwnedService<SchoolClass, SchoolClassRequest, SchoolClassPatchRequest> {

    private static final Pattern TRAILING_NUMBER = Pattern.compile("(\\d{1,6})$");
    /** Lớp đặt tên theo chữ: 6A, 6B, 6C. */
    private static final Pattern TRAILING_LETTER = Pattern.compile("\\d([A-Za-z])$");
    /** Số khối ở đầu tên lớp: 6A1 là 6, 10C2 là 10. */
    private static final Pattern LEADING_GRADE = Pattern.compile("^(\\d{1,2})[A-Za-z]");
    private static final Pattern GRADE_NAME_NUMBER = Pattern.compile("(\\d{1,2})$");

    private final SchoolClassRepository classes;
    private final GradeService grades;
    private final SchoolYearService schoolYears;
    private final StaffService staff;
    private final RoomService rooms;

    public SchoolClassService(
            SchoolClassRepository repository,
            RowLevelSecurity rowLevel,
            SchoolService schools,
            RowLevelPrincipalResolver principals,
            GradeService grades,
            SchoolYearService schoolYears,
            StaffService staff,
            RoomService rooms) {
        super(repository, rowLevel, SchoolClass.class, SchoolClass::new, "Lớp học", schools, principals);
        this.classes = repository;
        this.grades = grades;
        this.schoolYears = schoolYears;
        this.staff = staff;
        this.rooms = rooms;
    }

    @Override
    protected void applyCreateOwned(SchoolClass item, SchoolClassRequest request) {
        item.setGrade(grades.get(request.grade().id()));
        requireGradeFitsSchool(item);
        item.setSchoolYear(schoolYears.get(request.schoolYear().id()));
        item.setStudentCount(request.studentCount());
        setHomeroomTeacher(item, request.homeroomTeacher());
        setRoom(item, request.room());
        requireCodeFitsGrade(item);
        requireOneHomeroom(item);
        guardYear(item);
        if (request.sortOrder() == null) {
            item.setSortOrder(autoOrder(item));
        }
    }

    @Override
    protected void applyUpdateOwned(SchoolClass item, SchoolClassPatchRequest request) {
        // Ghi nhận sửa cho cả năm học cũ và năm học chuyển sang.
        guardYear(item);
        if (request.grade() != null && request.grade().id() != null) {
            item.setGrade(grades.get(request.grade().id()));
            requireGradeFitsSchool(item);
        }
        if (request.schoolYear() != null && request.schoolYear().id() != null) {
            item.setSchoolYear(schoolYears.get(request.schoolYear().id()));
        }
        if (request.studentCount() != null && !request.studentCount().equals(item.getStudentCount())) {
            // Lớp có danh sách học sinh thì sĩ số tự đếm, không sửa tay.
            if (hasStudents(item)) {
                throw new FieldValidationException("studentCount",
                        "Lớp đã có danh sách học sinh — sĩ số tự đếm từ danh sách, không sửa tay");
            }
            item.setStudentCount(request.studentCount());
        }
        if (request.homeroomTeacher() != null) {
            setHomeroomTeacher(item, request.homeroomTeacher());
        }
        if (request.room() != null) {
            setRoom(item, request.room());
        }
        if (request.sortOrder() == null && (request.grade() != null || request.code() != null)) {
            item.setSortOrder(autoOrder(item));
        }
        // Chỉ kiểm khi ô liên quan được gửi, để lớp cũ chưa đúng quy tắc vẫn sửa được ô khác.
        if (request.code() != null || request.grade() != null) {
            requireCodeFitsGrade(item);
        }
        if (request.homeroomTeacher() != null || request.schoolYear() != null || request.active() != null) {
            requireOneHomeroom(item);
        }
        guardYear(item);
    }

    /** Tên lớp bắt đầu bằng số thì số đó phải khớp khối, ví dụ 7A1 không nằm trong khối 6. */
    private static void requireCodeFitsGrade(SchoolClass item) {
        Integer gradeNo = gradeNumber(item.getGrade());
        Matcher m = item.getCode() == null ? null : LEADING_GRADE.matcher(item.getCode().trim());
        if (gradeNo == null || m == null || !m.find()) {
            return;
        }
        if (Integer.parseInt(m.group(1)) != gradeNo) {
            throw new FieldValidationException("code", "Tên lớp %s không khớp khối %s"
                    .formatted(item.getCode().trim(), item.getGrade().getName()));
        }
    }

    /** Số của khối, lấy từ mã chương trình hoặc số cuối tên khối. Không đọc được thì trả null và không kiểm. */
    private static Integer gradeNumber(Grade grade) {
        if (grade == null) {
            return null;
        }
        String teaching = grade.getTeachingCode() == null ? "" : grade.getTeachingCode().trim();
        if (teaching.matches("\\d{1,2}")) {
            return Integer.parseInt(teaching);
        }
        Matcher m = grade.getName() == null ? null : GRADE_NAME_NUMBER.matcher(grade.getName().trim());
        return m != null && m.find() ? Integer.parseInt(m.group(1)) : null;
    }

    /** Một giáo viên chủ nhiệm nhiều nhất một lớp trong một năm học. */
    private void requireOneHomeroom(SchoolClass item) {
        if (item.getHomeroomTeacher() == null || item.getSchoolYear() == null
                || Boolean.FALSE.equals(item.getActive())) {
            return;
        }
        List<String> other = entityManager().createQuery("""
                        SELECT c.code FROM SchoolClass c
                        WHERE c.school.id = :school AND c.schoolYear.id = :year AND c.homeroomTeacher.id = :teacher
                          AND c.active = true AND c.id <> :self""", String.class)
                .setFlushMode(FlushModeType.COMMIT)
                .setParameter("school", item.getSchool().getId())
                .setParameter("year", item.getSchoolYear().getId())
                .setParameter("teacher", item.getHomeroomTeacher().getId())
                .setParameter("self", item.getId() == null ? -1L : item.getId())
                .setMaxResults(1)
                .getResultList();
        if (!other.isEmpty()) {
            throw new FieldValidationException("homeroomTeacher", "%s đã chủ nhiệm lớp %s năm học này"
                    .formatted(item.getHomeroomTeacher().getName(), other.get(0)));
        }
    }

    @Override
    protected void beforeDelete(SchoolClass item) {
        super.beforeDelete(item);
        Integer pupils = jdbc == null ? null
                : jdbc.queryForObject("SELECT count(*)::int FROM students WHERE class_id = ?", Integer.class, item.getId());
        if (pupils != null && pupils > 0) {
            throw new ConflictException("Lớp còn %d học sinh — chuyển học sinh sang lớp khác hoặc xoá khỏi danh sách trước"
                    .formatted(pupils));
        }
        guardYear(item);
    }

    /** Lớp đã có học sinh trong danh sách, kể cả học sinh ngừng học. */
    private boolean hasStudents(SchoolClass item) {
        return item.getId() != null && jdbc != null && Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM students WHERE class_id = ?)", Boolean.class, item.getId()));
    }

    private JdbcTemplate jdbc;

    @Autowired
    void setJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Ghi lần sửa cuối vào hồ sơ năm học nếu trường đã xác nhận năm học đó. Không chặn sửa. */
    private void guardYear(SchoolClass item) {
        if (yearLock == null || item.getSchool() == null || item.getSchoolYear() == null) {
            return;
        }
        Long school = item.getSchool().getId();
        Long year = item.getSchoolYear().getId();
        yearLock.touched(school, year, yearLock.campusOfRoom(item.getRoom() == null ? null : item.getRoom().getId(),
                school));
    }

    private SchoolYearLock yearLock;

    @Autowired
    void setYearLock(SchoolYearLock yearLock) {
        this.yearLock = yearLock;
    }

    /** Khối phải thuộc cấp học của trường. Trường hoặc khối chưa khai cấp học thì bỏ qua. */
    private static void requireGradeFitsSchool(SchoolClass item) {
        EducationLevel schoolLevel = item.getSchool().getEducationLevel();
        EducationLevel gradeLevel = item.getGrade().getEducationLevel();
        if (schoolLevel != null && gradeLevel != null && !schoolLevel.getId().equals(gradeLevel.getId())) {
            throw new FieldValidationException("grade", "%s không thuộc cấp %s của trường"
                    .formatted(item.getGrade().getName(), schoolLevel.getName()));
        }
    }

    /**
     * Thứ tự mặc định là khối nhân 100 cộng số cuối tên lớp (6A1 là 601, 10C12 là 1012).
     * Nhờ vậy danh sách đứng theo khối, không bị "Lớp 10A1" xếp trước "Lớp 6A1".
     */
    private static Integer autoOrder(SchoolClass item) {
        Integer gradeOrder = item.getGrade() == null ? null : item.getGrade().getSortOrder();
        String code = item.getCode() == null ? "" : item.getCode();
        Matcher m = TRAILING_NUMBER.matcher(code);
        Matcher letter = TRAILING_LETTER.matcher(code);
        int index = m.find() ? Math.min(Integer.parseInt(m.group(1)), 99)
                : letter.find() ? Character.toUpperCase(letter.group(1).charAt(0)) - 'A' + 1
                : 0;
        return (gradeOrder == null ? 0 : gradeOrder) * 100 + index;
    }

    /** Lọc thêm theo khối, năm học, giáo viên chủ nhiệm và phòng. */
    @Override
    protected Specification<SchoolClass> ownedFilters(ListParams params) {
        return Specification.allOf(List.of(
                CatalogSpecifications.<SchoolClass>referenceFilter(params, "grade"),
                CatalogSpecifications.<SchoolClass>referenceFilter(params, "schoolYear"),
                CatalogSpecifications.<SchoolClass>referenceFilter(params, "homeroomTeacher"),
                CatalogSpecifications.<SchoolClass>referenceFilter(params, "room")));
    }

    /** Chỉ trùng khi cùng trường và cùng năm học, "6A1" của năm sau là lớp khác. */
    @Override
    protected Optional<SchoolClass> findSameCode(SchoolClass item, String code) {
        if (item.getSchoolYear() == null) {
            return Optional.empty();
        }
        return classes.findFirstBySchoolIdAndSchoolYearIdAndCodeIgnoreCase(
                item.getSchool().getId(), item.getSchoolYear().getId(), code);
    }

    /**
     * Thêm nhanh nhiều lớp cùng khối trong một giao dịch, lớp đã có trong năm học thì bỏ qua.
     *
     * @return các lớp vừa thêm, không gồm lớp đã có
     */
    @Transactional
    public List<SchoolClass> createMany(SchoolClassBulkRequest request) {
        if (Boolean.TRUE.equals(request.letters())
                && (request.start() < 1 || request.start() + request.count() - 1 > 26)) {
            throw new FieldValidationException("count", "Đặt tên theo chữ chỉ tới Z — tối đa 26 lớp, bắt đầu từ A");
        }
        List<SchoolClass> created = new ArrayList<>();
        IdRef year = new IdRef(request.schoolYear().id());
        for (int i = 0; i < request.count(); i++) {
            int n = request.start() + i;
            String code = request.prefix().stripLeading()
                    + (Boolean.TRUE.equals(request.letters()) ? letterOf(n) : String.valueOf(n));
            SchoolClassRequest one = new SchoolClassRequest(
                    code, "Lớp " + code, null, true, null, request.school(), request.grade(),
                    year, null, null, request.studentCount());
            try {
                created.add(create(one));
            } catch (ConflictException alreadyThere) {
                // Lớp đã có thì bỏ qua. Kiểm trùng chạy trước khi lưu nên giao dịch chưa bị hỏng.
            }
        }
        return created;
    }

    /** Đổi số thứ tự thành chữ: 1 là A, 26 là Z. {@link #createMany} đã chặn số ngoài khoảng. */
    private static String letterOf(int n) {
        return String.valueOf((char) ('A' + n - 1));
    }

    private void setHomeroomTeacher(SchoolClass item, IdRef ref) {
        var teacher = ref(ref, staff::get);
        requireSameSchool(item, teacher, "homeroomTeacher");
        if (teacher != null && teacher.getStaffType() != StaffType.TEACHER) {
            throw new FieldValidationException("homeroomTeacher",
                    "%s không phải giáo viên — chủ nhiệm phải là giáo viên".formatted(teacher.getName()));
        }
        // Cán bộ đã nghỉ không nhận chủ nhiệm mới, lớp đã có chủ nhiệm đó thì vẫn sửa được ô khác.
        boolean unchanged = teacher != null && item.getHomeroomTeacher() != null
                && teacher.getId().equals(item.getHomeroomTeacher().getId());
        if (teacher != null && !unchanged && !Boolean.TRUE.equals(teacher.getActive())) {
            throw new FieldValidationException("homeroomTeacher",
                    "%s đã nghỉ việc — không chọn làm chủ nhiệm được".formatted(teacher.getName()));
        }
        item.setHomeroomTeacher(teacher);
    }

    private void setRoom(SchoolClass item, IdRef ref) {
        var room = ref(ref, rooms::get);
        requireSameSchool(item, room, "room");
        // Chỉ gán phòng học còn dùng, lớp đã gán phòng đó từ trước thì vẫn sửa được ô khác.
        boolean unchanged = room != null && item.getRoom() != null && room.getId().equals(item.getRoom().getId());
        if (room != null && !unchanged) {
            if (room.getRoomType() == null || !"PHONG_HOC".equals(room.getRoomType().getSystemKey())) {
                throw new FieldValidationException("room", "\"%s\" không phải phòng học".formatted(room.getName()));
            }
            if (!Boolean.TRUE.equals(room.getActive())) {
                throw new FieldValidationException("room",
                        "\"%s\" đã ngừng sử dụng — chọn phòng học khác".formatted(room.getName()));
            }
        }
        item.setRoom(room);
    }

    private static <R> R ref(IdRef ref, Function<Long, R> loader) {
        return ref == null || ref.id() == null ? null : loader.apply(ref.id());
    }

    private CampusScope campusScope;

    @Autowired
    void setCampusScope(CampusScope campusScope) {
        this.campusScope = campusScope;
    }

    @Override
    protected CampusRule<SchoolClass> campusRule() {
        return campusScope.byRoom(SchoolClass::getRoom, SchoolClass::getSchool);
    }
}
