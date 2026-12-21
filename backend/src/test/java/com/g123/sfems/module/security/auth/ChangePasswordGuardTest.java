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
import java.util.concurrent.ThreadLocalRandom;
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
 * đủ {@value LoginGuard#MAX_FAILURES_PER_IP} lần từ cùng máy thì khoá tạm với máy đó (HT-X01) — người cầm phiên bỏ quên
 * không dò mật khẩu mãi được.
 *
 * <p>Lần sai được ghi trong giao dịch riêng (commit thật), nên bộ đếm được trả về 0 ở {@code finally}. Mỗi lượt chạy
 * dùng một IP ngẫu nhiên để khoá theo IP không ảnh hưởng test khác.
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
        String ip = "198.18." + ThreadLocalRandom.current().nextInt(256) + "." + ThreadLocalRandom.current().nextInt(256);
        try {
            JsonNode last = null;
            for (int i = 1; i <= LoginGuard.MAX_FAILURES_PER_IP; i++) {
                MockHttpServletResponse response = mvc.perform(post("/api/auth/change-password").with(r -> {
                            r.setRemoteAddr(ip);
                            return r;
                        })
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content(json.writeValueAsString(Map.of("currentPassword", "sai-mat-khau-" + i,
                                "newPassword", "Kh0ng-Doi-Duoc!2026")))).andReturn().getResponse();
                response.setCharacterEncoding("UTF-8");
                assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(422);
                last = json.readTree(response.getContentAsString());
                assertThat(last.path("errors").has("currentPassword")).isTrue();
            }
            assertThat(last.path("errors").path("currentPassword").asString()).isEqualTo(LoginGuard.lockMessage());
            // Khoá theo máy: cả tài khoản chưa khoá (mới 5 trong 20 lần), máy vừa thử thì bị từ chối kể cả trước khi so.
            assertThat(jdbc.queryForObject("SELECT login_locked_until IS NULL FROM users WHERE id = ?", Boolean.class,
                    user.getId())).isTrue();
            MockHttpServletResponse again = mvc.perform(post("/api/auth/change-password").with(r -> {
                        r.setRemoteAddr(ip);
                        return r;
                    })
                    .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                    .content(json.writeValueAsString(Map.of("currentPassword", "sai-mat-khau-nua",
                            "newPassword", "Kh0ng-Doi-Duoc!2026")))).andReturn().getResponse();
            again.setCharacterEncoding("UTF-8");
            assertThat(json.readTree(again.getContentAsString()).path("errors").path("currentPassword").asString())
                    .startsWith("Tài khoản tạm khoá");
        } finally {
            jdbc.update("UPDATE users SET failed_login_count = 0, login_locked_until = NULL WHERE id = ?", user.getId());
        }
    }
}
