package com.g123.sfems.module.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

/** Số trường đã khai phòng trên bảng điều khiển phải tính cùng cơ sở với tỷ lệ đạt chuẩn CSVC ở cạnh nó. */
@SpringBootTest
@Transactional
class DashboardCampusTest {

    @Autowired
    DashboardService dashboard;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtService jwt;

    @Autowired
    JwtDecoder decoder;

    @Autowired
    UserRepository users;

    long school;

    @BeforeEach
    void signIn() {
        List<Map<String, Object>> found = jdbc.queryForList("""
                SELECT u.username, us.school_id FROM users u JOIN user_schools us ON us.id = u.id
                JOIN schools s ON s.id = us.school_id AND s.status = 'ACTIVE'
                WHERE us.campus_id IS NULL AND u.status = 'ACTIVE'
                  AND EXISTS (SELECT 1 FROM campuses c WHERE c.school_id = s.id AND c.is_primary AND c.active)
                ORDER BY u.id LIMIT 1""");
        Assumptions.assumeTrue(!found.isEmpty(), "Thiếu tài khoản của trường có cơ sở chính");
        school = ((Number) found.get(0).get("school_id")).longValue();
        User user = users.findByUsernameOrEmail((String) found.get(0).get("username")).orElseThrow();
        List<SimpleGrantedAuthority> granted = jdbc.queryForList("SELECT DISTINCT p.code FROM user_roles ur"
                + " JOIN role_permissions rp ON rp.role_id = ur.role_id JOIN permissions p ON p.id = rp.permission_id"
                + " WHERE ur.user_id = ?", String.class, user.getId()).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                decoder.decode(jwt.issueAccessToken(user, Instant.now(), null)), granted));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void schoolsWithRoomsAreCountedInsideTheCampus() {
        Long main = jdbc.queryForObject("SELECT id FROM campuses WHERE school_id = ? AND is_primary AND active", Long.class,
                school);
        long second = jdbc.queryForObject("INSERT INTO campuses (school_id, code, name, is_primary, created_at)"
                + " VALUES (?, 'THU-CS2', 'Cơ sở thử', FALSE, now()) RETURNING id", Long.class, school);
        jdbc.update("INSERT INTO rooms (school_id, code, name, campus_id, created_at) VALUES (?, 'THU-P1', 'Phòng thử', ?,"
                + " now())", school, main);
        assertThat(kpis(main).facilitySchools()).isEqualTo(1);
        // Cơ sở mới chưa khai phòng nào, phòng của cơ sở chính không được tính cho nó.
        assertThat(kpis(second).facilitySchools()).isZero();
        assertThat(kpis(second).facilityPercent()).isZero();
    }

    /** Gọi thẳng phần tính, bỏ qua bộ đệm dùng chung để số thử không lọt sang ứng dụng đang chạy. */
    private DashboardService.Kpis kpis(long campus) {
        DashboardService.Dashboard d = ReflectionTestUtils.invokeMethod(dashboard, "compute", "month", 7, campus, null);
        return d.kpis();
    }
}
