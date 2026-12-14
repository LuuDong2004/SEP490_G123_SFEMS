package com.g123.sfems.module.catalog.equipmentcatalog;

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
 * Sở sửa danh mục chung: đã có thiết bị thuộc mục thì không đổi cách quản lý từng cái / theo lô (DM-T09) — cùng luật
 * với thiết bị ngoài danh mục của trường.
 */
@SpringBootTest
@Transactional
class CatalogTrackingLockTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void trackingTypeOfCatalogInUseCannotChange() throws Exception {
        Long catalog = jdbc.queryForList("""
                SELECT c.id FROM equipment_catalogs c
                WHERE c.owner_school_id IS NULL AND c.tracking_type = 'BULK'
                  AND EXISTS (SELECT 1 FROM equipment e WHERE e.catalog_id = c.id)
                ORDER BY c.id LIMIT 1""", Long.class).stream().findFirst().orElse(null);
        Assumptions.assumeTrue(catalog != null, "Không có mục theo lô đã có thiết bị");
        String specialist = TestAccounts.soSpecialist(jdbc);
        User user = users.findByUsernameOrEmail(specialist).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + specialist);
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();

        MockHttpServletResponse refused = mvc.perform(patch("/api/so/equipment_catalogs/" + catalog)
                .contentType(MediaType.APPLICATION_JSON).content("{\"trackingType\": \"SERIAL\"}")
                .header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now()))).andReturn().getResponse();
        refused.setCharacterEncoding("UTF-8");

        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("không đổi được cách quản lý");
        assertThat(jdbc.queryForObject("SELECT tracking_type FROM equipment_catalogs WHERE id = ?", String.class, catalog))
                .isEqualTo("BULK");
    }
}
