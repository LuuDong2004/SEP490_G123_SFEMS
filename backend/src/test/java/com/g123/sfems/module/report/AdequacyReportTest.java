package com.g123.sfems.module.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.report.ReportService.Params;
import com.g123.sfems.module.report.ReportService.Report;
import com.g123.sfems.module.school.procurement.AdequacyService;
import com.g123.sfems.module.school.procurement.AdequacyService.SchoolAdequacy;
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

/**
 * BC-03 (kịch bản SC-18): định mức, hiện có, thiếu, thừa, tỷ lệ đáp ứng theo đơn vị, môn học, khối lớp — cùng số với
 * tab Định mức &amp; nhu cầu (NC-01), và tài khoản trường chỉ thấy trường mình.
 */
@SpringBootTest
@Transactional
class AdequacyReportTest {

    private static final List<String> MEASURES = List.of("required", "current", "shortage", "surplus", "met", "unknown");

    private static final String[] LABELS = {"Số loại theo định mức", "Số loại hiện có", "Số loại thiếu", "Số loại thừa",
        "Số loại đủ", "Chưa tính được", "Tỷ lệ đáp ứng (%)"};

    @Autowired
    ReportService reports;

    @Autowired
    AdequacyService adequacy;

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

    /** Ba chiều cùng một dòng Tổng: mỗi thiết bị của một trường nằm ở đúng một nhóm. */
    @Test
    void everyGroupingAddsUpToTheSameTotal() {
        signInDepartment();
        Report bySchool = reports.build("adequacy", params("school", null));
        Report bySubject = reports.build("adequacy", params("subject", null));
        Report byGrade = reports.build("adequacy", params("grade", null));
        Assumptions.assumeTrue(sum(bySchool, "required") > 0, "Chưa có trường nào có danh mục tối thiểu");

        assertThat(bySchool.columns()).extracting(ReportService.Column::label).startsWith("Mã trường", "Trường", "Cấp học")
                .endsWith(LABELS).doesNotContain("Số loại thiết bị", "Loại đã đủ");
        assertThat(bySubject.columns()).extracting(ReportService.Column::label).containsExactly(
                java.util.stream.Stream.concat(java.util.stream.Stream.of("Môn học"), java.util.stream.Stream.of(LABELS))
                        .toArray(String[]::new));
        assertThat(byGrade.columns()).extracting(ReportService.Column::label).startsWith("Cấp học", "Khối lớp")
                .endsWith(LABELS);
        assertThat(bySubject.title()).endsWith("theo môn học");
        assertThat(byGrade.title()).endsWith("theo khối lớp");

        for (String key : MEASURES) {
            assertThat(sum(bySubject, key)).as("Môn học — " + key).isEqualTo(sum(bySchool, key));
            assertThat(sum(byGrade, key)).as("Khối lớp — " + key).isEqualTo(sum(bySchool, key));
        }
        Integer percent = (Integer) bySchool.totals().get("percent");
        assertThat(percent).isEqualTo(Math.round(sum(bySchool, "met") * 100f / sum(bySchool, "required")));
        assertThat(bySubject.totals().get("percent")).isEqualTo(percent);
        assertThat(byGrade.totals().get("percent")).isEqualTo(percent);

        for (Report r : List.of(bySchool, bySubject, byGrade)) {
            for (Map<String, Object> row : r.rows()) {
                // Đếm loại: đủ + thiếu + chưa tính được = số loại theo định mức; thừa nằm trong đủ; hiện có không vượt.
                assertThat(n(row, "met") + n(row, "shortage") + n(row, "unknown")).isEqualTo(n(row, "required"));
                assertThat(n(row, "surplus")).isLessThanOrEqualTo(n(row, "met"));
                assertThat(n(row, "current")).isLessThanOrEqualTo(n(row, "required"));
            }
        }
        assertThat(byGrade.rows()).extracting(row -> String.valueOf(row.get("name")))
                .allMatch(name -> name.startsWith("Khối ") || name.equals(AdequacyReports.SHARED_GRADES));
    }

    /** Dòng của một trường đúng bằng bảng Định mức &amp; nhu cầu (NC-01) của trường đó; gộp theo môn, khối cũng vậy. */
    @Test
    void schoolRowMatchesTheNc01Table() {
        signInDepartment();
        Report bySchool = reports.build("adequacy", params("school", null));
        Map<String, Object> row = bySchool.rows().stream().filter(r -> n(r, "required") > 0).findFirst().orElse(null);
        Assumptions.assumeTrue(row != null, "Chưa có trường nào có danh mục tối thiểu");
        long school = jdbc.queryForObject("SELECT id FROM schools WHERE code = ?", Long.class, row.get("code"));

        SchoolAdequacy a = adequacy.forSchool(school, null);
        Map<String, Long> expected = expected(a);
        for (String key : MEASURES) {
            assertThat(n(row, key)).as(key).isEqualTo(expected.get(key));
        }
        assertThat(row.get("percent")).isEqualTo(Math.round(a.met() * 100f / a.norms()));

        for (String group : List.of("subject", "grade")) {
            Report one = reports.build("adequacy", params(group, school));
            for (String key : MEASURES) {
                assertThat(sum(one, key)).as(group + " — " + key).isEqualTo(expected.get(key));
            }
            assertThat(one.totals().get("percent")).isEqualTo(row.get("percent"));
        }
    }

