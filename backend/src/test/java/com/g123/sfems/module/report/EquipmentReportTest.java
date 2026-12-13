package com.g123.sfems.module.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.report.ReportService.Params;
import com.g123.sfems.module.report.ReportService.Report;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;

/** Báo cáo thiết bị (BC-02) và phụ đề khi xuất kèm mã trường khác (BC-06). */
@SpringBootTest
@Transactional
class EquipmentReportTest {

    @Autowired
    ReportService reports;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtService jwt;

    @Autowired
    JwtDecoder decoder;

    @Autowired
    UserRepository users;

    long school;
    long catalog;

    @BeforeEach
    void pick() {
        List<Long> schools = jdbc.queryForList("SELECT id FROM schools ORDER BY id LIMIT 1", Long.class);
        List<Long> catalogs = jdbc.queryForList("SELECT id FROM equipment_catalogs ORDER BY id LIMIT 1", Long.class);
        List<String> admins = jdbc.queryForList("SELECT username FROM users WHERE user_type = 'SYSTEM' ORDER BY id LIMIT 1",
                String.class);
        Assumptions.assumeTrue(!schools.isEmpty() && !catalogs.isEmpty() && !admins.isEmpty(), "Thiếu dữ liệu nền");
        school = schools.get(0);
        catalog = catalogs.get(0);
        signIn(admins.get(0));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    /** 5.3 BC02-01 (D-020): thiết bị Mất sau kiểm kê phải hiện ở cột Mất, tổng + Mất khớp danh sách thiết bị. */
    @Test
    void summaryShowsLostEquipmentSoItMatchesTheEquipmentList() {
        equipment("IN_USE", 1_000_000);
        equipment("IN_STOCK", 2_000_000);
        equipment("LOST", 4_000_000);

        Map<String, Object> row = schoolRow("equipment-by-school");
        long onList = jdbc.queryForObject("SELECT COUNT(*) FROM equipment WHERE school_id = ?", Long.class, school);
        long lost = jdbc.queryForObject("SELECT COUNT(*) FROM equipment WHERE school_id = ? AND status = 'LOST'",
                Long.class, school);
        assertThat(row).containsKey("lost");
        assertThat(number(row, "lost")).isEqualTo(lost).isPositive();
        assertThat(number(row, "total") + number(row, "lost")).isEqualTo(onList);
        assertThat(number(row, "in_use") + number(row, "in_stock")).isEqualTo(number(row, "total"));
        // Nguyên giá chỉ tính thiết bị còn trên sổ, cùng cách với bảng điều khiển.
        long value = jdbc.queryForObject("SELECT COALESCE(SUM(original_value), 0) FROM equipment"
                + " WHERE school_id = ? AND status <> 'LOST'", Long.class, school);
        assertThat(number(row, "original_value")).isEqualTo(value);
        assertThat(reports.build("equipment-by-school", params(null)).columns())
                .anyMatch(c -> c.key().equals("lost"));
    }

    /** Báo cáo theo trạng thái sử dụng có đủ ba trạng thái của thiết bị: Trong kho, Đang sử dụng, Mất. */
    @Test
    void byStatusHasALostColumn() {
        equipment("LOST", 0);
        Map<String, Object> row = schoolRow("equipment-by-status");
        long lost = jdbc.queryForObject("SELECT COUNT(*) FROM equipment WHERE school_id = ? AND status = 'LOST'",
                Long.class, school);
        assertThat(number(row, "lost")).isEqualTo(lost);
        assertThat(number(row, "in_use") + number(row, "in_stock")).isEqualTo(number(row, "total"));
    }

    /** Một trường chỉ còn thiết bị Mất vẫn có dòng, tổng 0 — không biến mất khỏi báo cáo. */
    @Test
    void schoolWithOnlyLostEquipmentStillHasARow() {
        jdbc.update("UPDATE equipment SET status = 'LOST' WHERE school_id = ?", school);
        equipment("LOST", 0);
        Map<String, Object> row = schoolRow("equipment-by-school");
        assertThat(number(row, "total")).isZero();
        assertThat(number(row, "lost")).isPositive();
    }

    /** 5.3 BC06-03: tài khoản trường gửi mã trường khác — phụ đề không ghi tên trường đó. */
    @Test
    void subtitleDoesNotNameASchoolOutsideTheViewersScope() {
        List<Map<String, Object>> staff = jdbc.queryForList("SELECT u.username, us.school_id FROM users u"
                + " JOIN user_schools us ON us.id = u.id WHERE u.user_type = 'SCHOOL' ORDER BY u.id LIMIT 1");
        Assumptions.assumeTrue(!staff.isEmpty(), "Thiếu tài khoản trường");
        long own = ((Number) staff.get(0).get("school_id")).longValue();
        List<Map<String, Object>> others = jdbc.queryForList("SELECT id, name FROM schools WHERE id <> ? ORDER BY id LIMIT 1",
                own);
        Assumptions.assumeTrue(!others.isEmpty(), "Cần ít nhất hai trường");
        signIn((String) staff.get(0).get("username"));
        Report report = reports.build("equipment-by-school", params(((Number) others.get(0).get("id")).longValue()));
        assertThat(report.rows()).isEmpty();
        assertThat(report.subtitle()).doesNotContain((String) others.get(0).get("name"));
    }

    private Map<String, Object> schoolRow(String name) {
        Report report = reports.build(name, params(school));
        assertThat(report.rows()).hasSize(1);
        return report.rows().get(0);
    }

    private static Params params(Long schoolId) {
        return new Params(null, null, null, null, null, schoolId, "school", null);
    }

    private void equipment(String status, long value) {
        jdbc.update("""
                INSERT INTO equipment (school_id, code, name, catalog_id, status, original_value, created_at)
                VALUES (?, 'TEST-' || gen_random_uuid(), 'Thiết bị thử', ?, ?, ?, now())""",
                school, catalog, status, value);
    }

    private static long number(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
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
