package com.g123.sfems.module.school.equipment;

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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Danh sách thiết bị trả ảnh đại diện của từng dòng để màn danh sách vẽ ảnh nhỏ (TS-T15). */
@SpringBootTest
@Transactional
class EquipmentListCoverTest {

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
    void listRowCarriesTheCoverPhoto() throws Exception {
        long school = TestAccounts.school(jdbc);
        Long item = jdbc.queryForList("SELECT id FROM equipment WHERE school_id = ? ORDER BY id LIMIT 1", Long.class, school)
                .stream().findFirst().orElse(null);
        Assumptions.assumeTrue(item != null, "Trường thử chưa có thiết bị");
        jdbc.update("UPDATE attachments SET is_cover = FALSE WHERE resource = 'equipment' AND record_id = ?", item);
        Long cover = jdbc.queryForObject("""
                INSERT INTO attachments (resource, record_id, file_name, content_type, size_bytes, data, created_at, is_cover,
                                         cover_crop)
                VALUES ('equipment', ?, 'anh.png', 'image/png', 1, '\\x00', now(), TRUE, '50,50,1') RETURNING id""",
                Long.class, item);
        String code = jdbc.queryForObject("SELECT code FROM equipment WHERE id = ?", String.class, item);

        String staff = TestAccounts.schoolStaff(jdbc);
        User user = users.findByUsernameOrEmail(staff).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + staff);
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        MockHttpServletResponse response = mvc.perform(get("/api/school/equipment_items").param("q", code)
                .header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now()))).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");

        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        JsonNode rows = json.readTree(response.getContentAsString());
        JsonNode row = rows.valueStream().filter(r -> r.get("id").asLong() == item).findFirst().orElseThrow();
        assertThat(row.get("cover").get("id").asLong()).isEqualTo(cover);
        assertThat(row.get("cover").get("crop").asString()).isEqualTo("50,50,1");
    }
}
