package com.g123.sfems.module.security.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.auth.service.AuthorityCache;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.module.security.user.service.UserService;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Trường ngưng hoạt động (TC-T03): tài khoản của trường còn đăng nhập, còn xem được, nhưng không lập phiếu, không sửa dữ
 * liệu nữa — quyền ghi / xoá / duyệt bị bỏ khi nạp quyền.
 */
@SpringBootTest
@Transactional
class InactiveSchoolReadOnlyTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    UserService userService;

    @Autowired
    AuthorityCache cache;

    @Autowired
    JdbcTemplate jdbc;

    User user;

    @AfterEach
    void forget() {
        if (user != null) {
            cache.evict(user.getId());
        }
    }

    @Test
    void accountOfInactiveSchoolKeepsOnlyReadPermissions() throws Exception {
        long school = TestAccounts.school(jdbc);
        String staff = TestAccounts.schoolStaff(jdbc);
        user = users.findByUsernameOrEmail(staff).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + staff);
        assertThat(userService.authorityFacts(user.getId()).orElseThrow().permissionCodes())
                .as("trước khi ngưng: có quyền lập phiếu").contains("equipment_intakes:write");

        jdbc.update("UPDATE schools SET status = 'INACTIVE' WHERE id = ?", school);
        cache.evict(user.getId());

        assertThat(userService.authorityFacts(user.getId()).orElseThrow().permissionCodes())
                .isNotEmpty()
                .allMatch(code -> code.endsWith(":read") || code.endsWith(":export"));
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        assertThat(status(mvc, post("/api/school/equipment_intakes").contentType(MediaType.APPLICATION_JSON).content("{}")))
                .isEqualTo(403);
        assertThat(status(mvc, get("/api/school/equipment_intakes"))).isEqualTo(200);
    }

    private int status(MockMvc mvc, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now())))
                .andReturn().getResponse().getStatus();
    }
}
