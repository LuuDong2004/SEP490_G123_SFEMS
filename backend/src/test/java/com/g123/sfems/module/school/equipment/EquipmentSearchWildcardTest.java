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

/** Gõ "%" hay "_" vào ô tìm là tìm đúng ký tự đó, không thành ký tự đại diện trả cả danh sách (PQ-20). */
@SpringBootTest
@Transactional
class EquipmentSearchWildcardTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void percentAndUnderscoreAreLiteral() throws Exception {
        long school = TestAccounts.school(jdbc);
        Long item = jdbc.queryForList("SELECT id FROM equipment WHERE school_id = ? AND status <> 'LOST' ORDER BY id LIMIT 1",
                Long.class, school).stream().findFirst().orElse(null);
        Assumptions.assumeTrue(item != null, "Trường thử chưa có thiết bị");
        jdbc.update("UPDATE equipment SET name = 'KT dung dịch 50%_thử' WHERE id = ?", item);
        String staff = TestAccounts.schoolStaff(jdbc);
        User user = users.findByUsernameOrEmail(staff).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + staff);
        String token = "Bearer " + jwt.issueAccessToken(user, Instant.now());
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();

        for (String path : new String[] {"/api/school/equipment", "/api/equipment_items"}) {
            for (String q : new String[] {"%", "_", "50%_"}) {
                MockHttpServletResponse found = mvc.perform(get(path).param("q", q).param("_start", "0").param("_end", "5")
                        .header("Authorization", token)).andReturn().getResponse();
                assertThat(found.getStatus()).as(path + " " + found.getContentAsString()).isEqualTo(200);
                // Đúng số hồ sơ có CHỮ đó (dữ liệu thật có "36%"), không phải cả trường.
                long literal = jdbc.queryForObject("SELECT count(*) FROM equipment WHERE school_id = ? AND strpos(name, ?) > 0",
                        Long.class, school, q);
                assertThat(Long.parseLong(found.getHeader("X-Total-Count"))).as(path + " q=" + q)
                        .isBetween(1L, literal);
            }
        }
    }
}
