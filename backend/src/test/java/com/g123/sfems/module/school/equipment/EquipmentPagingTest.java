package com.g123.sfems.module.school.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Gộp các trang của danh sách thiết bị sắp theo cột có giá trị trùng, mỗi hồ sơ chỉ hiện một lần. */
@SpringBootTest
@Transactional
class EquipmentPagingTest {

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

    @ParameterizedTest
    @ValueSource(strings = {"status", "condition", "name"})
    void pagesCoverEveryRowOnce(String column) throws Exception {
        String staff = TestAccounts.schoolStaff(jdbc);
        User user = users.findByUsernameOrEmail(staff).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + staff);
        String token = "Bearer " + jwt.issueAccessToken(user, Instant.now());
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();

        // Tối đa 6 trang mỗi lượt để không chạm giới hạn tần suất gọi API.
        List<Long> seen = new ArrayList<>();
        int total = Integer.MAX_VALUE;
        for (int start = 0; start < total && start < 6 * 20; start += 20) {
            MockHttpServletResponse page = mvc.perform(get("/api/school/equipment").header("Authorization", token)
                    .param("_sort", column).param("_order", "asc")
                    .param("_start", String.valueOf(start)).param("_end", String.valueOf(start + 20)))
                    .andReturn().getResponse();
            assertThat(page.getStatus()).as(page.getContentAsString()).isEqualTo(200);
            total = Integer.parseInt(page.getHeader("X-Total-Count"));
            for (JsonNode row : json.readTree(page.getContentAsByteArray())) {
                seen.add(row.get("id").asLong());
            }
        }
        Assumptions.assumeTrue(total > 40, "Trường thử quá ít thiết bị");
        Set<Long> distinct = new HashSet<>(seen);
        assertThat(seen).hasSize(Math.min(total, 6 * 20));
        assertThat(distinct).as("sắp theo " + column).hasSize(seen.size());
    }
}
