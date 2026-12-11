package com.g123.sfems.module.security.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.support.TestAccounts;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/**
 * Tài khoản bị ngưng, nhập ĐÚNG mật khẩu: câu báo nói rõ tài khoản bị khoá (HT-T04), không lẫn với sai mật khẩu. Sai mật
 * khẩu thì vẫn câu chung — không lộ trạng thái tài khoản cho người không biết mật khẩu.
 *
 * <p>Đăng nhập chạy ngoài giao dịch của test, nên trạng thái được ghi thật rồi trả lại ở {@code finally}.
 */
@SpringBootTest
class DisabledAccountLoginTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PasswordEncoder encoder;

    @Autowired
    ObjectMapper json;

    @Test
    void disabledAccountWithRightPasswordIsToldItIsLocked() throws Exception {
        String username = TestAccounts.schoolStaff(jdbc);
        Map<String, Object> row = jdbc.queryForMap("SELECT id, status, password_hash FROM users WHERE username = ?", username);
        String password = TestAccounts.passwordCandidates().stream()
                .filter(candidate -> encoder.matches(candidate, (String) row.get("password_hash"))).findFirst().orElse(null);
        Assumptions.assumeTrue(password != null, "Không biết mật khẩu thử của " + username);
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();

        jdbc.update("UPDATE users SET status = 'INACTIVE' WHERE id = ?", row.get("id"));
        try {
            MockHttpServletResponse right = login(mvc, username, password);
            assertThat(right.getStatus()).isEqualTo(401);
            assertThat(right.getContentAsString()).contains("bị khoá hoặc ngưng sử dụng");

            MockHttpServletResponse wrong = login(mvc, username, password + "-sai");
            assertThat(wrong.getStatus()).isEqualTo(401);
            assertThat(wrong.getContentAsString()).contains("Sai tên đăng nhập hoặc mật khẩu");
        } finally {
            jdbc.update("UPDATE users SET status = ? WHERE id = ?", row.get("status"), row.get("id"));
        }
    }

    private MockHttpServletResponse login(MockMvc mvc, String username, String password) throws Exception {
        MockHttpServletResponse response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", username, "password", password)))).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }
}
