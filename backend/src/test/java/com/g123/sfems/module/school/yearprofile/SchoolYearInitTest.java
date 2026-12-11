package com.g123.sfems.module.school.yearprofile;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.support.TestAccounts;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;

/** Khởi tạo năm học mới (§4): lên lớp tự động cả lớp lẫn học sinh, khối cuối cấp ra trường; phân công chép, bỏ người đã nghỉ. */
@SpringBootTest
@Transactional
class SchoolYearInitTest {

    @Autowired
    SchoolYearInitService init;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtService jwt;

    @Autowired
    JwtDecoder decoder;

    @Autowired
    UserRepository users;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void promoteMovesClassesUpAndGraduatesTheLastGrade() {
        assertThat(SchoolYearInitService.promote("6A1")).isEqualTo("7A1");
        assertThat(SchoolYearInitService.promote("10C12")).isEqualTo("11C12");
        assertThat(SchoolYearInitService.promote("Lop chuyen")).isEqualTo("Lop chuyen");
    }

    @Test
    void newYearGetsPromotedClassesAndCopiedAssignments() {
        // Lãnh đạo trường thử chọn theo vai (TestAccounts). Khối đầu / khối cuối lấy theo cấp học của trường thử
        // (THCS 6 – 9 trên CSDL dev / CI, THPT 10 – 12 trên qltb_main), khối cuối ra trường.
        Long school = TestAccounts.school(jdbc);
        signIn(TestAccounts.schoolLeader(jdbc));
        Long current = jdbc.queryForObject("SELECT id FROM school_years WHERE is_current", Long.class);
        // Năm học kế tiếp ngay sau năm hiện tại (đã có trong danh mục thì dùng, chưa có thì thêm).
        Long target = jdbc.queryForList("""
                SELECT n.id FROM school_years n, school_years c WHERE c.is_current AND n.start_date > c.start_date
                ORDER BY n.start_date LIMIT 1""", Long.class).stream().findFirst().orElseGet(() -> jdbc.queryForObject("""
                INSERT INTO school_years (code, name, start_date, end_date, created_at)
                VALUES ('TEST-2099', 'Năm học thử 2099', DATE '2099-09-05', DATE '2100-05-31', now()) RETURNING id""",
                Long.class));
        jdbc.update("DELETE FROM students WHERE class_id IN (SELECT id FROM school_classes WHERE school_id = ?"
                + " AND school_year_id = ?)", school, target);
        jdbc.update("DELETE FROM school_classes WHERE school_id = ? AND school_year_id = ?", school, target);
        jdbc.update("DELETE FROM staff_assignments WHERE school_id = ? AND school_year_id = ?", school, target);
        // Lớp chưa ở khối cuối cấp = khối của nó còn khối sau trong cùng cấp học (như SchoolYearInitService).
        int notLast = jdbc.queryForObject("""
                SELECT count(*)::int FROM school_classes k JOIN grades g ON g.id = k.grade_id
                WHERE k.school_id = ? AND k.school_year_id = ? AND k.active
                  AND EXISTS (SELECT 1 FROM grades n WHERE n.education_level_id = g.education_level_id
                              AND n.sort_order > g.sort_order)""", Integer.class, school, current);
        Assumptions.assumeTrue(notLast > 0, "Trường mẫu chưa có lớp dưới khối cuối cấp");
        String firstGrade = jdbc.queryForObject("""
                SELECT g.name FROM grades g JOIN schools s ON s.education_level_id = g.education_level_id AND s.id = ?
                ORDER BY g.sort_order LIMIT 1""", String.class, school);
        // Một lớp mẫu dưới khối cuối và tên khối kế tiếp của nó — sau khi lên lớp phải thấy "<mã mới>:<khối kế tiếp>".
        List<Map<String, Object>> sample = jdbc.queryForList("""
                SELECT k.code, (SELECT n.name FROM grades n WHERE n.education_level_id = g.education_level_id
                                AND n.sort_order > g.sort_order ORDER BY n.sort_order LIMIT 1) AS next_grade
                FROM school_classes k JOIN grades g ON g.id = k.grade_id
                WHERE k.school_id = ? AND k.school_year_id = ? AND k.active
                  AND EXISTS (SELECT 1 FROM grades n WHERE n.education_level_id = g.education_level_id
                              AND n.sort_order > g.sort_order)
                ORDER BY k.code LIMIT 1""", school, current);
        int teachers = jdbc.queryForObject("""
                SELECT count(*)::int FROM staff_assignments a JOIN staff st ON st.id = a.staff_id
                WHERE a.school_id = ? AND a.school_year_id = ? AND st.active AND st.staff_type = 'TEACHER'""",
                Integer.class, school, current);
        // Khối cuối cấp theo cấp học của trường thử ("Lớp 12" ở THPT, "Lớp 9" ở THCS).
        String lastGrade = jdbc.queryForObject("""
                SELECT g.name FROM grades g JOIN schools s ON s.education_level_id = g.education_level_id AND s.id = ?
                ORDER BY g.sort_order DESC LIMIT 1""", String.class, school);
        String below = "<> '" + lastGrade + "'";
        String last = "= '" + lastGrade + "'";
        // Học sinh thử (giao dịch test hoàn tác): một em đang học và một em đã nghỉ ở lớp dưới khối cuối, một em khối cuối.
        addStudent(school, current, below, "TEST-HS-1", true);
        addStudent(school, current, below, "TEST-HS-2", false);
        addStudent(school, current, last, "TEST-HS-3", true);
        // Học sinh đang học: lớp dưới khối cuối lên lớp, khối cuối ra trường. Em đã nghỉ không chuyển.
        int movable = jdbc.queryForObject("SELECT count(*)::int FROM students s JOIN school_classes k ON k.id = s.class_id"
                + " JOIN grades g ON g.id = k.grade_id WHERE k.school_id = ? AND k.school_year_id = ? AND k.active"
                + " AND s.active AND g.name " + below, Integer.class, school, current);
        int leaving = jdbc.queryForObject("SELECT count(*)::int FROM students s JOIN school_classes k ON k.id = s.class_id"
                + " JOIN grades g ON g.id = k.grade_id WHERE k.school_id = ? AND k.school_year_id = ? AND k.active"
                + " AND s.active AND g.name " + last, Integer.class, school, current);
        makeCurrent(target);
        SchoolYearInitService.InitResult r = init.init(new SchoolYearInitService.InitRequest(target,
                SchoolYearInitService.Classes.PROMOTE, true, true, true));
        assertThat(r.classes()).isEqualTo(notLast);
        assertThat(r.assignments()).isEqualTo(teachers);
        assertThat(r.students()).isEqualTo(movable).isPositive();
        assertThat(jdbc.queryForObject("SELECT count(*)::int FROM students s JOIN school_classes k ON k.id = s.class_id"
                + " WHERE k.school_id = ? AND k.school_year_id = ? AND s.code LIKE 'TEST-HS-%'", Integer.class, school,
                target)).isEqualTo(1);
        assertThat(r.graduated()).isEqualTo(leaving);
        // Sĩ số lớp mới có học sinh bằng số học sinh của lớp.
        assertThat(jdbc.queryForObject("SELECT count(*)::int FROM school_classes k WHERE k.school_id = ?"
                + " AND k.school_year_id = ? AND EXISTS (SELECT 1 FROM students s WHERE s.class_id = k.id)"
                + " AND k.student_count <> (SELECT count(*) FROM students s WHERE s.class_id = k.id AND s.active)",
                Integer.class, school, target)).isZero();
        // Không còn lớp khối đầu cấp (chưa có ai lên). Lớp mẫu năm trước lên khối kế tiếp, ví dụ "11A1" thành "12A1".
        List<String> codes = jdbc.queryForList("SELECT k.code || ':' || g.name FROM school_classes k JOIN grades g"
                + " ON g.id = k.grade_id WHERE k.school_id = ? AND k.school_year_id = ?", String.class, school, target);
        assertThat(codes).noneMatch(c -> c.endsWith(":" + firstGrade));
        String code = (String) sample.get(0).get("code");
        if (!SchoolYearInitService.promote(code).equals(code)) {
            assertThat(codes).contains(SchoolYearInitService.promote(code) + ":" + sample.get(0).get("next_grade"));
        }
        // Chạy lại không nhân đôi lớp.
        SchoolYearInitService.InitResult again = init.init(new SchoolYearInitService.InitRequest(target,
                SchoolYearInitService.Classes.PROMOTE, true, true, true));
        assertThat(again.classes()).isZero();
        assertThat(again.students()).isZero();
        // Chạy lại: lớp mới đã có học sinh, các em lên lớp được báo "chưa chuyển", không bị lờ đi.
        assertThat(again.unplaced()).isEqualTo(movable);
    }

