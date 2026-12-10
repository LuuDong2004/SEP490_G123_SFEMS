package com.g123.sfems.module.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import java.time.Instant;
import java.util.List;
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

/** Bảng điều khiển trả nhãn trạng thái tiếng Việt, không phải mã thô (BC-X01). */
@SpringBootTest
@Transactional
class DashboardStatusLabelTest {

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

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void statusesAreLabelled() {
        Long item = jdbc.queryForList("SELECT id FROM equipment ORDER BY id LIMIT 1", Long.class).stream().findFirst()
                .orElse(null);
        Assumptions.assumeTrue(item != null, "Chưa có thiết bị");
        jdbc.update("UPDATE equipment SET status = 'LOST' WHERE id = ?", item);

        signInAdmin();
        List<DashboardService.Count> statuses = dashboard.build().statuses();

        assertThat(statuses).isNotEmpty();
        assertThat(statuses).allSatisfy(s -> assertThat(s.label()).isNotEqualTo(s.key()));
        assertThat(statuses).anySatisfy(s -> {
            assertThat(s.key()).isEqualTo("LOST");
            assertThat(s.label()).isEqualTo("Mất");
        });
    }

    private void signInAdmin() {
        String username = jdbc.queryForList("SELECT username FROM users WHERE user_type = 'SYSTEM' ORDER BY id LIMIT 1",
                String.class).stream().findFirst().orElse(null);
        User user = username == null ? null : users.findByUsernameOrEmail(username).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản quản trị");
        String token = jwt.issueAccessToken(user, Instant.now(), null);
        List<SimpleGrantedAuthority> granted = jdbc.queryForList("SELECT DISTINCT p.code FROM user_roles ur"
                + " JOIN role_permissions rp ON rp.role_id = ur.role_id JOIN permissions p ON p.id = rp.permission_id"
                + " WHERE ur.user_id = ?", String.class, user.getId()).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(decoder.decode(token), granted));
    }
}
