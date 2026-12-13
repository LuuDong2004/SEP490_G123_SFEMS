package com.g123.sfems.module.security.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.support.TempAccount;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
 * Không dò được tên đăng nhập qua câu báo khoá (Báo cáo 3 HT-01 3b, 3c, GBR-01): sai 5 lần với tên KHÔNG tồn tại phải
 * nhận đúng chuỗi phản hồi như tài khoản thật — cùng mã HTTP, cùng câu, MSG47 ở lần thứ 5, MSG80 khi đang "khoá".
 */
@SpringBootTest
class LoginEnumerationTest {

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
    void unknownUsernameGetsTheSameAnswersAsARealAccount() throws Exception {
        List<String> real = attempts(account.username, 7);
        List<String> unknown = attempts("khong.ton.tai." + UUID.randomUUID().toString().substring(0, 8), 7);

        assertThat(unknown).containsExactlyElementsOf(real);
        // Chuỗi đúng đặc tả: 4 lần MSG02, lần 5 MSG47, sau đó MSG80.
        assertThat(real.get(0)).isEqualTo("401 Sai tên đăng nhập hoặc mật khẩu");
        assertThat(real.get(3)).isEqualTo("401 Sai tên đăng nhập hoặc mật khẩu");
        assertThat(real.get(4)).isEqualTo("401 Sai mật khẩu 5 lần liên tiếp — tài khoản tạm khoá 15 phút");
        assertThat(real.get(5)).isEqualTo("401 Tài khoản tạm khoá do sai mật khẩu nhiều lần — thử lại sau 15 phút");
    }

    @Test
    void lockedUnknownUsernameRejectsEvenItsLookalikeCasing() throws Exception {
        String name = "khong.co." + UUID.randomUUID().toString().substring(0, 8);
        attempts(name, 5);
        // Tên tài khoản không phân biệt hoa thường khi đăng nhập, bộ đếm cũng vậy.
        assertThat(attempts(name.toUpperCase(), 1).get(0)).startsWith("401 Tài khoản tạm khoá");
    }

    /** {@code n} lần đăng nhập sai liên tiếp, mỗi lần "mã HTTP + câu báo". Mỗi tên một IP để giới hạn theo máy không xen vào. */
    private List<String> attempts(String username, int n) throws Exception {
        String ip = "198.18." + ThreadLocalRandom.current().nextInt(256) + "." + ThreadLocalRandom.current().nextInt(256);
        List<String> answers = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            MockHttpServletResponse response = mvc.perform(post("/api/auth/login").with(r -> {
                r.setRemoteAddr(ip);
                return r;
            }).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                    Map.of("username", username, "password", "Sai#MatKhau" + i)))).andReturn().getResponse();
            String message = json.readTree(response.getContentAsString(StandardCharsets.UTF_8)).path("message")
                    .asString();
            answers.add(response.getStatus() + " " + message);
        }
        return answers;
    }
}