    @Test
    void studentsOfAClassAlreadyFilledAreReportedAsUnplaced() {
        Long school = TestAccounts.school(jdbc);
        signIn(TestAccounts.schoolLeader(jdbc));
        Long current = jdbc.queryForObject("SELECT id FROM school_years WHERE is_current", Long.class);
        Long target = nextYear();
        clearYear(school, target);
        addStudent(school, current, "<> 'Lớp 12'", "TEST-HS-DAY", true);
        SchoolYearInitService.StudentPlan me = init.preview(target).stream().filter(p -> p.code().equals("TEST-HS-DAY"))
                .findFirst().orElseThrow();
        String code = SchoolYearInitService.promote(me.fromClass());
        // Trường đã tự tạo lớp mới và nhập học sinh trước khi khai.
        Long klass = jdbc.queryForObject("""
                INSERT INTO school_classes (school_id, code, name, active, grade_id, school_year_id, student_count, created_at)
                SELECT ?, ?, ?, TRUE, n.id, ?, 1, now()
                FROM school_classes k JOIN grades g ON g.id = k.grade_id
                JOIN grades n ON n.education_level_id = g.education_level_id AND n.sort_order > g.sort_order
                WHERE k.school_id = ? AND k.school_year_id = ? AND k.code = ?
                ORDER BY n.sort_order LIMIT 1 RETURNING id""", Long.class, school, code, "Lớp " + code, target, school,
                current, me.fromClass());
        jdbc.update("INSERT INTO students (school_id, class_id, code, full_name, active, created_at)"
                + " VALUES (?, ?, 'TEST-HS-CO-SAN', 'Học sinh có sẵn', TRUE, now())", school, klass);
        int expected = jdbc.queryForObject("SELECT count(*)::int FROM students s JOIN school_classes k ON k.id = s.class_id"
                + " WHERE k.school_id = ? AND k.school_year_id = ? AND k.code = ? AND s.active", Integer.class, school,
                current, me.fromClass());
        SchoolYearInitService.InitResult r = init.init(new SchoolYearInitService.InitRequest(target,
                SchoolYearInitService.Classes.PROMOTE, false, false, true));
        assertThat(r.unplaced()).isEqualTo(expected);
        assertThat(r.unplacedClasses()).contains(code);
        assertThat(jdbc.queryForObject("SELECT count(*)::int FROM students WHERE class_id = ?", Integer.class, klass))
                .isEqualTo(1);
    }

