package com.g123.sfems.module.system.dataimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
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
 * Lô nhập dữ liệu ban đầu sau khi trường chốt số dư đầu kỳ: thiết bị đã vào sổ không ra khỏi sổ bằng hoàn tác lô
 * (KK-X01); lô tải trước lúc chốt còn dòng Thiết bị thì bấm Ghi phải báo rõ các dòng đó bị bỏ, không ghi im lặng
 * (KK-X02).
 */
@SpringBootTest
@Transactional
class OpeningBalanceLockedBatchTest {

    private static final String API = "/api/school/data_imports/";

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    MockMvc mvc;
    long school;
    String staff;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        school = TestAccounts.school(jdbc);
        staff = TestAccounts.schoolStaff(jdbc);
        jdbc.update("DELETE FROM school_opening_balances WHERE school_id = ?", school);
    }

    @Test
    void rollbackAfterClosingKeepsEquipmentOnTheBook() throws Exception {
        Long item = jdbc.queryForList("SELECT id FROM equipment WHERE school_id = ? AND status <> 'LOST' ORDER BY id LIMIT 1",
                Long.class, school).stream().findFirst().orElse(null);
        Assumptions.assumeTrue(item != null, "Trường thử chưa có thiết bị");
        Integer history = jdbc.queryForObject("SELECT count(*)::int FROM equipment_history WHERE equipment_id = ?",
                Integer.class, item);
        long batch = batch("COMMITTED", history);
        jdbc.update("INSERT INTO data_import_records (batch_id, resource, record_id) VALUES (?, 'equipment', ?)", batch, item);
        close();

        MockHttpServletResponse refused = call(post(API + batch + "/rollback"));

        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(409);
        assertThat(refused.getContentAsString()).contains("chốt số dư đầu kỳ").contains("kiểm kê");
        assertThat(jdbc.queryForObject("SELECT count(*)::int FROM equipment WHERE id = ?", Integer.class, item)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM data_import_batches WHERE id = ?", String.class, batch))
                .isEqualTo("COMMITTED");
    }

    @Test
    void commitAfterClosingSaysEquipmentRowsWereDropped() throws Exception {
        long batch = batch("DRAFT", null);
        jdbc.update("""
                INSERT INTO data_import_rows (batch_id, sheet, row_no, data) VALUES
                    (?, 'EQUIPMENT', 2, '{"name": "Bàn thí nghiệm thử", "quantity": "1"}'::jsonb)""", batch);
        int before = jdbc.queryForObject("SELECT count(*)::int FROM equipment WHERE school_id = ?", Integer.class, school);
        close();

        MockHttpServletResponse refused = call(post(API + batch + "/commit"));

        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("trang Thiết bị không còn nhận").contains("1 dòng");
        assertThat(jdbc.queryForObject("SELECT bool_and(skipped) FROM data_import_rows WHERE batch_id = ?", Boolean.class,
                batch)).as("dòng Thiết bị được đánh dấu bỏ qua, giữ lại sau lỗi").isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM data_import_batches WHERE id = ?", String.class, batch))
                .isEqualTo("DRAFT");
        assertThat(jdbc.queryForObject("SELECT count(*)::int FROM equipment WHERE school_id = ?", Integer.class, school))
                .isEqualTo(before);
    }

    private long batch(String status, Integer historyCount) {
        return jdbc.queryForObject("""
                INSERT INTO data_import_batches (school_id, file_name, status, committed_at, history_count, created_at)
                VALUES (?, ?, ?, CASE WHEN ? = 'COMMITTED' THEN now() END, ?, now()) RETURNING id""", Long.class, school,
                "kk-thu-" + System.nanoTime() + ".xlsx", status, status, historyCount);
    }

    private void close() {
        jdbc.update("INSERT INTO school_opening_balances (school_id, closed_at, equipment_count) VALUES (?, now(), 0)",
                school);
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
