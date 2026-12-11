package com.g123.sfems.module.school.equipment;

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

/** Đơn vị tính đã ngừng dùng không gắn được vào hồ sơ thiết bị qua API (DM-X01). */
@SpringBootTest
@Transactional
class EquipmentUnitActiveTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void discontinuedUnitIsRefused() throws Exception {
        long school = TestAccounts.school(jdbc);
        Long item = jdbc.queryForList("""
                SELECT id FROM equipment WHERE school_id = ? AND status IN ('IN_STOCK', 'IN_USE') AND unit_id IS NOT NULL
                ORDER BY id LIMIT 1""", Long.class, school).stream().findFirst().orElse(null);
        Assumptions.assumeTrue(item != null, "Trường thử chưa có thiết bị có đơn vị");
        Long unit = jdbc.queryForObject("""
                SELECT id FROM units WHERE id <> (SELECT unit_id FROM equipment WHERE id = ?) ORDER BY id LIMIT 1""",
                Long.class, item);
        jdbc.update("UPDATE units SET active = FALSE WHERE id = ?", unit);
        // Đơn vị chỉ bổ sung được khi hồ sơ còn trống — để trống rồi bổ sung bằng đơn vị đã ngừng.
        jdbc.update("UPDATE equipment SET unit_id = NULL WHERE id = ?", item);
        jdbc.update("UPDATE inventory_sessions SET status = 'CANCELLED' WHERE school_id = ? AND status IN ('DRAFT', 'PENDING')",
                school);

        String staff = TestAccounts.schoolStaff(jdbc);
        User user = users.findByUsernameOrEmail(staff).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + staff);
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        MockHttpServletResponse refused = mvc.perform(patch("/api/school/equipment/" + item)
                .contentType(MediaType.APPLICATION_JSON).content("{\"unit\": {\"id\": " + unit + "}}")
                .header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now()))).andReturn().getResponse();
        refused.setCharacterEncoding("UTF-8");

        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("đã ngừng dùng");
    }
}