    @Test
    void promotedClassWithNobodyMovingUpCountsZero() {
        Long school = TestAccounts.school(jdbc);
        signIn(TestAccounts.schoolLeader(jdbc));
        Long current = jdbc.queryForObject("SELECT id FROM school_years WHERE is_current", Long.class);
        Long target = nextYear();
        clearYear(school, target);
        addStudent(school, current, "<> 'Lớp 12'", "TEST-HS-NGHI", true);
        List<SchoolYearInitService.StudentPlan> plan = init.preview(target);
        String from = plan.stream().filter(p -> p.code().equals("TEST-HS-NGHI")).findFirst().orElseThrow().fromClass();
        // Sĩ số năm trước khác 0 (lớp mới chép sang), rồi cả lớp không chuyển.
        jdbc.update("UPDATE school_classes SET student_count = 99 WHERE school_id = ? AND school_year_id = ? AND code = ?",
                school, current, from);
        List<SchoolYearInitService.StudentDecision> leave = plan.stream().filter(p -> p.fromClass().equals(from))
                .map(p -> new SchoolYearInitService.StudentDecision(p.studentId(), SchoolYearInitService.Outcome.LEAVE))
                .toList();
        init.init(new SchoolYearInitService.InitRequest(target, SchoolYearInitService.Classes.PROMOTE, false, false, true,
                leave));
        assertThat(jdbc.queryForObject("SELECT student_count FROM school_classes WHERE school_id = ? AND school_year_id = ?"
                + " AND code = ?", Integer.class, school, target, SchoolYearInitService.promote(from))).isZero();
    }

