package com.g123.sfems.module.security.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.module.security.user.service.LoginGuard;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Đổi mật khẩu với mật khẩu hiện tại sai: báo vào ô "Mật khẩu hiện tại" (422 — HT-T11), và đếm chung với đăng nhập sai,
 * đủ {@value LoginGuard#MAX_FAILURES} lần thì khoá tạm (HT-X01) — người cầm phiên bỏ quên không dò mật khẩu mãi được.
 *
 * <p>Lần sai được ghi trong giao dịch riêng (commit thật), nên bộ đếm được trả về 0 ở {@code finally}.
 */
@SpringBootTest
class ChangePasswordGuardTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @Test
    void wrongCurrentPasswordIsAFieldErrorAndLocksAfterFiveTries() throws Exception {
        String username = TestAccounts.schoolStaff(jdbc);
        User user = users.findByUsernameOrEmail(username).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + username);
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        String token = jwt.issueAccessToken(user, Instant.now());
        try {
            JsonNode last = null;
            for (int i = 1; i <= LoginGuard.MAX_FAILURES; i++) {
                MockHttpServletResponse response = mvc.perform(post("/api/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content(json.writeValueAsString(Map.of("currentPassword", "sai-mat-khau-" + i,
                                "newPassword", "Kh0ng-Doi-Duoc!2026")))).andReturn().getResponse();
                response.setCharacterEncoding("UTF-8");
                assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(422);
                last = json.readTree(response.getContentAsString());
                assertThat(last.path("errors").has("currentPassword")).isTrue();
            }
            assertThat(last.path("errors").path("currentPassword").asString()).contains("tạm khoá");
            assertThat(jdbc.queryForObject("SELECT login_locked_until > now() FROM users WHERE id = ?", Boolean.class,
                    user.getId())).isTrue();
        } finally {
            jdbc.update("UPDATE users SET failed_login_count = 0, login_locked_until = NULL WHERE id = ?", user.getId());
        }
    }
}
