package com.g123.sfems.module.school.student;

import com.g123.sfems.domain.school.schoolclass.SchoolClass;
import com.g123.sfems.domain.school.student.Student;
import com.g123.sfems.domain.school.student.StudentGender;
import com.g123.sfems.module.catalog.base.CampusRule;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.base.SchoolOwnedService;
import com.g123.sfems.module.school.facility.CampusScope;
import com.g123.sfems.module.school.schoolclass.SchoolClassService;
import com.g123.sfems.module.school.yearprofile.SchoolYearLock;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.criteria.JoinType;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghiệp vụ học sinh. Sĩ số của lớp theo danh sách học sinh: thêm, sửa, xoá học sinh thì đếm lại ({@link #recount}).
 * Lớp chưa khai học sinh nào vẫn giữ sĩ số nhập tay.
 */
@Service
public class StudentService extends SchoolOwnedService<Student, StudentRequest, StudentPatchRequest> {

    private final StudentRepository students;
    private final SchoolClassService classes;
    private final JdbcTemplate jdbc;

    public StudentService(
            StudentRepository repository,
            RowLevelSecurity rowLevel,
            SchoolService schools,
            RowLevelPrincipalResolver principals,
            SchoolClassService classes,
            JdbcTemplate jdbc) {
        super(repository, rowLevel, Student.class, Student::new, "Học sinh", schools, principals);
        this.students = repository;
        this.classes = classes;
        this.jdbc = jdbc;
    }

    /** Có thêm cột sắp theo lớp, để học sinh cùng lớp nằm liền nhau khi phân trang. */
    private static final Set<String> SORTABLE = Set.of("id", "code", "name", "sortOrder", "active", "createdAt",
            "updatedAt", "schoolClass.sortOrder", "schoolClass.code");

    @Override
    protected Set<String> sortable() {
        return SORTABLE;
    }

    @Override
    @Transactional
    public Student create(StudentRequest request) {
        Student saved = createUncounted(request);
        recount(List.of(saved.getSchoolClass().getId()), true);
        return saved;
    }

    /** Như {@link #create} nhưng không đếm lại sĩ số. Nhập theo lô thì nơi gọi đếm một lần trong cùng giao dịch. */
    @Transactional
    public Student createUncounted(StudentRequest request) {
        return super.create(request);
    }

    @Override
    @Transactional
    public Student update(Long id, StudentPatchRequest request) {
        // Lấy lớp trước khi sửa, vì chuyển lớp thì lớp cũ cũng phải đếm lại.
        Set<Long> touched = new LinkedHashSet<>(
                jdbc.queryForList("SELECT class_id FROM students WHERE id = ?", Long.class, id));
        Student saved = super.update(id, request);
        touched.add(saved.getSchoolClass().getId());
        entityManager().flush();
        recount(touched, true);
        return saved;
    }

    @Override
    @Transactional
    public Student delete(Long id) {
        Student removed = super.delete(id);
        entityManager().flush();
        recount(List.of(removed.getSchoolClass().getId()), true);
        return removed;
    }

    @Override
    protected void applyCreateOwned(Student item, StudentRequest request) {
        setClass(item, request.schoolClass().id());
        requireBirthDate(request.birthDate());
        item.setBirthDate(request.birthDate());
        item.setGender(request.gender());
        touchYear(item);
    }

    /** Kiểm tuổi học sinh trong khoảng cho phép. Trả câu lỗi hoặc null. */
    public static String birthDateViolation(LocalDate birthDate) {
        if (birthDate == null) {
            return null;
        }
        long age = ChronoUnit.YEARS.between(birthDate, LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
        return age < MIN_AGE || age > MAX_AGE
                ? "Ngày sinh không hợp lý — học sinh phải từ %d đến %d tuổi".formatted(MIN_AGE, MAX_AGE) : null;
    }

    static final int MIN_AGE = 3;
    static final int MAX_AGE = 25;

    private static void requireBirthDate(LocalDate birthDate) {
        String error = birthDateViolation(birthDate);
        if (error != null) {
            throw new FieldValidationException("birthDate", error);
        }
    }

    /** Học sinh khác đang giữ mã này trong cùng trường, cùng năm học. Một mã chỉ của một em trong cả năm học. */
    private Optional<Object[]> sameCodeInYear(Long schoolId, Long yearId, String code, Long self) {
        return entityManager().createQuery("""
                        SELECT s.id, c.code FROM Student s JOIN s.schoolClass c
                        WHERE s.school.id = :school AND c.schoolYear.id = :year AND lower(s.code) = lower(:code)
                          AND s.id <> :self""", Object[].class)
                .setFlushMode(FlushModeType.COMMIT)
                .setParameter("school", schoolId)
                .setParameter("year", yearId)
                .setParameter("code", code.trim())
                .setParameter("self", self == null ? -1L : self)
                .setMaxResults(1)
                .getResultList().stream().findFirst();
    }

    private void requireCodeFreeInYear(Student item, SchoolClass target, String code) {
        if (code == null || code.isBlank() || target == null || target.getSchoolYear() == null) {
            return;
        }
        sameCodeInYear(item.getSchool().getId(), target.getSchoolYear().getId(), code, item.getId())
                .ifPresent(other -> {
                    throw new ConflictException("Mã học sinh %s đã có ở lớp %s".formatted(code.trim(), other[1]));
                });
    }

    @Override
    protected void applyUpdateOwned(Student item, StudentPatchRequest request) {
        touchYear(item);
        if (request.schoolClass() != null && request.schoolClass().id() != null
                && !request.schoolClass().id().equals(item.getSchoolClass().getId())) {
            // Kiểm trùng ở lớp mới trước khi gán, vì truy vấn sau khi gán làm Hibernate flush và vấp unique index.
            students.findFirstBySchoolClassIdAndCodeIgnoreCase(request.schoolClass().id(), item.getCode())
                    .filter(other -> !other.getId().equals(item.getId()))
                    .ifPresent(other -> {
                        throw new ConflictException(codeTakenMessage(item.getCode()));
                    });
            SchoolClass target = classes.get(request.schoolClass().id());
            // Chuyển sang lớp của năm học khác thì mã phải chưa ai dùng trong năm đó.
            if (item.getSchoolClass().getSchoolYear() == null || target.getSchoolYear() == null
                    || !target.getSchoolYear().getId().equals(item.getSchoolClass().getSchoolYear().getId())) {
                requireCodeFreeInYear(item, target, item.getCode());
            }
            setClass(item, request.schoolClass().id());
            touchYear(item);
        }
        // Chỉ kiểm khi đổi ngày sinh, để dữ liệu cũ chưa đúng vẫn sửa được ô khác.
        if (!Objects.equals(request.birthDate(), item.getBirthDate())) {
            requireBirthDate(request.birthDate());
        }
        item.setBirthDate(request.birthDate());
        item.setGender(request.gender());
    }

    @Override
    protected void beforeDelete(Student item) {
        super.beforeDelete(item);
        touchYear(item);
    }

    /** Gán lớp. Lớp phải trong phạm vi đọc của người gọi và cùng trường với học sinh. */
    private void setClass(Student item, Long classId) {
        SchoolClass schoolClass = classes.get(classId);
        if (!schoolClass.getSchool().getId().equals(item.getSchool().getId())) {
            throw new FieldValidationException("class", "Lớp phải thuộc cùng trường với học sinh");
        }
        item.setSchoolClass(schoolClass);
    }

    /**
     * Đếm lại sĩ số theo số học sinh đang hoạt động. Nơi gọi phải flush trước.
     *
     * @param emptyToZero lớp không còn học sinh thì đặt về 0, {@code false} là giữ sĩ số đang có (khi hoàn tác lô nhập)
     */
    @Transactional
    public void recount(Collection<Long> classIds, boolean emptyToZero) {
        List<Long> ids = classIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return;
        }
        jdbc.update("""
                UPDATE school_classes k
                SET student_count = (SELECT count(*) FROM students s WHERE s.class_id = k.id AND s.active),
                    updated_at = now()
                WHERE k.id = ANY (?)
                  AND (? OR EXISTS (SELECT 1 FROM students s WHERE s.class_id = k.id))
                  AND k.student_count IS DISTINCT FROM
                      (SELECT count(*) FROM students s WHERE s.class_id = k.id AND s.active)
                """, ids.toArray(Long[]::new), emptyToZero);
        // Nạp lại lớp đang nằm trong phiên, nếu không lần ghi sau sẽ đè sĩ số cũ lên số vừa đếm.
        for (Long id : ids) {
            SchoolClass managed = entityManager().find(SchoolClass.class, id);
            if (managed != null) {
                entityManager().refresh(managed);
            }
        }
    }

    /** Ghi lần sửa cuối vào hồ sơ năm học của lớp, nếu trường đã xác nhận năm học đó. */
    private void touchYear(Student item) {
        SchoolClass c = item.getSchoolClass();
        if (yearLock == null || c == null || c.getSchoolYear() == null) {
            return;
        }
        Long school = item.getSchool().getId();
        yearLock.touched(school, c.getSchoolYear().getId(),
                yearLock.campusOfRoom(c.getRoom() == null ? null : c.getRoom().getId(), school));
    }

    private SchoolYearLock yearLock;

    @Autowired
    void setYearLock(SchoolYearLock yearLock) {
        this.yearLock = yearLock;
    }

    @Override
    protected List<String> searchFields() {
        return List.of("code", "name");
    }

    /** Lọc thêm theo lớp, năm học, khối và giới tính. */
    @Override
    protected Specification<Student> ownedFilters(ListParams params) {
        List<Specification<Student>> specs = new ArrayList<>();
        specs.add(CatalogSpecifications.referenceFilter(params, "schoolClass"));
        for (ListParams.Criterion criterion : params.filters()) {
            String field = criterion.field();
            String value = criterion.value() == null ? "" : criterion.value().trim();
            switch (field) {
                case "class.id", "classId" -> specs.add(classPath("id", value));
                case "schoolYear.id", "schoolYearId" -> specs.add(classPath("schoolYear", value));
                case "grade.id", "gradeId" -> specs.add(classPath("grade", value));
                case "gender" -> specs.add(genderIs(value));
                default -> {
                }
            }
        }
        return Specification.allOf(specs);
    }

    /**
     * Lọc theo thuộc tính của lớp. {@code attr} là "id" thì lọc chính lớp. Giá trị không phải số thì không có dòng nào.
     */
    private static Specification<Student> classPath(String attr, String value) {
        Long id;
        try {
            id = Long.parseLong(value);
        } catch (NumberFormatException e) {
            return (root, query, cb) -> cb.disjunction();
        }
        return (root, query, cb) -> {
            var join = root.join("schoolClass", JoinType.INNER);
            return cb.equal("id".equals(attr) ? join.get("id") : join.get(attr).get("id"), id);
        };
    }

    private static Specification<Student> genderIs(String value) {
        if ("none".equalsIgnoreCase(value)) {
            return (root, query, cb) -> cb.isNull(root.get("gender"));
        }
        for (StudentGender g : StudentGender.values()) {
            if (g.name().equalsIgnoreCase(value)) {
                return (root, query, cb) -> cb.equal(root.get("gender"), g);
            }
        }
        return (root, query, cb) -> cb.disjunction();
    }

    /**
     * Mã học sinh không trùng trong cùng năm học của trường, báo lỗi kèm lớp đang giữ mã.
     * Sửa mà không đổi mã thì không kiểm cả năm, để dữ liệu cũ vẫn sửa được ô khác.
     */
    @Override
    protected Optional<Student> findSameCode(Student item, String code) {
        if (item.getSchoolClass() == null) {
            return Optional.empty();
        }
        if (item.getId() == null || item.getCode() == null || !item.getCode().equalsIgnoreCase(code.trim())) {
            requireCodeFreeInYear(item, item.getSchoolClass(), code);
        }
        return students.findFirstBySchoolClassIdAndCodeIgnoreCase(item.getSchoolClass().getId(), code);
    }

    @Override
    protected String codeTakenMessage(String code) {
        return "Lớp đã có học sinh mã %s".formatted(code);
    }

    private CampusScope campusScope;

    @Autowired
    void setCampusScope(CampusScope campusScope) {
        this.campusScope = campusScope;
    }

    @Override
    protected CampusRule<Student> campusRule() {
        return campusScope.byRoomAt("class", "schoolClass.room",
                s -> s.getSchoolClass() == null ? null : s.getSchoolClass().getRoom(), Student::getSchool);
    }
}