    private Long nextYear() {
        return jdbc.queryForList("""
                SELECT n.id FROM school_years n, school_years c WHERE c.is_current AND n.start_date > c.start_date
                ORDER BY n.start_date LIMIT 1""", Long.class).stream().findFirst().orElseGet(() -> jdbc.queryForObject("""
                INSERT INTO school_years (code, name, start_date, end_date, created_at)
                VALUES ('TEST-2099', 'Năm học thử 2099', DATE '2099-09-05', DATE '2100-05-31', now()) RETURNING id""",
                Long.class));
    }

    private void clearYear(Long school, Long year) {
        jdbc.update("DELETE FROM students WHERE class_id IN (SELECT id FROM school_classes WHERE school_id = ?"
                + " AND school_year_id = ?)", school, year);
        jdbc.update("DELETE FROM school_classes WHERE school_id = ? AND school_year_id = ?", school, year);
    }

    @Test
    void reviewedDecisionsRepeatOrKeepStudentsBack() {
        Long school = TestAccounts.school(jdbc);
        signIn(TestAccounts.schoolLeader(jdbc));
        Long current = jdbc.queryForObject("SELECT id FROM school_years WHERE is_current", Long.class);
        Long target = jdbc.queryForList("""
                SELECT n.id FROM school_years n, school_years c WHERE c.is_current AND n.start_date > c.start_date
                ORDER BY n.start_date LIMIT 1""", Long.class).stream().findFirst().orElseGet(() -> jdbc.queryForObject("""
                INSERT INTO school_years (code, name, start_date, end_date, created_at)
                VALUES ('TEST-2099', 'Năm học thử 2099', DATE '2099-09-05', DATE '2100-05-31', now()) RETURNING id""",
                Long.class));
        jdbc.update("DELETE FROM students WHERE class_id IN (SELECT id FROM school_classes WHERE school_id = ?"
                + " AND school_year_id = ?)", school, target);
        jdbc.update("DELETE FROM school_classes WHERE school_id = ? AND school_year_id = ?", school, target);
        addStudent(school, current, "<> 'Lớp 12'", "TEST-HS-LB", true);
        addStudent(school, current, "<> 'Lớp 12'", "TEST-HS-CT", true);
        addStudent(school, current, "= 'Lớp 12'", "TEST-HS-12", true);

        // Bảng xem trước: chưa ghi gì, mặc định lên lớp / ra trường.
        List<SchoolYearInitService.StudentPlan> plan = init.preview(target);
        SchoolYearInitService.StudentPlan repeat = plan.stream().filter(p -> p.code().equals("TEST-HS-LB")).findFirst()
                .orElseThrow();
        SchoolYearInitService.StudentPlan away = plan.stream().filter(p -> p.code().equals("TEST-HS-CT")).findFirst()
                .orElseThrow();
        SchoolYearInitService.StudentPlan senior = plan.stream().filter(p -> p.code().equals("TEST-HS-12")).findFirst()
                .orElseThrow();
        assertThat(repeat.outcome()).isEqualTo(SchoolYearInitService.Outcome.PROMOTE);
        assertThat(repeat.toClass()).isEqualTo(SchoolYearInitService.promote(repeat.fromClass()));
        assertThat(senior.outcome()).isEqualTo(SchoolYearInitService.Outcome.GRADUATE);
        assertThat(jdbc.queryForObject("SELECT count(*)::int FROM school_classes WHERE school_id = ? AND school_year_id = ?",
                Integer.class, school, target)).isZero();

        // Trường sửa: một em lưu ban, một em chuyển trường, em lớp 12 lưu ban.
        makeCurrent(target);
        SchoolYearInitService.InitResult r = init.init(new SchoolYearInitService.InitRequest(target,
                SchoolYearInitService.Classes.PROMOTE, false, false, true, List.of(
                        new SchoolYearInitService.StudentDecision(repeat.studentId(), SchoolYearInitService.Outcome.REPEAT),
                        new SchoolYearInitService.StudentDecision(away.studentId(), SchoolYearInitService.Outcome.LEAVE),
                        new SchoolYearInitService.StudentDecision(senior.studentId(), SchoolYearInitService.Outcome.REPEAT))));
        assertThat(r.repeated()).isEqualTo(2);
        assertThat(r.left()).isGreaterThanOrEqualTo(1);
        // Lưu ban: ở lại lớp cùng tên năm mới (lớp chưa có thì tạo, cùng khối).
        assertThat(jdbc.queryForObject("SELECT k.code FROM students s JOIN school_classes k ON k.id = s.class_id"
                + " WHERE k.school_id = ? AND k.school_year_id = ? AND s.code = 'TEST-HS-LB'", String.class, school, target))
                .isEqualTo(repeat.fromClass());
        assertThat(jdbc.queryForObject("SELECT k.code FROM students s JOIN school_classes k ON k.id = s.class_id"
                + " WHERE k.school_id = ? AND k.school_year_id = ? AND s.code = 'TEST-HS-12'", String.class, school, target))
                .isEqualTo(senior.fromClass());
        // Chuyển trường: không sang năm mới.
        assertThat(jdbc.queryForObject("SELECT count(*)::int FROM students s JOIN school_classes k ON k.id = s.class_id"
                + " WHERE k.school_id = ? AND k.school_year_id = ? AND s.code = 'TEST-HS-CT'", Integer.class, school, target))
                .isZero();
    }

