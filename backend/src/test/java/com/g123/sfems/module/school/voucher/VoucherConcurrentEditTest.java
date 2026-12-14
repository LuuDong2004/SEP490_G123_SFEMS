package com.g123.sfems.module.school.voucher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/**
 * Hai người cùng mở một phiếu nháp: người lưu sau mà còn cầm bản cũ thì bị báo xung đột (409), không ghi đè im lặng
 * thay đổi của người trước (BL-11).
 */
@SpringBootTest
@Transactional
class VoucherConcurrentEditTest {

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

    @Autowired
    ObjectMapper json;

    MockMvc mvc;
    String token;

    @Test
    void staleSaveIsRefused() throws Exception {
        long school = TestAccounts.school(jdbc);
        String staff = TestAccounts.schoolStaff(jdbc);
        User user = users.findByUsernameOrEmail(staff).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + staff);
        token = "Bearer " + jwt.issueAccessToken(user, Instant.now());
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        long id = jdbc.queryForObject("""
                INSERT INTO purchase_proposals (school_id, proposal_date, budget_year, status, reason, created_at, updated_at,
                                                created_by_id)
                VALUES (?, CURRENT_DATE, EXTRACT(YEAR FROM CURRENT_DATE)::int + 1, 'DRAFT', 'KT-BL11 lý do ban đầu', now(), '2026-01-01T00:00:00Z', ?)
                RETURNING id""", Long.class, school, user.getId());
        String url = "/api/school/purchase_proposals/" + id;

        String opened = updatedAt(call(get(url)));
        MockHttpServletResponse first = call(save(url, opened, "KT-BL11 người thứ nhất sửa lý do"));
        assertThat(first.getStatus()).as(first.getContentAsString()).isEqualTo(200);
        String saved = updatedAt(first);
        assertThat(saved).isNotEqualTo(opened);

        MockHttpServletResponse stale = call(save(url, opened, "KT-BL11 người thứ hai sửa lý do (bản cũ)"));
        assertThat(stale.getStatus()).as(stale.getContentAsString()).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT reason FROM purchase_proposals WHERE id = ?", String.class, id))
                .isEqualTo("KT-BL11 người thứ nhất sửa lý do");

        // Tải lại bản mới rồi lưu thì được.
        MockHttpServletResponse fresh = call(save(url, saved, "KT-BL11 người thứ hai sửa sau khi tải lại"));
        assertThat(fresh.getStatus()).as(fresh.getContentAsString()).isEqualTo(200);
    }

    private MockHttpServletRequestBuilder save(String url, String seen, String reason) {
        return patch(url).contentType(MediaType.APPLICATION_JSON).header("If-Match", "\"" + seen + "\"")
                .content("{\"reason\": \"" + reason + "\"}");
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse response = mvc.perform(request.header("Authorization", token)).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        // Mỗi lời gọi là một yêu cầu riêng: ghi xuống CSDL và bỏ bản trong bộ nhớ, như hai phiên thật.
        em.flush();
        em.clear();
        return response;
    }

    private String updatedAt(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray()).get("updatedAt").asString();
    }
}
