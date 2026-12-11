package com.g123.sfems.module.system.dataimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Mã cũ trong tệp nhập dữ liệu ban đầu là mã CŨ của thiết bị (legacy_code), không phải mã hiện hành: dòng số lượng lớn
 * hơn 1 ra nhiều hồ sơ, mỗi hồ sơ một mã chuẩn hệ thống cấp (TS-T18); nhập lại cùng tệp thì dòng đó nhận là đã có, không
 * tạo lại, không chặn cả lô (TS-T20).
 */
@SpringBootTest
@Transactional
class ImportLegacyCodeTest {

    private static final String API = "/api/school/data_imports/";

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager em;

    MockMvc mvc;
    long school;
    String staff;
    String catalog;
    String legacy;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        school = TestAccounts.school(jdbc);
        staff = TestAccounts.schoolStaff(jdbc);
        jdbc.update("DELETE FROM school_opening_balances WHERE school_id = ?", school);
        List<String> found = jdbc.queryForList("""
                SELECT c.code FROM equipment e JOIN equipment_catalogs c ON c.id = e.catalog_id
                WHERE e.school_id = ? AND c.tracking_type = 'SERIAL' AND c.active AND c.owner_school_id IS NULL AND c.physical_or_digital = 'PHYSICAL'
                ORDER BY e.id LIMIT 1""", String.class, school);
        Assumptions.assumeTrue(!found.isEmpty(), "Trường thử chưa có thiết bị từng cái thuộc danh mục chung");
        catalog = found.get(0);
        legacy = "KT-TS-" + (System.nanoTime() % 1_000_000);
    }

    @Test
    void legacyCodeOfManyCopiesBecomesTheOldCodeOfEachRecord() throws Exception {
        MockHttpServletResponse committed = call(post(API + batch() + "/commit"));

        assertThat(committed.getStatus()).as(committed.getContentAsString()).isEqualTo(200);
        em.flush();
        List<String> codes = jdbc.queryForList("SELECT code FROM equipment WHERE school_id = ? AND legacy_code = ?",
                String.class, school, legacy);
        assertThat(codes).hasSize(3).doesNotHaveDuplicates().doesNotContain(legacy);
    }

    @Test
    void importingTheSameFileAgainDoesNotDuplicate() throws Exception {
        assertThat(call(post(API + batch() + "/commit")).getStatus()).isEqualTo(200);
        em.flush();
        int before = jdbc.queryForObject("SELECT count(*)::int FROM equipment WHERE school_id = ?", Integer.class, school);

        MockHttpServletResponse again = call(post(API + batch() + "/commit"));

        assertThat(again.getStatus()).as(again.getContentAsString()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT count(*)::int FROM equipment WHERE school_id = ?", Integer.class, school))
                .isEqualTo(before);
    }

    private long batch() {
        long id = jdbc.queryForObject("""
                INSERT INTO data_import_batches (school_id, file_name, status, created_at)
                VALUES (?, ?, 'DRAFT', now()) RETURNING id""", Long.class, school, "ts-thu-" + System.nanoTime() + ".xlsx");
        jdbc.update("""
                INSERT INTO data_import_rows (batch_id, sheet, row_no, data) VALUES
                    (?, 'EQUIPMENT', 8, jsonb_build_object('catalog', ?::text, 'name', 'Máy thử nhập lại',
                        'legacy', ?::text, 'quantity', '3'))""", id, catalog, legacy);
        return id;
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder request) throws Exception {
        User user = users.findByUsernameOrEmail(staff).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + staff);
        MockHttpServletResponse response = mvc.perform(
                request.header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now()))).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }
}
