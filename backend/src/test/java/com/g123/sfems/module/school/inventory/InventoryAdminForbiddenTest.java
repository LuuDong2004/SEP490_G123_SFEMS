package com.g123.sfems.module.school.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import org.springframework.web.context.WebApplicationContext;

/**
 * Ca "quản trị viên" của sheet createCampaign UTCID12, submitCampaign UTCID09, approveCampaign UTCID09: ma trận Báo cáo 3
 * mục 4.4 cho quản trị viên xem đợt kiểm kê nhưng không lập, trình, duyệt. Kiểm hai lớp chặn:
 * <ul>
 *   <li>đường giao diện gọi ({@code /api/admin/...}): cổng Admin không ghi dữ liệu nghiệp vụ → 403;</li>
 *   <li>đường tới thẳng controller ({@code /api/...}, khoá API): {@code @PreAuthorize} — vai ADMIN không có
 *   {@code inventory_campaigns:write|approve} (284, khoá bằng trigger 289) → 403.</li>
 * </ul>
 * Cùng thuộc tính với {@code PortalGateTest} để dùng chung một context.
 */
@SpringBootTest(properties = "app.portal.admin-mfa-required=false")
class InventoryAdminForbiddenTest {

    static final String FORBIDDEN = "Bạn không có quyền thực hiện thao tác này";
    static final String CAMPAIGN_BODY = """
            {"title":"Kiểm kê toàn địa bàn năm học 2026-2027","documentNo":"4125/SGDĐT-KHTC",
             "cutoffDate":"2026-11-26","deadline":"2026-12-31","managingBody":{"id":1}}""";

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    MockMvc mvc;
    String admin;
    long campaign;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        User user = users.findByUsernameOrEmail("admin").orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản admin");
        admin = jwt.issueAccessToken(user, Instant.now());
        Long any = jdbc.queryForObject("SELECT min(id) FROM inventory_campaigns", Long.class);
        campaign = any == null ? 1L : any;
    }

    @Test
    @DisplayName("createCampaign UTCID12 - A: quản trị viên lập đợt (chọn Sở GD&ĐT TP.HCM) → 403")
    void createCampaignUtcid12() throws Exception {
        long before = count();
        assertForbidden(post("/api/admin/inventory_campaigns"), CAMPAIGN_BODY);
        assertForbidden(post("/api/inventory_campaigns"), CAMPAIGN_BODY);
        assertThat(count()).as("không đợt nào được lập").isEqualTo(before);
        assertThat(adminHas("inventory_campaigns:write")).isFalse();
    }

    @Test
    @DisplayName("submitCampaign UTCID09 - A: quản trị viên trình đợt → 403")
    void submitCampaignUtcid09() throws Exception {
        assertForbidden(post("/api/admin/inventory_campaigns/" + campaign + "/submit"), "{}");
        assertForbidden(post("/api/inventory_campaigns/" + campaign + "/submit"), "{}");
    }

    @Test
    @DisplayName("approveCampaign UTCID09 - A: quản trị viên duyệt đợt → 403")
    void approveCampaignUtcid09() throws Exception {
        String note = "{\"note\":\"Đồng ý phát động\"}";
        assertForbidden(post("/api/admin/inventory_campaigns/" + campaign + "/approve"), note);
        assertForbidden(post("/api/inventory_campaigns/" + campaign + "/approve"), note);
        assertForbidden(post("/api/admin/inventory_campaigns/" + campaign + "/return"), note);
        assertThat(adminHas("inventory_campaigns:approve")).isFalse();
    }

    @Test
    @DisplayName("Quản trị viên vẫn xem được đợt và tiến độ (ma trận: Xem, xem tiến độ — Có)")
    void adminStillReadsCampaigns() throws Exception {
        assertThat(call(get("/api/admin/inventory_campaigns")).getStatus()).isEqualTo(200);
        assertThat(call(get("/api/admin/inventory_sessions")).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("Quản trị viên duyệt / trả lại / từ chối biên bản kiểm kê → 403")
    void adminCannotDecideSessions() throws Exception {
        Long any = jdbc.queryForObject("SELECT min(id) FROM inventory_sessions", Long.class);
        long session = any == null ? 1L : any;
        for (String action : new String[] {"approve", "return", "reject"}) {
            assertForbidden(post("/api/admin/inventory_sessions/" + session + "/" + action), "{\"note\":\"Đồng ý\"}");
        }
        assertThat(adminHas("inventory_sessions:approve")).isFalse();
    }

    // ------------------------------------------------------------------ helpers

    private void assertForbidden(MockHttpServletRequestBuilder request, String body) throws Exception {
        MockHttpServletResponse res = call(request.contentType(MediaType.APPLICATION_JSON).content(body));
        String text = res.getContentAsString(StandardCharsets.UTF_8);
        assertThat(res.getStatus()).as(text).isEqualTo(403);
        assertThat(text).contains(FORBIDDEN);
    }

    private long count() {
        Long n = jdbc.queryForObject("SELECT count(*) FROM inventory_campaigns", Long.class);
        return n == null ? 0 : n;
    }

    private boolean adminHas(String code) {
        Integer n = jdbc.queryForObject("""
                SELECT count(*) FROM role_permissions rp JOIN roles r ON r.id = rp.role_id
                JOIN permissions p ON p.id = rp.permission_id WHERE r.code = 'ADMIN' AND p.code = ?""",
                Integer.class, code);
        return n != null && n > 0;
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + admin)).andReturn().getResponse();
    }
}
