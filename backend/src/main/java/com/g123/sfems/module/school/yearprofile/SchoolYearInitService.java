package com.g123.sfems.module.school.yearprofile;

import com.g123.sfems.module.school.staff.StaffAssignmentService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Khởi tạo năm học mới (docs/du-lieu-theo-nam-hoc.md §4, màn C) từ năm học liền trước: lớp (lên lớp tự động / chép nguyên / để
 * trống), học sinh theo lớp khi lên lớp (lớp cuối cấp ra trường), phân công giáo viên (bỏ người đã nghỉ), điều chỉnh chuẩn của trường (chờ xác nhận lại, bỏ dòng danh mục đã đổi /
 * ngừng). CSVC, thiết bị liên tục nên không chép. Việc của TỪNG TRƯỜNG: lãnh đạo trường chạy cho trường mình. Sở và quản trị
 * không khởi tạo thay — Sở chỉ xem tiến độ, nhận báo khi trường xác nhận đã khai.
 */
@Service
public class SchoolYearInitService {

    public enum Classes { PROMOTE, COPY, EMPTY }

    /**
     * {@code copyStudents} trống = có. Chỉ áp dụng khi lên lớp tự động. {@code students}: kết quả từng học sinh trường đã
     * rà ở bước xem trước ({@link #preview}); trống = theo mặc định (đang học lên lớp, cuối cấp ra trường, đã nghỉ không
     * chuyển). Học sinh không có trong danh sách cũng theo mặc định.
     */
    public record InitRequest(Long schoolYearId, Classes classes, Boolean copyAssignments, Boolean copyAdjustments,
            Boolean copyStudents, List<StudentDecision> students) {

        public InitRequest(Long schoolYearId, Classes classes, Boolean copyAssignments, Boolean copyAdjustments,
                Boolean copyStudents) {
            this(schoolYearId, classes, copyAssignments, copyAdjustments, copyStudents, null);
        }
    }

    /**
     * Kết quả của một học sinh khi sang năm mới. {@code PROMOTE}: lên lớp ("10A1" → "11A1"). {@code REPEAT}: lưu ban, ở lại
     * lớp cùng tên năm mới. {@code GRADUATE}: lớp cuối cấp ra trường. {@code LEAVE}: không chuyển (nghỉ học, chuyển trường).
     */
    public enum Outcome { PROMOTE, REPEAT, GRADUATE, LEAVE }

    /**
     * Kết quả trường chọn cho một học sinh. {@code toClass}: lớp mới (mã lớp năm mới), trống = lớp theo kết quả
     * ("10A1" lên lớp → "11A1", lưu ban → "10A1"). Lên lớp được xếp vào lớp khác cùng khối mới ("10A1" → "11A2"), lưu ban
     * vào lớp khác cùng khối cũ.
     */
    public record StudentDecision(Long studentId, Outcome outcome, String toClass) {

        public StudentDecision(Long studentId, Outcome outcome) {
            this(studentId, outcome, null);
        }
    }

    /** Một dòng của bảng xem trước: học sinh năm trước, lớp cũ, kết quả mặc định và lớp mới theo kết quả đó. */
    public record StudentPlan(Long studentId, String code, String name, String birthDate, String gender,
            String fromClass, String grade, boolean lastGrade, boolean active, Outcome outcome, String toClass) {
    }

    /**
     * {@code students}: học sinh chuyển sang năm mới (lên lớp và lưu ban). {@code repeated}: trong đó lưu ban.
     * {@code graduated}: học sinh lớp cuối cấp ra trường. {@code left}: không chuyển (đã nghỉ, chuyển trường).
     * {@code unplaced}: học sinh trường chọn lên lớp hoặc lưu ban mà chưa chuyển được vì lớp mới đã có học sinh từ trước
     * ({@code unplacedClasses}), để trường thêm tay ở màn Học sinh.
     */
    public record InitResult(int schools, int classes, int students, int repeated, int graduated, int left,
            int unplaced, List<String> unplacedClasses, int assignments, int adjustments, int skippedAdjustments) {
    }

    /** Kết quả kết chuyển học sinh của một trường. */
    record Moved(int moved, int repeated, int graduated, int left, int created, int unplaced, Set<String> unplacedClasses) {
    }

    /** Chép điều chỉnh của trường sang năm mới — bảng điều chỉnh của trường cài (279). */
    public interface AdjustmentCopier {
        /** @return {chép được, bỏ qua} */
        int[] copy(Long schoolId, Long fromYearId, Long toYearId);
    }

