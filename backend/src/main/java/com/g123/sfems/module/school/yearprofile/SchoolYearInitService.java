package com.g123.sfems.module.school.yearprofile;

import com.g123.sfems.module.school.staff.StaffAssignmentService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

    /** {@code copyStudents} trống = có. Chỉ áp dụng khi lên lớp tự động. */
    public record InitRequest(Long schoolYearId, Classes classes, Boolean copyAssignments, Boolean copyAdjustments,
            Boolean copyStudents) {
    }

    /** {@code students}: học sinh chuyển lên lớp mới. {@code graduated}: học sinh lớp cuối cấp, ra trường, không chuyển. */
    public record InitResult(int schools, int classes, int students, int graduated, int assignments, int adjustments,
            int skippedAdjustments) {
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
        Long from = jdbc.queryForList("""
                SELECT p.id FROM school_years p, school_years y WHERE y.id = ? AND p.start_date < y.start_date
                ORDER BY p.start_date DESC LIMIT 1""", Long.class, year).stream().findFirst()
                .orElseThrow(() -> new FieldValidationException("schoolYearId", "Không có năm học trước để chép"));
        List<Long> schools = List.of(ownSchool());
        Classes mode = request.classes() == null ? Classes.PROMOTE : request.classes();
        int classes = 0;
        int students = 0;
        int graduated = 0;
        int staff = 0;
        int adjusted = 0;
        int skipped = 0;
        for (Long school : schools) {
            if (mode != Classes.EMPTY) {
                classes += copyClasses(school, from, year, mode);
            }
            if (mode == Classes.PROMOTE && !Boolean.FALSE.equals(request.copyStudents())) {
                int[] r = promoteStudents(school, from, year);
                students += r[0];
                graduated += r[1];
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
        return new InitResult(schools.size(), classes, students, graduated, staff, adjusted, skipped);
    }

    /**
     * Kết chuyển học sinh: học sinh đang học của mỗi lớp năm trước sang lớp lên lớp tương ứng của năm mới ("10A1" →
     * "11A1"), giữ mã, họ tên, ngày sinh, giới tính. Học sinh lớp khối cuối cấp ra trường, không chuyển. Học sinh đã
     * nghỉ (không hoạt động) không chuyển. Lớp mới đã có học sinh thì bỏ qua: chạy lại không nhân đôi, không đè danh sách
     * trường đã sửa. Học sinh lưu ban, chuyển trường: trường chuyển lớp, đổi trạng thái sau ở màn Học sinh. Sĩ số lớp mới
     * đếm lại theo danh sách.
     *
     * @return {chuyển được, ra trường}
     */
    int[] promoteStudents(Long school, Long from, Long year) {
        List<Map<String, Object>> source = jdbc.queryForList("""
                SELECT k.id, k.code, g.sort_order AS grade_sort, g.education_level_id,
                       (SELECT count(*)::int FROM students s WHERE s.class_id = k.id AND s.active) AS learners
                FROM school_classes k JOIN grades g ON g.id = k.grade_id
                WHERE k.school_id = ? AND k.school_year_id = ? AND k.active""", school, from);
        int moved = 0;
        int graduated = 0;
        Long user = CurrentUser.id().orElse(null);
        for (Map<String, Object> c : source) {
            int learners = ((Number) c.get("learners")).intValue();
            if (learners == 0) {
                continue;
            }
            boolean last = Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT NOT EXISTS (SELECT 1 FROM grades WHERE education_level_id = ? AND sort_order > ?)""",
                    Boolean.class, c.get("education_level_id"), c.get("grade_sort")));
            if (last) {
                graduated += learners;
                continue;
            }
            Long target = jdbc.queryForList("""
                    SELECT k.id FROM school_classes k
                    WHERE k.school_id = ? AND k.school_year_id = ? AND k.code = ?
                      AND NOT EXISTS (SELECT 1 FROM students s WHERE s.class_id = k.id)""", Long.class, school, year,
                    promote((String) c.get("code"))).stream().findFirst().orElse(null);
            if (target == null) {
                continue;
            }
            moved += jdbc.update("""
                    INSERT INTO students (school_id, class_id, code, full_name, birth_date, gender, sort_order, active,
                        note, created_at, created_by_id)
                    SELECT school_id, ?, code, full_name, birth_date, gender, sort_order, TRUE, note, now(), ?
                    FROM students WHERE class_id = ? AND active
                    ON CONFLICT (class_id, code) DO NOTHING""", target, user, c.get("id"));
            jdbc.update("""
                    UPDATE school_classes k
                    SET student_count = (SELECT count(*) FROM students s WHERE s.class_id = k.id AND s.active),
                        updated_at = now()
                    WHERE k.id = ?""", target);
        }
        return new int[] {moved, graduated};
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