    @Test
    void promotedStudentMayMoveToAnotherClassOfTheNextGrade() {
        Long school = TestAccounts.school(jdbc);
        signIn(TestAccounts.schoolLeader(jdbc));
        Long current = jdbc.queryForObject("SELECT id FROM school_years WHERE is_current", Long.class);
        Long target = jdbc.queryForList("""
                SELECT n.id FROM school_years n, school_years c WHERE c.is_current AND n.start_date > c.start_date
                ORDER BY n.start_date LIMIT 1""", Long.class).stream().findFirst().orElseGet(() -> jdbc.queryForObject("""
                INSERT INTO school_years (code, name, start_date, end_date, created_at)
                VALUES ('TEST-2099', 'Năm học thử 2099', DATE '2099-09-05', DATE '2100-05-31', now()) RETURNING id""",
                Long.class));
        jdbc.update("DELETE FROM students WHERE class_id IN (SELECT id FROM school_classes WHERE school_id = ?"
                + " AND school_year_id = ?)", school, target);
        jdbc.update("DELETE FROM school_classes WHERE school_id = ? AND school_year_id = ?", school, target);
        addStudent(school, current, "<> 'Lớp 12'", "TEST-HS-XL", true);
        SchoolYearInitService.StudentPlan me = init.preview(target).stream().filter(p -> p.code().equals("TEST-HS-XL"))
                .findFirst().orElseThrow();
        // Lớp khác cùng khối năm trước → lớp lên khối của nó là chỗ xếp được.
        String other = jdbc.queryForList("""
                SELECT k.code FROM school_classes k JOIN grades g ON g.id = k.grade_id
                WHERE k.school_id = ? AND k.school_year_id = ? AND k.active AND g.name = ? AND k.code <> ?
                ORDER BY k.code LIMIT 1""", String.class, school, current, me.grade(), me.fromClass()).stream()
                .findFirst().orElse(null);
        Assumptions.assumeTrue(other != null, "Trường mẫu chỉ có một lớp trong khối");
        String wanted = SchoolYearInitService.promote(other);
        makeCurrent(target);
        init.init(new SchoolYearInitService.InitRequest(target, SchoolYearInitService.Classes.PROMOTE, false, false, true,
                List.of(new SchoolYearInitService.StudentDecision(me.studentId(), SchoolYearInitService.Outcome.PROMOTE,
                        wanted))));
        assertThat(jdbc.queryForObject("SELECT k.code FROM students s JOIN school_classes k ON k.id = s.class_id"
                + " WHERE k.school_id = ? AND k.school_year_id = ? AND s.code = 'TEST-HS-XL'", String.class, school, target))
                .isEqualTo(wanted);
    }