    private static final Pattern LEADING = Pattern.compile("^(\\d{1,2})(.*)$");

    private final JdbcTemplate jdbc;
    private final RowLevelPrincipalResolver principals;
    private final StaffAssignmentService assignments;
    private final List<AdjustmentCopier> copiers;

    public SchoolYearInitService(JdbcTemplate jdbc, RowLevelPrincipalResolver principals,
            StaffAssignmentService assignments, List<AdjustmentCopier> copiers) {
        this.jdbc = jdbc;
        this.principals = principals;
        this.assignments = assignments;
        this.copiers = copiers;
    }

    @Transactional
    public InitResult init(InitRequest request) {
        if (request == null || request.schoolYearId() == null) {
            throw new FieldValidationException("schoolYearId", "Chọn năm học");
        }
        Long year = request.schoolYearId();
        // Chỉ khai cho năm học HIỆN HÀNH (NH-X02) — cùng luật màn hình hiện nút (SchoolYearProfileService.initYear). Khai
        // vào năm đã qua hay năm chưa tới sinh lớp, học sinh, phân công làm lệch số liệu năm đó.
        Boolean current = jdbc.queryForList("SELECT is_current FROM school_years WHERE id = ?", Boolean.class, year)
                .stream().findFirst().orElse(null);
        if (current == null) {
            throw new FieldValidationException("schoolYearId", "Năm học không tồn tại");
        }
        if (!current) {
            throw new FieldValidationException("schoolYearId",
                    "Chỉ khai dữ liệu được cho năm học hiện hành — năm học này đã qua hoặc chưa bắt đầu");
        }
        Long from = previousYear(year);
        List<Long> schools = List.of(ownSchool());
        Classes mode = request.classes() == null ? Classes.PROMOTE : request.classes();
        Map<Long, StudentDecision> decisions = new HashMap<>();
        if (request.students() != null) {
            for (StudentDecision d : request.students()) {
                if (d != null && d.studentId() != null && d.outcome() != null) {
                    decisions.put(d.studentId(), d);
                }
            }
        }
        int classes = 0;
        int students = 0;
        int repeated = 0;
        int graduated = 0;
        int left = 0;
        int unplaced = 0;
        Set<String> unplacedClasses = new TreeSet<>();
        int staff = 0;
        int adjusted = 0;
        int skipped = 0;
        for (Long school : schools) {
            if (mode != Classes.EMPTY) {
                classes += copyClasses(school, from, year, mode);
            }
            if (mode == Classes.PROMOTE && !Boolean.FALSE.equals(request.copyStudents())) {
                Moved r = promoteStudents(school, from, year, decisions);
                students += r.moved();
                repeated += r.repeated();
                graduated += r.graduated();
                left += r.left();
                classes += r.created();
                unplaced += r.unplaced();
                unplacedClasses.addAll(r.unplacedClasses());
            }
            if (!Boolean.FALSE.equals(request.copyAssignments())) {
                staff += assignments.copy(school, year, null).copied();
            }
            if (!Boolean.FALSE.equals(request.copyAdjustments())) {
                for (AdjustmentCopier c : copiers) {
                    int[] r = c.copy(school, from, year);
                    adjusted += r[0];
                    skipped += r[1];
                }
            }
        }
        return new InitResult(schools.size(), classes, students, repeated, graduated, left, unplaced,
                List.copyOf(unplacedClasses), staff, adjusted, skipped);
    }

    /**
     * Bảng xem trước khi khai (chưa ghi gì): mọi học sinh của các lớp năm liền trước, kết quả mặc định và lớp mới. Trường
     * rà, sửa từng em (lưu ban, nghỉ học…) rồi gửi lại trong {@link InitRequest#students()}.
     */
    @Transactional(readOnly = true)
    public List<StudentPlan> preview(Long schoolYearId) {
        if (schoolYearId == null) {
            throw new FieldValidationException("schoolYearId", "Chọn năm học");
        }
        Long from = previousYear(schoolYearId);
        return sourceStudents(ownSchool(), from).stream().map(r -> {
            Outcome o = defaultOutcome(r);
            return new StudentPlan(r.id(), r.code(), r.name(), r.birthDate(), r.gender(), r.classCode(), r.grade(),
                    r.lastGrade(), r.active(), o, targetCode(r, o));
        }).toList();
    }

