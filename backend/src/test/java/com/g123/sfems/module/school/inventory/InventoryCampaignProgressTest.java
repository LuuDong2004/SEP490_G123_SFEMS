package com.g123.sfems.module.school.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
import java.time.LocalDate;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * KK-T17 — tiến độ đợt kiểm kê chỉ đếm trường đang hoạt động (cùng số với bảng điều khiển Sở); trường đã ngưng chỉ còn
 * trong bảng khi nó có biên bản của đợt.
 */
@SpringBootTest
@Transactional
class InventoryCampaignProgressTest {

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
    void progressLeavesOutInactiveSchools() throws Exception {
        Long so = jdbc.queryForList("SELECT id FROM departments_of_education WHERE type = 'SO' ORDER BY id LIMIT 1", Long.class)
                .stream().findFirst().orElse(null);
        Assumptions.assumeTrue(so != null, "Không có Sở trong CSDL thử");
        Long stopped = jdbc.queryForObject("SELECT id FROM schools WHERE status = 'ACTIVE' ORDER BY id LIMIT 1", Long.class);
        jdbc.update("UPDATE schools SET status = 'INACTIVE' WHERE id = ?", stopped);
        LocalDate today = LocalDate.now();
        Long campaign = jdbc.queryForObject("""
                INSERT INTO inventory_campaigns (managing_body_id, title, cutoff_date, deadline, status, created_at)
                VALUES (?, 'Đợt thử tiến độ', ?, ?, 'APPROVED', now()) RETURNING id""", Long.class, so, today, today.plusDays(30));
        int active = jdbc.queryForObject("SELECT COUNT(*) FROM schools WHERE status = 'ACTIVE'", Integer.class);

        String leader = TestAccounts.soLeader(jdbc);
        User user = users.findByUsernameOrEmail(leader).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + leader);
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        MockHttpServletResponse response = mvc.perform(get("/api/so/inventory_campaigns/" + campaign + "/progress")
                .header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now()))).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");

        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.get("total").asInt()).isEqualTo(active);
        assertThat(body.get("schools").valueStream().map(r -> r.get("schoolId").asLong())).doesNotContain(stopped);
    }
}
