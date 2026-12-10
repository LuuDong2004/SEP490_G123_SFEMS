package com.g123.sfems.module.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
import org.junit.jupiter.api.Assumptions;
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

/** Báo cáo / tệp xuất hỏi trường NGOÀI phạm vi: 404, không trả bảng số 0 mang tên trường đó (PQ-15). */
@SpringBootTest
@Transactional
class ReportScopeTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void otherSchoolIsNotFound() throws Exception {
        long mine = TestAccounts.school(jdbc);
        Long other = jdbc.queryForList("SELECT id FROM schools WHERE id <> ? ORDER BY id LIMIT 1", Long.class, mine)
                .stream().findFirst().orElse(null);
        Assumptions.assumeTrue(other != null, "Cần ít nhất hai trường");
        String otherName = jdbc.queryForObject("SELECT name FROM schools WHERE id = ?", String.class, other);
        String leader = TestAccounts.schoolLeader(jdbc);
        User user = users.findByUsernameOrEmail(leader).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + leader);
        String token = "Bearer " + jwt.issueAccessToken(user, Instant.now());
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();

        for (String path : new String[] {"/api/school/reports/movements", "/api/school/reports/movements/export"}) {
            MockHttpServletResponse foreign = mvc.perform(get(path).param("schoolId", String.valueOf(other))
                    .header("Authorization", token)).andReturn().getResponse();
            foreign.setCharacterEncoding("UTF-8");
            assertThat(foreign.getStatus()).as(path).isEqualTo(404);
            assertThat(foreign.getContentAsString()).doesNotContain(otherName);

            MockHttpServletResponse own = mvc.perform(get(path).param("schoolId", String.valueOf(mine))
                    .header("Authorization", token)).andReturn().getResponse();
            assertThat(own.getStatus()).as(path + " " + own.getContentAsString()).isEqualTo(200);
        }
    }
}
