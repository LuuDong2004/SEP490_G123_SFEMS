package com.g123.sfems.module.security.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.module.security.role.api.dto.PermissionRef;
import com.g123.sfems.module.security.role.api.dto.RoleRequest;
import com.g123.sfems.module.security.role.service.RoleService;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/**
 * HT-05, 5.3 HT05-08 (D-002): xoá vai trò đang gán cho tài khoản bị từ chối với câu báo nói rõ vai đang gán cho bao nhiêu
 * tài khoản, không phải câu chung "dữ liệu vi phạm một ràng buộc". Chạy trong giao dịch, lùi hết sau mỗi ca.
 */
@SpringBootTest(properties = "app.portal.admin-mfa-required=false")
@Transactional
class RoleDeleteInUseTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    RoleService roles;

    @Autowired
    UserRepository users;

    @Autowired
    JwtService jwt;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @Autowired
    EntityManager em;

    MockMvc mvc;
    Role role;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        Long equipmentRead = jdbc.queryForObject("SELECT id FROM permissions WHERE code = 'equipment:read'", Long.class);
        role = roles.create(new RoleRequest("R5P1_XEM_THIET_BI", "Xem thiết bị thử", null, UserType.SCHOOL,
                List.of(new PermissionRef(equipmentRead))));
    }

    @Test
    @DisplayName("HT05-08: xoá vai đang gán cho 1 tài khoản → 409, nói rõ vai đang gán, vai không bị xoá")
    void deleteRoleInUseNamesTheAssignment() throws Exception {
        String staff = TestAccounts.schoolStaff(jdbc);
        long userId = users.findByUsernameOrEmail(staff).orElseThrow().getId();
        jdbc.update("INSERT INTO user_roles (user_id, role_id) VALUES (?, ?)", userId, role.getId());

        MockHttpServletResponse res = deleteAsAdmin(role.getId());
        assertThat(res.getStatus()).isEqualTo(409);
        assertThat(message(res)).isEqualTo("Vai trò R5P1_XEM_THIET_BI đang được gán cho 1 tài khoản"
                + " — gỡ vai trò khỏi các tài khoản đó ở màn Người dùng rồi xoá lại");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM roles WHERE id = ?", Integer.class, role.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Vai chưa gán cho ai → xoá được")
    void deleteUnusedRole() throws Exception {
        MockHttpServletResponse res = deleteAsAdmin(role.getId());
        assertThat(res.getStatus()).isEqualTo(200);
        em.flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM roles WHERE id = ?", Integer.class, role.getId())).isZero();
    }

    private MockHttpServletResponse deleteAsAdmin(long id) throws Exception {
        em.flush();
        User admin = users.findByUsernameOrEmail("admin").orElse(null);
        Assumptions.assumeTrue(admin != null, "Thiếu tài khoản admin");
        return mvc.perform(delete("/api/admin/roles/" + id)
                .header("Authorization", "Bearer " + jwt.issueAccessToken(admin, Instant.now())))
                .andReturn().getResponse();
    }

    private String message(MockHttpServletResponse res) throws Exception {
        return json.readTree(res.getContentAsString(StandardCharsets.UTF_8)).path("message").asString();
    }
}
