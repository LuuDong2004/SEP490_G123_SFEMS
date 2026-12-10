package com.g123.sfems.shared.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/** Ô số vượt kiểu báo câu của ô số, không phải "chọn lại trong danh sách" của ô chọn (BL-04). */
@SpringBootTest
@Transactional
class UnreadableNumberMessageTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void overflowingNumberSaysNumber() throws Exception {
        MockHttpServletResponse overflow = postRoom("{\"name\": \"KT\", \"capacity\": 2147483648}");
        assertThat(overflow.getStatus()).isEqualTo(400);
        assertThat(overflow.getContentAsString()).contains("\"capacity\"").contains("Nhập số nguyên")
                .doesNotContain("chọn lại trong danh sách");

        MockHttpServletResponse huge = postRoom("{\"name\": \"KT\", \"capacity\": 1000000000000000000000000000000}");
        assertThat(huge.getStatus()).isEqualTo(400);
        assertThat(huge.getContentAsString()).contains("Nhập số nguyên");

        // Ô chọn vẫn giữ câu của ô chọn.
        MockHttpServletResponse choice = postRoom("{\"name\": \"KT\", \"usageStatus\": \"KHONG_CO\"}");
        assertThat(choice.getStatus()).isEqualTo(400);
        assertThat(choice.getContentAsString()).contains("\"usageStatus\"").contains("chọn lại trong danh sách");
    }

    private MockHttpServletResponse postRoom(String body) throws Exception {
        String staff = TestAccounts.schoolStaff(jdbc);
        User user = users.findByUsernameOrEmail(staff).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + staff);
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        MockHttpServletResponse response = mvc.perform(post("/api/school/rooms").contentType(MediaType.APPLICATION_JSON)
                .content(body).header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now())))
                .andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }
}