    /** Học sinh một lớp năm trước, kèm khối và cờ khối cuối cấp. */
    private record Source(Long id, String code, String name, String birthDate, String gender, Long classId,
            String classCode, Long gradeId, String grade, boolean lastGrade, boolean active, Integer sortOrder) {
    }

    private List<Source> sourceStudents(Long school, Long from) {
        return jdbc.query("""
                SELECT s.id, s.code, s.full_name, s.birth_date::text, s.gender, k.id AS class_id, k.code AS class_code,
                       g.id AS grade_id, g.name AS grade_name, s.active, s.sort_order,
                       NOT EXISTS (SELECT 1 FROM grades n WHERE n.education_level_id = g.education_level_id
                                   AND n.sort_order > g.sort_order) AS last_grade
                FROM students s JOIN school_classes k ON k.id = s.class_id JOIN grades g ON g.id = k.grade_id
                WHERE k.school_id = ? AND k.school_year_id = ? AND k.active
                ORDER BY g.sort_order, k.code, s.sort_order NULLS LAST, s.full_name""",
                (rs, i) -> new Source(rs.getLong("id"), rs.getString("code"), rs.getString("full_name"),
                        rs.getString("birth_date"), rs.getString("gender"), rs.getLong("class_id"),
                        rs.getString("class_code"), rs.getLong("grade_id"), rs.getString("grade_name"),
                        rs.getBoolean("last_grade"), rs.getBoolean("active"), (Integer) rs.getObject("sort_order")),
                school, from);
    }

    private static Outcome defaultOutcome(Source r) {
        if (!r.active()) {
            return Outcome.LEAVE;
        }
        return r.lastGrade() ? Outcome.GRADUATE : Outcome.PROMOTE;
    }

    /** Lớp mới theo kết quả: lên lớp "10A1" → "11A1", lưu ban giữ "10A1"; ra trường, không chuyển thì không có lớp. */
    private static String targetCode(Source r, Outcome o) {
        return switch (o) {
            case PROMOTE -> promote(r.classCode());
            case REPEAT -> r.classCode();
            default -> null;
        };
    }

