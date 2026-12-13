package com.g123.sfems.module.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.report.ReportService.Params;
import com.g123.sfems.module.report.ReportService.Report;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import java.time.Instant;
import java.time.LocalDate;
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

/** Báo cáo kết quả kiểm kê (BC-05): các cột theo Báo cáo 3, đếm khớp biên bản. */
@SpringBootTest
@Transactional
class InventoryReportTest {

    /** Ngày kiểm kê xa, không đụng biên bản thật. */
    private static final LocalDate DAY = LocalDate.of(2098, 6, 15);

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
    long roomA;
    long roomB;

    @BeforeEach
    void pick() {
        List<Long> schools = jdbc.queryForList("SELECT school_id FROM rooms GROUP BY school_id HAVING COUNT(*) >= 2"
                + " ORDER BY school_id LIMIT 1", Long.class);
        List<Long> catalogs = jdbc.queryForList("SELECT id FROM equipment_catalogs ORDER BY id LIMIT 1", Long.class);
        List<String> admins = jdbc.queryForList("SELECT username FROM users WHERE user_type = 'SYSTEM' ORDER BY id LIMIT 1",
                String.class);
        Assumptions.assumeTrue(!schools.isEmpty() && !catalogs.isEmpty() && !admins.isEmpty(), "Thiếu dữ liệu nền");
        school = schools.get(0);
        List<Long> ids = jdbc.queryForList("SELECT id FROM rooms WHERE school_id = ? ORDER BY id LIMIT 2", Long.class, school);
        roomA = ids.get(0);
        roomB = ids.get(1);
        catalog = catalogs.get(0);
        signIn(admins.get(0));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    /** 5.3 BC05-01: 5 thiết bị — khớp, không thấy, sai vị trí, sai tình trạng, khớp — và 1 thiết bị thừa. */
    @Test
    void countsMatchTheMinutes() {
        long session = jdbc.queryForObject("INSERT INTO inventory_sessions (school_id, code, title, inventory_date, status,"
                + " created_at) VALUES (?, 'THU-KK-2098', 'Thử', ?, 'COMPLETED', now()) RETURNING id", Long.class,
                school, DAY);
        line(session, 1, true, roomA, "TOT");
        line(session, 2, false, null, null);
        line(session, 3, true, roomB, "TOT");
        line(session, 4, true, roomA, "KEM");
        line(session, 5, true, roomA, "TOT");
        jdbc.update("INSERT INTO inventory_surplus (session_id, line_no, catalog_id, name, quantity, room_id)"
                + " VALUES (?, 1, ?, 'Thừa', 1, ?)", session, catalog, roomA);

        Report report = reports.build("inventory", new Params(DAY, DAY, null, null, null, school, null, null));
        assertThat(report.columns()).extracting(ReportService.Column::key).containsExactly("code", "school",
                "inventory_date", "status", "items", "found", "missing", "surplus", "wrong_room", "wrong_condition");
        Map<String, Object> row = report.rows().stream().filter(r -> "THU-KK-2098".equals(r.get("code")))
                .findFirst().orElseThrow();
        assertThat(number(row, "items")).isEqualTo(5);
        assertThat(number(row, "found")).isEqualTo(4);
        assertThat(number(row, "missing")).isEqualTo(1);
        assertThat(number(row, "surplus")).isEqualTo(1);
        assertThat(number(row, "wrong_room")).isEqualTo(1);
        assertThat(number(row, "wrong_condition")).isEqualTo(1);
        assertThat(row.get("status")).isEqualTo("Hoàn tất");
    }

    private void line(long session, int no, boolean found, Long foundRoom, String foundCondition) {
        long equipment = jdbc.queryForObject("""
                INSERT INTO equipment (school_id, code, name, catalog_id, status, room_id, condition, created_at)
                VALUES (?, 'TEST-' || gen_random_uuid(), 'Thiết bị thử', ?, 'IN_USE', ?, 'TOT', now()) RETURNING id""",
                Long.class, school, catalog, roomA);
        jdbc.update("INSERT INTO inventory_lines (session_id, line_no, equipment_id, expected_room_id, expected_condition,"
                + " found, found_room_id, found_condition) VALUES (?, ?, ?, ?, 'TOT', ?, ?, ?)",
                session, no, equipment, roomA, found, foundRoom, foundCondition);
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