    /** Tài khoản trường: chỉ trường mình, ở mọi chiều; gửi mã trường khác lên thì rỗng. */
    @Test
    void schoolAccountSeesOnlyItsOwnSchool() {
        List<Map<String, Object>> staff = jdbc.queryForList("""
                SELECT u.username, us.school_id FROM users u JOIN user_schools us ON us.id = u.id
                WHERE u.user_type = 'SCHOOL' AND u.username = 'thcs.hieutruong'
                UNION ALL (SELECT u.username, us.school_id FROM users u JOIN user_schools us ON us.id = u.id
                           WHERE u.user_type = 'SCHOOL' ORDER BY u.id LIMIT 1)""");
        Assumptions.assumeTrue(!staff.isEmpty(), "Thiếu tài khoản trường");
        long own = ((Number) staff.get(0).get("school_id")).longValue();
        String ownCode = jdbc.queryForObject("SELECT code FROM schools WHERE id = ?", String.class, own);
        List<Long> others = jdbc.queryForList("SELECT id FROM schools WHERE id <> ? AND status = 'ACTIVE' ORDER BY id",
                Long.class, own);
        Assumptions.assumeTrue(!others.isEmpty(), "Cần ít nhất hai trường");
        signIn((String) staff.get(0).get("username"));

        Report bySchool = reports.build("adequacy", params("school", null));
        assertThat(bySchool.rows()).hasSizeLessThanOrEqualTo(1)
                .allSatisfy(r -> assertThat(r.get("code")).isEqualTo(ownCode));
        assertThat(bySchool.subtitle()).startsWith("Trường của tôi");

        Map<String, Long> expected = expected(adequacy.forSchool(own, null));
        for (String group : List.of("school", "subject", "grade")) {
            Report r = reports.build("adequacy", params(group, null));
            for (String key : MEASURES) {
                assertThat(sum(r, key)).as(group + " — " + key).isEqualTo(expected.get(key));
            }
            // Mã trường khác: ngoài phạm vi, không lộ số của trường đó.
            assertThat(reports.build("adequacy", params(group, others.get(0))).rows()).isEmpty();
        }
    }

    /** Năm học đã qua (số theo chuẩn của năm đó): ba chiều vẫn cùng một dòng Tổng. */
    @Test
    void pastYearGroupingsAddUpToTheSameTotal() {
        List<Long> past = jdbc.queryForList("SELECT id FROM school_years WHERE NOT is_current AND end_date < CURRENT_DATE"
                + " ORDER BY end_date DESC LIMIT 1", Long.class);
        List<String> staff = jdbc.queryForList("""
                SELECT u.username FROM users u JOIN user_schools us ON us.id = u.id WHERE u.user_type = 'SCHOOL'
                ORDER BY (u.username = 'thcs.hieutruong') DESC, u.id LIMIT 1""", String.class);
        Assumptions.assumeTrue(!past.isEmpty() && !staff.isEmpty(), "Thiếu năm học đã qua hoặc tài khoản trường");
        signIn(staff.get(0));
        List<Report> all = List.of("school", "subject", "grade").stream()
                .map(g -> reports.build("adequacy", new Params(null, null, null, null, null, null, g, null, null, null,
                        null, null, past.get(0))))
                .toList();
        for (String key : MEASURES) {
            assertThat(sum(all.get(1), key)).as("Môn học — " + key).isEqualTo(sum(all.get(0), key));
            assertThat(sum(all.get(2), key)).as("Khối lớp — " + key).isEqualTo(sum(all.get(0), key));
        }
        for (Report r : all) {
            for (Map<String, Object> row : r.rows()) {
                assertThat(n(row, "met") + n(row, "shortage")).isLessThanOrEqualTo(n(row, "required"));
                assertThat(n(row, "current")).isLessThanOrEqualTo(n(row, "required"));
            }
        }
    }

    /** Số loại của NC-01 cho một trường: dòng có ghi số, không tự chọn — đếm loại, không cộng số lượng. */
    private static Map<String, Long> expected(SchoolAdequacy a) {
        long current = a.rows().stream().filter(r -> r.minQuantity() != null && !r.optional() && r.current() > 0).count();
        return Map.of("required", (long) a.norms(), "current", current, "shortage", (long) a.shortItems(),
                "surplus", (long) a.surplusItems(), "met", (long) a.met(), "unknown", (long) a.unknown());
    }

    private static Params params(String group, Long schoolId) {
        return new Params(null, null, null, null, null, schoolId, group, null);
    }

    private static long sum(Report r, String key) {
        return r.rows().stream().mapToLong(row -> n(row, key)).sum();
    }

    private static long n(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }

    private void signInDepartment() {
        List<String> so = jdbc.queryForList("""
                SELECT username FROM users WHERE user_type = 'SO'
                ORDER BY (username = 'so.lanhdao') DESC, id LIMIT 1""", String.class);
        Assumptions.assumeTrue(!so.isEmpty(), "Thiếu tài khoản Sở");
        signIn(so.get(0));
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
