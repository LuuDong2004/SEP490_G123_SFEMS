package com.g123.sfems.module.school.facility;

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
import org.springframework.transaction.annotation.Transactional;

/** Số hạng mục trùng tên ở dải Cần hoàn thiện phải bằng số dòng của danh sách mở ra, không tính phòng ngừng sử dụng. */
@SpringBootTest
@Transactional
class FacilityTodoDuplicateNameTest {

    @Autowired
    FacilityTodoService todo;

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
    void setUp() {
        List<Map<String, Object>> found = jdbc.queryForList("""
                SELECT u.username, us.school_id FROM users u JOIN user_schools us ON us.id = u.id
                WHERE us.campus_id IS NULL AND u.status = 'ACTIVE' AND EXISTS (
                    SELECT 1 FROM user_roles ur JOIN role_permissions rp ON rp.role_id = ur.role_id
                    JOIN permissions p ON p.id = rp.permission_id WHERE ur.user_id = u.id AND p.code = 'rooms:read')
                ORDER BY u.id LIMIT 1""");
        Assumptions.assumeTrue(!found.isEmpty(), "Thiếu tài khoản trường");
        school = ((Number) found.get(0).get("school_id")).longValue();
        User user = users.findByUsernameOrEmail((String) found.get(0).get("username")).orElseThrow();
        List<SimpleGrantedAuthority> granted = jdbc.queryForList("SELECT DISTINCT p.code FROM user_roles ur"
                + " JOIN role_permissions rp ON rp.role_id = ur.role_id JOIN permissions p ON p.id = rp.permission_id"
                + " WHERE ur.user_id = ?", String.class, user.getId()).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                decoder.decode(jwt.issueAccessToken(user, Instant.now(), null)), granted));
        // Phòng đang có của trường ra khỏi phép đếm, giao dịch test sẽ rollback.
        jdbc.update("UPDATE rooms SET active = FALSE WHERE school_id = ?", school);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void roomOutOfUseIsNeitherCountedNorPaired() {
        room("THU-1", "Phòng Trùng", "DANG_SU_DUNG");
        room("THU-2", "Phòng Trùng", "NGUNG_SU_DUNG");
        assertThat(counted()).isZero();
        assertThat(todo.roomIds(school, "dup_name")).isEmpty();
    }

    @Test
    void countEqualsTheListItOpens() {
        long first = room("THU-1", "Phòng Trùng", "DANG_SU_DUNG");
        long second = room("THU-2", " phòng trùng", null);
        room("THU-3", "Phòng Trùng", "NGUNG_SU_DUNG");
        assertThat(todo.roomIds(school, "dup_name")).containsExactlyInAnyOrder(first, second);
        assertThat(counted()).isEqualTo(2);
    }

    private long counted() {
        return todo.todo(school).stream().filter(i -> i.key().equals("dup_name"))
                .mapToLong(FacilityTodoService.TodoItem::count).sum();
    }

    private long room(String code, String name, String usage) {
        return jdbc.queryForObject("INSERT INTO rooms (school_id, code, name, usage_status, created_at)"
                + " VALUES (?, ?, ?, ?, now()) RETURNING id", Long.class, school, code, name, usage);
    }
}
