package com.g123.sfems.module.security.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.support.FakeRedis;
import com.g123.sfems.support.TempAccount;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Đổi mật khẩu thì kết thúc mọi phiên khác, phiên đang đổi dùng tiếp bằng cặp token mới. Chạy với sổ phiên trên Redis
 * giả cho giống máy chủ thật.
 */
// Pool nhỏ và đóng context sau lớp để không giữ thêm kết nối CSDL suốt lượt test.
@DirtiesContext
@SpringBootTest(properties = "DB_POOL_SIZE=4")
@Import(ChangePasswordSessionTest.SharedRedis.class)
class ChangePasswordSessionTest {

    static final String NEW_PASSWORD = "Doi#MatKhau7q";

    @TestConfiguration
    static class SharedRedis {
        @Bean
        StringRedisTemplate fakeRedis() {
            return new FakeRedis().template();
        }
    }

    @Autowired
    WebApplicationContext context;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder encoder;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    MockMvc mvc;
    TempAccount account;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        account = TempAccount.create(users, encoder, jdbc);
    }

    @AfterEach
    void tearDown() {
        account.drop();
    }

    @Test
    void changingPasswordKeepsThisSessionAndEndsTheOthers() throws Exception {
        JsonNode a = read(login(TempAccount.PASSWORD));
        JsonNode b = read(login(TempAccount.PASSWORD));

        MockHttpServletResponse changed = mvc.perform(withIp(post("/api/auth/change-password"))
                .header("Authorization", "Bearer " + a.path("accessToken").asString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("currentPassword", TempAccount.PASSWORD,
                        "newPassword", NEW_PASSWORD)))).andReturn().getResponse();
        assertThat(changed.getStatus()).isEqualTo(200);
        JsonNode renewed = read(changed);

        // Phiên A dùng tiếp và làm mới được bằng cặp token mới.
        assertThat(me(renewed.path("accessToken").asString())).isEqualTo(200);
        MockHttpServletResponse refreshed = refresh(renewed.path("refreshToken").asString());
        assertThat(refreshed.getStatus()).isEqualTo(200);
        assertThat(me(read(refreshed).path("accessToken").asString())).isEqualTo(200);
        // Token phiên A cấp trước khi đổi thì hết dùng.
        assertThat(me(a.path("accessToken").asString())).isEqualTo(401);

        // Phiên B kết thúc ngay.
        assertThat(me(b.path("accessToken").asString())).isEqualTo(401);
        assertThat(refresh(b.path("refreshToken").asString()).getStatus()).isEqualTo(401);

        assertThat(login(TempAccount.PASSWORD).getStatus()).isEqualTo(401);
        assertThat(login(NEW_PASSWORD).getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse login(String password) throws Exception {
        return mvc.perform(withIp(post("/api/auth/login")).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", account.username, "password", password))))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse refresh(String refreshToken) throws Exception {
        return mvc.perform(withIp(post("/api/auth/refresh")).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("refreshToken", refreshToken)))).andReturn().getResponse();
    }

    private int me(String accessToken) throws Exception {
        return mvc.perform(withIp(get("/api/auth/me")).header("Authorization", "Bearer " + accessToken))
                .andReturn().getResponse().getStatus();
    }

    private static MockHttpServletRequestBuilder withIp(MockHttpServletRequestBuilder request) {
        return request.with(r -> {
            r.setRemoteAddr("198.18.200.1");
            return r;
        });
    }

    private JsonNode read(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    }
}
