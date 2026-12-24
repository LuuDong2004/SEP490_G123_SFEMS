package com.g123.sfems.module.catalog.norm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Nhập định mức từ tệp (DM-T14): số lượng âm và dòng trùng hệt (trong tệp, hoặc đã có trong bộ khi nhập lại cùng tệp) bị
 * báo đúng dòng, không dòng nào được ghi.
 */
@SpringBootTest
@Transactional
class NormImportRulesTest {

    private static final String HEADER = "STT,Môn học,Chủ đề,Tên thiết bị,Đơn vị,Số lượng,Ghi chú\n";

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    MockMvc mvc;
    long standard;
    String subject;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        standard = jdbc.queryForObject("""
                INSERT INTO equipment_standards (code, name, active, status, education_level_id, created_at)
                VALUES ('KT-STD-NHAP', 'Bộ thử nhập định mức', TRUE, 'DRAFT',
                        (SELECT education_level_id FROM equipment_standards WHERE code = 'STD-THPT'), now())
                RETURNING id""", Long.class);
        subject = jdbc.queryForObject("SELECT name FROM subjects WHERE name = 'Toán' LIMIT 1", String.class);
    }

    @Test
    void negativeQuantityIsReported() throws Exception {
        MockHttpServletResponse refused = upload(HEADER + "1," + subject + ",Hình học,KT-Âm thử,Cái,-2/lớp,\n");
        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("Dòng 2").contains("không được âm");
        assertThat(rows()).isZero();
    }

    @Test
    void duplicateRowsAreReported() throws Exception {
        String row = subject + ",Hình học,KT-Thước đo góc thử,Cái,01/lớp,\n";
        MockHttpServletResponse refused = upload(HEADER + "1," + row + "2," + row);
        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("Dòng 3").contains("trùng hệt dòng 2");
        assertThat(rows()).isZero();

        assertThat(upload(HEADER + "1," + row).getStatus()).isEqualTo(200);
        MockHttpServletResponse again = upload(HEADER + "1," + row);
        assertThat(again.getStatus()).as(again.getContentAsString()).isEqualTo(422);
        assertThat(again.getContentAsString()).contains("đã có trong bộ");
        assertThat(rows()).isEqualTo(1);
    }

    private int rows() {
        return jdbc.queryForObject("SELECT count(*)::int FROM equipment_norms WHERE standard_id = ?", Integer.class, standard);
    }

    private MockHttpServletResponse upload(String csv) throws Exception {
        String specialist = TestAccounts.soSpecialist(jdbc);
        User user = users.findByUsernameOrEmail(specialist).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + specialist);
        MockMultipartFile file = new MockMultipartFile("file", "dinh-muc.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = mvc.perform(multipart("/api/so/equipment_norms/import").file(file)
                .param("standardId", String.valueOf(standard))
                .header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now()))).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }
}