    @Test
    void studentCannotBePlacedInAClassOfAnotherGrade() {
        Long school = TestAccounts.school(jdbc);
        signIn(TestAccounts.schoolLeader(jdbc));
        Long current = jdbc.queryForObject("SELECT id FROM school_years WHERE is_current", Long.class);
        Long target = jdbc.queryForList("""
                SELECT n.id FROM school_years n, school_years c WHERE c.is_current AND n.start_date > c.start_date
                ORDER BY n.start_date LIMIT 1""", Long.class).stream().findFirst().orElseGet(() -> jdbc.queryForObject("""
                INSERT INTO school_years (code, name, start_date, end_date, created_at)
                VALUES ('TEST-2099', 'Năm học thử 2099', DATE '2099-09-05', DATE '2100-05-31', now()) RETURNING id""",
                Long.class));
        jdbc.update("DELETE FROM students WHERE class_id IN (SELECT id FROM school_classes WHERE school_id = ?"
                + " AND school_year_id = ?)", school, target);
        jdbc.update("DELETE FROM school_classes WHERE school_id = ? AND school_year_id = ?", school, target);
        addStudent(school, current, "<> 'Lớp 12'", "TEST-HS-SAI", true);
        SchoolYearInitService.StudentPlan me = init.preview(target).stream().filter(p -> p.code().equals("TEST-HS-SAI"))
                .findFirst().orElseThrow();
        // Lên lớp mà xếp vào lớp cùng khối cũ (không phải khối trên) thì bị chặn.
        makeCurrent(target);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> init.init(new SchoolYearInitService.InitRequest(target,
                SchoolYearInitService.Classes.PROMOTE, false, false, true,
                List.of(new SchoolYearInitService.StudentDecision(me.studentId(), SchoolYearInitService.Outcome.PROMOTE,
                        me.fromClass())))))
                .isInstanceOf(com.g123.sfems.shared.exception.FieldValidationException.class);
    }

    @Test
    void lastGradeCannotBePromoted() {
        Long school = TestAccounts.school(jdbc);
        signIn(TestAccounts.schoolLeader(jdbc));
        Long current = jdbc.queryForObject("SELECT id FROM school_years WHERE is_current", Long.class);
        Long target = jdbc.queryForList("""
                SELECT n.id FROM school_years n, school_years c WHERE c.is_current AND n.start_date > c.start_date
                ORDER BY n.start_date LIMIT 1""", Long.class).stream().findFirst().orElseGet(() -> jdbc.queryForObject("""
                INSERT INTO school_years (code, name, start_date, end_date, created_at)
                VALUES ('TEST-2099', 'Năm học thử 2099', DATE '2099-09-05', DATE '2100-05-31', now()) RETURNING id""",
                Long.class));
        jdbc.update("DELETE FROM students WHERE class_id IN (SELECT id FROM school_classes WHERE school_id = ?"
                + " AND school_year_id = ?)", school, target);
        jdbc.update("DELETE FROM school_classes WHERE school_id = ? AND school_year_id = ?", school, target);
        addStudent(school, current, "= 'Lớp 12'", "TEST-HS-12", true);
        Long id = jdbc.queryForObject("SELECT id FROM students WHERE code = 'TEST-HS-12' AND school_id = ?", Long.class, school);
        makeCurrent(target);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> init.init(new SchoolYearInitService.InitRequest(target,
                SchoolYearInitService.Classes.PROMOTE, false, false, true,
                List.of(new SchoolYearInitService.StudentDecision(id, SchoolYearInitService.Outcome.PROMOTE)))))
                .isInstanceOf(com.g123.sfems.shared.exception.FieldValidationException.class);
    }

    /** Thêm một học sinh thử vào lớp đầu tiên của năm {@code year} có tên khối thoả {@code grade} (VD "= 'Lớp 12'"). */
    /** Khai dữ liệu chỉ cho năm học hiện hành (NH-X02): năm thử thành năm hiện hành, trong giao dịch của test. */
    private void makeCurrent(Long year) {
        // Hai lệnh: chỉ mục duy nhất trên năm hiện hành kiểm từng dòng, bật năm mới trước khi tắt năm cũ là trùng.
        jdbc.update("UPDATE school_years SET is_current = FALSE WHERE is_current");
        jdbc.update("UPDATE school_years SET is_current = TRUE WHERE id = ?", year);
    }

    @Test
    void onlyTheCurrentYearCanBeInitialised() {
        signIn(TestAccounts.schoolLeader(jdbc));
        Long notCurrent = jdbc.queryForList("SELECT id FROM school_years WHERE NOT is_current ORDER BY start_date LIMIT 1",
                Long.class).stream().findFirst().orElse(null);
        Assumptions.assumeTrue(notCurrent != null, "Danh mục chỉ có một năm học");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> init.init(new SchoolYearInitService.InitRequest(notCurrent,
                SchoolYearInitService.Classes.PROMOTE, false, false, false, null)))
                .isInstanceOf(com.g123.sfems.shared.exception.FieldValidationException.class)
                .hasMessageContaining("năm học hiện hành");
    }

    private void addStudent(Long school, Long year, String grade, String code, boolean active) {
        // "Lớp 12" trong ca thử nghĩa là khối cuối cấp — đổi sang khối cuối thật theo cấp học của trường thử.
        String lastGrade = jdbc.queryForObject("""
                SELECT g.name FROM grades g JOIN schools s ON s.education_level_id = g.education_level_id AND s.id = ?
                ORDER BY g.sort_order DESC LIMIT 1""", String.class, school);
        grade = grade.replace("'Lớp 12'", "'" + lastGrade.replace("'", "''") + "'");
        Long klass = jdbc.queryForList("SELECT k.id FROM school_classes k JOIN grades g ON g.id = k.grade_id"
                + " WHERE k.school_id = ? AND k.school_year_id = ? AND k.active AND g.name " + grade
                + " ORDER BY k.code LIMIT 1", Long.class, school, year).stream().findFirst().orElse(null);
        Assumptions.assumeTrue(klass != null, "Trường mẫu thiếu lớp khối " + grade);
        jdbc.update("INSERT INTO students (school_id, class_id, code, full_name, active, created_at)"
                + " VALUES (?, ?, ?, 'Học sinh thử', ?, now())", school, klass, code, active);
    }

    private void signIn(String username) {
        User user = users.findByUsernameOrEmail(username).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + username);
        String token = jwt.issueAccessToken(user, Instant.now(), null);
        List<SimpleGrantedAuthority> granted = jdbc.queryForList("SELECT DISTINCT p.code FROM user_roles ur"
                + " JOIN role_permissions rp ON rp.role_id = ur.role_id JOIN permissions p ON p.id = rp.permission_id"
                + " WHERE ur.user_id = ?", String.class, user.getId()).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(decoder.decode(token), granted));
    }
}