    /**
     * Kết chuyển học sinh theo kết quả từng em ({@code decisions}; em không có trong đó theo mặc định): lên lớp sang lớp
     * lên khối tương ứng của năm mới ("10A1" → "11A1"), lưu ban sang lớp cùng tên năm mới (chưa có thì tạo, cùng khối,
     * chủ nhiệm để trống), giữ mã, họ tên, ngày sinh, giới tính. Ra trường, không chuyển thì thôi. Lớp mới đã có học sinh
     * TỪ TRƯỚC thì không thêm (chạy lại không nhân đôi, không đè danh sách trường đã sửa), các em đó đếm vào "chưa chuyển"
     * kèm mã lớp để trường biết mà thêm tay. Sĩ số đếm lại theo danh sách cho lớp có em chuyển vào và cho mọi lớp lên lớp
     * từ một lớp năm trước có danh sách học sinh: cả lớp không ai lên thì sĩ số về 0, không giữ sĩ số năm trước chép sang.
     * Lớp năm trước không có danh sách (trường chỉ khai sĩ số) thì giữ sĩ số chép sang.
     */
    Moved promoteStudents(Long school, Long from, Long year, Map<Long, StudentDecision> decisions) {
        List<Source> source = sourceStudents(school, from);
        // Lớp năm trước theo khối: lớp mới chọn được = lớp lên khối của các lớp cùng khối (lên lớp), hoặc chính các lớp
        // cùng khối (lưu ban). Khối kế tiếp để tạo lớp lên lớp còn thiếu.
        Map<Long, Set<String>> gradeClasses = new HashMap<>();
        Map<Long, Long> nextGrade = new HashMap<>();
        jdbc.query("""
                SELECT k.code, k.grade_id,
                       (SELECT n.id FROM grades n WHERE n.education_level_id = g.education_level_id
                        AND n.sort_order > g.sort_order ORDER BY n.sort_order LIMIT 1) AS next_grade
                FROM school_classes k JOIN grades g ON g.id = k.grade_id
                WHERE k.school_id = ? AND k.school_year_id = ? AND k.active""", rs -> {
            long grade = rs.getLong("grade_id");
            gradeClasses.computeIfAbsent(grade, g -> new HashSet<>()).add(rs.getString("code"));
            Object next = rs.getObject("next_grade");
            if (next != null) {
                nextGrade.put(grade, ((Number) next).longValue());
            }
        }, school, from);
        // Lớp năm mới theo mã; lớp đã có học sinh trước lần chạy này thì không nhận thêm.
        Map<String, Long> targets = new HashMap<>();
        Set<Long> filled = new HashSet<>();
        jdbc.query("""
                SELECT k.id, k.code, EXISTS (SELECT 1 FROM students s WHERE s.class_id = k.id) AS filled
                FROM school_classes k WHERE k.school_id = ? AND k.school_year_id = ?""", rs -> {
            targets.put(rs.getString("code"), rs.getLong("id"));
            if (rs.getBoolean("filled")) {
                filled.add(rs.getLong("id"));
            }
        }, school, year);
        int moved = 0;
        int repeated = 0;
        int graduated = 0;
        int left = 0;
        int created = 0;
        int unplaced = 0;
        Set<String> unplacedClasses = new TreeSet<>();
        Set<Long> touched = new HashSet<>();
        Long user = CurrentUser.id().orElse(null);
        for (Source r : source) {
            StudentDecision d = decisions.get(r.id());
            Outcome o = d == null ? defaultOutcome(r) : d.outcome();
            if (o == Outcome.PROMOTE && r.lastGrade()) {
                throw new FieldValidationException("students",
                        "Học sinh " + r.name() + " (" + r.classCode() + ") học lớp cuối cấp, không lên lớp được — chọn ra trường hoặc lưu ban");
            }
            if (o == Outcome.GRADUATE && !r.lastGrade()) {
                throw new FieldValidationException("students",
                        "Học sinh " + r.name() + " (" + r.classCode() + ") chưa học lớp cuối cấp, không ra trường được");
            }
            if (o == Outcome.GRADUATE) {
                graduated++;
                continue;
            }
            if (o == Outcome.LEAVE) {
                left++;
                continue;
            }
            String code = targetCode(r, o);
            if (d != null && d.toClass() != null && !d.toClass().isBlank() && !d.toClass().strip().equals(code)) {
                String wanted = d.toClass().strip();
                Set<String> same = gradeClasses.getOrDefault(r.gradeId(), Set.of());
                Set<String> allowed = o == Outcome.PROMOTE
                        ? same.stream().map(SchoolYearInitService::promote).collect(Collectors.toSet())
                        : same;
                if (!allowed.contains(wanted)) {
                    throw new FieldValidationException("students", "Học sinh " + r.name() + " (" + r.classCode()
                            + ") không xếp được vào lớp " + wanted + " — chọn lớp " + (o == Outcome.PROMOTE
                                    ? "của khối trên" : "cùng khối"));
                }
                code = wanted;
            }
            Long target = targets.get(code);
            if (target == null) {
                // Lưu ban vào lớp cùng khối cũ; lên lớp vào khối kế tiếp. Lớp chưa có thì tạo, chủ nhiệm để trống.
                Long grade = o == Outcome.REPEAT ? r.gradeId() : nextGrade.get(r.gradeId());
                if (grade == null) {
                    unplaced++;
                    unplacedClasses.add(code);
                    continue;
                }
                target = jdbc.queryForObject("""
                        INSERT INTO school_classes (school_id, code, name, sort_order, active, grade_id, school_year_id,
                            student_count, created_at, created_by_id)
                        VALUES (?, ?, ?, NULL, TRUE, ?, ?, 0, now(), ?) RETURNING id""", Long.class, school, code,
                        "Lớp " + code, grade, year, user);
                targets.put(code, target);
                created++;
            }
            if (filled.contains(target)) {
                unplaced++;
                unplacedClasses.add(code);
                continue;
            }
            int n = jdbc.update("""
                    INSERT INTO students (school_id, class_id, code, full_name, birth_date, gender, sort_order, active,
                        note, created_at, created_by_id)
                    SELECT school_id, ?, code, full_name, birth_date, gender, sort_order, TRUE, note, now(), ?
                    FROM students WHERE id = ?
                    ON CONFLICT (class_id, code) DO NOTHING""", target, user, r.id());
            moved += n;
            if (n == 0) {
                // Trùng mã học sinh trong lớp mới (hai em cùng mã xếp chung một lớp).
                unplaced++;
                unplacedClasses.add(code);
            }
            if (o == Outcome.REPEAT) {
                repeated += n;
            }
            touched.add(target);
        }
        // Lớp lên lớp từ lớp năm trước có danh sách: sĩ số theo danh sách, kể cả khi không em nào chuyển vào.
        for (Source r : source) {
            Long k = r.lastGrade() ? null : targets.get(promote(r.classCode()));
            if (k != null && !filled.contains(k)) {
                touched.add(k);
            }
        }
        for (Long k : touched) {
            jdbc.update("""
                    UPDATE school_classes k
                    SET student_count = (SELECT count(*) FROM students s WHERE s.class_id = k.id AND s.active),
                        updated_at = now()
                    WHERE k.id = ?""", k);
        }
        return new Moved(moved, repeated, graduated, left, created, unplaced, unplacedClasses);
    }

