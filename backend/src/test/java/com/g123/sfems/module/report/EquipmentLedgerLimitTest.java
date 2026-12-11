package com.g123.sfems.module.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.report.ReportService.Params;
import com.g123.sfems.module.report.ReportService.Report;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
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
 * Bảng theo dõi thiết bị (sổ) của một trường liệt kê ĐỦ thiết bị, kể cả khi trường có hơn 5.000 hồ sơ (BC-T05) —
 * trước đây cắt im lặng ở 5.000 dòng.
 */
@SpringBootTest
@Transactional
class EquipmentLedgerLimitTest {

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

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ledgerOfALargeSchoolIsComplete() {
        Long item = jdbc.queryForList("SELECT id FROM equipment WHERE status <> 'LOST' ORDER BY id LIMIT 1", Long.class)
                .stream().findFirst().orElse(null);
        Assumptions.assumeTrue(item != null, "Chưa có thiết bị");
        long school = jdbc.queryForObject("SELECT school_id FROM equipment WHERE id = ?", Long.class, item);
        // Nhân bản một hồ sơ cho trường vượt 5.000 thiết bị (mã khác nhau).
        String columns = jdbc.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_name = 'equipment' AND column_name NOT IN ('id', 'code') AND is_generated = 'NEVER'
                ORDER BY ordinal_position""", String.class).stream().collect(Collectors.joining(", "));
        jdbc.update("INSERT INTO equipment (code, " + columns + ") SELECT 'KT-SO-' || g, " + columns
                + " FROM equipment, generate_series(1, 5100) g WHERE id = ?", item);
        int onBook = jdbc.queryForObject("SELECT count(*)::int FROM equipment WHERE school_id = ? AND status <> 'LOST'",
                Integer.class, school);

        signInAdmin();
        Report ledger = reports.build("equipment-ledger", new Params(null, null, null, null, null, school, null, "all"));

        assertThat(onBook).isGreaterThan(5000);
        assertThat(ledger.rows()).hasSize(onBook);
        assertThat(ledger.subtitle()).doesNotContain("Chỉ hiện");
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
