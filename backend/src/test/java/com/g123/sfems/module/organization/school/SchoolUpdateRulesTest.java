package com.g123.sfems.module.organization.school;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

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

/**
 * Sửa trường không gỡ được cấp học, không xoá trống được mã hai ký tự (TC-X01) — cùng luật với lúc tạo: cấp học quyết định
 * khối lớp, chuẩn CSVC; mã hai ký tự là phần trường trong mã thiết bị.
 */
@SpringBootTest
@Transactional
class SchoolUpdateRulesTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void educationLevelCannotBeCleared() throws Exception {
        long school = TestAccounts.school(jdbc);
        MockHttpServletResponse refused = send(school, "{\"educationLevel\": {\"id\": null}}");
        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(jdbc.queryForObject("SELECT education_level_id IS NOT NULL FROM schools WHERE id = ?", Boolean.class, school))
                .isTrue();
    }

    @Test
    void shortCodeCannotBeBlank() throws Exception {
        long school = TestAccounts.school(jdbc);
        MockHttpServletResponse refused = send(school, "{\"shortCode\": \"\"}");
        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(jdbc.queryForObject("SELECT short_code FROM schools WHERE id = ?", String.class, school)).isNotBlank();
    }

    private MockHttpServletResponse send(long school, String body) throws Exception {
        String specialist = TestAccounts.soSpecialist(jdbc);
        User user = users.findByUsernameOrEmail(specialist).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + specialist);
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        MockHttpServletResponse response = mvc.perform(patch("/api/so/schools/" + school).contentType(MediaType.APPLICATION_JSON)
                .content(body).header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now())))
                .andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }
}