    private Long previousYear(Long year) {
        return jdbc.queryForList("""
                SELECT p.id FROM school_years p, school_years y WHERE y.id = ? AND p.start_date < y.start_date
                ORDER BY p.start_date DESC LIMIT 1""", Long.class, year).stream().findFirst()
                .orElseThrow(() -> new FieldValidationException("schoolYearId", "Không có năm học trước để chép"));
    }

    /**
     * Lớp của năm trước sang năm mới, chỉ khi năm mới chưa có lớp nào (chạy lại không nhân đôi). Lên lớp: khối + 1, mã
     * "6A1" → "7A1", khối cuối cấp ra trường; chủ nhiệm để trống. Chép: nguyên khối, mã, chủ nhiệm. Sĩ số, phòng học giữ
     * để trường sửa.
     */
    int copyClasses(Long school, Long from, Long year, Classes mode) {
        Integer existing = jdbc.queryForObject(
                "SELECT count(*)::int FROM school_classes WHERE school_id = ? AND school_year_id = ?", Integer.class,
                school, year);
        if (existing != null && existing > 0) {
            return 0;
        }
        List<Map<String, Object>> source = jdbc.queryForList("""
                SELECT k.code, k.grade_id, g.code AS grade_code, g.sort_order AS grade_sort, g.education_level_id,
                       k.homeroom_teacher_id, k.room_id, k.student_count, k.sort_order, k.note
                FROM school_classes k JOIN grades g ON g.id = k.grade_id
                WHERE k.school_id = ? AND k.school_year_id = ? AND k.active""", school, from);
        int n = 0;
        Long user = CurrentUser.id().orElse(null);
        for (Map<String, Object> c : source) {
            Long grade = ((Number) c.get("grade_id")).longValue();
            String code = (String) c.get("code");
            Object homeroom = c.get("homeroom_teacher_id");
            Integer sort = (Integer) c.get("sort_order");
            if (mode == Classes.PROMOTE) {
                Map<String, Object> next = jdbc.queryForList("""
                        SELECT id, sort_order FROM grades WHERE education_level_id = ? AND sort_order > ?
                        ORDER BY sort_order LIMIT 1""", c.get("education_level_id"), c.get("grade_sort")).stream()
                        .findFirst().orElse(null);
                if (next == null) {
                    continue;
                }
                grade = ((Number) next.get("id")).longValue();
                code = promote(code);
                homeroom = null;
                sort = sort == null ? null : sort + 100;
            }
            n += jdbc.update("""
                    INSERT INTO school_classes (school_id, code, name, sort_order, active, note, grade_id, school_year_id,
                        homeroom_teacher_id, room_id, student_count, created_at, created_by_id)
                    VALUES (?, ?, ?, ?, TRUE, ?, ?, ?, ?, ?, ?, now(), ?)
                    ON CONFLICT (school_id, school_year_id, code) DO NOTHING""", school, code, "Lớp " + code, sort,
                    c.get("note"), grade, year, homeroom, c.get("room_id"), c.get("student_count"), user);
        }
        return n;
    }

    /** "6A1" → "7A1", "10C2" → "11C2"; mã không bắt đầu bằng số khối thì giữ nguyên. */
    static String promote(String code) {
        Matcher m = LEADING.matcher(code == null ? "" : code);
        return m.matches() ? (Integer.parseInt(m.group(1)) + 1) + m.group(2) : code;
    }

    private Long ownSchool() {
        RowLevelPrincipal p = principals.current().orElseThrow(() -> new AccessDeniedException("Chưa đăng nhập"));
        if (p.schoolId() == null) {
            throw new AccessDeniedException("Khởi tạo năm học là việc của từng trường — Sở không khởi tạo thay");
        }
        if (p.campusId() != null) {
            throw new AccessDeniedException("Tài khoản một điểm trường không khởi tạo được năm học");
        }
        return p.schoolId();
    }
}
