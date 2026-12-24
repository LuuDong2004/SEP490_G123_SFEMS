package com.g123.sfems.module.school.procurement;

import static org.assertj.core.api.Assertions.assertThat;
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
 * Quản trị viên không lập, trình, duyệt được kế hoạch mua sắm. Kiểm cả hai lớp chặn: cổng {@code /api/admin} không cho
 * ghi dữ liệu nghiệp vụ, và {@code @PreAuthorize} của controller vì vai trò quản trị không có quyền.
 */
@SpringBootTest(properties = "app.portal.admin-mfa-required=false")
class ProcurementPlanAdminForbiddenTest {

    static final String FORBIDDEN = "Bạn không có quyền thực hiện thao tác này";
    static final String PLAN_BODY = """
            {"title":"Kế hoạch mua sắm thiết bị năm 2027","budgetYear":2027,"managingBody":{"id":1}}""";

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
    long plan;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        User user = users.findByUsernameOrEmail("admin").orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản admin");
        admin = jwt.issueAccessToken(user, Instant.now());
        Long any = jdbc.queryForObject("SELECT min(id) FROM procurement_plans", Long.class);
        plan = any == null ? 1L : any;
    }

    @Test
    @DisplayName("createPlan UTCID12 - A: quản trị viên lập kế hoạch cho Sở GD&ĐT TP.HCM → 403")
    void createPlanUtcid12() throws Exception {
        long before = count();
        assertForbidden(post("/api/admin/procurement_plans"), PLAN_BODY);
        assertForbidden(post("/api/procurement_plans"), PLAN_BODY);
        assertThat(count()).as("không kế hoạch nào được lập").isEqualTo(before);
        assertThat(adminHas("procurement_plans:write")).isFalse();
    }

    @Test
    @DisplayName("approvePlan UTCID10 - A: quản trị viên duyệt kế hoạch → 403")
    void approvePlanUtcid10() throws Exception {
        String note = "{\"note\":\"Đồng ý mua sắm\"}";
        assertForbidden(post("/api/admin/procurement_plans/" + plan + "/approve"), note);
        assertForbidden(post("/api/procurement_plans/" + plan + "/approve"), note);
        assertThat(adminHas("procurement_plans:approve")).isFalse();
    }

    private void assertForbidden(MockHttpServletRequestBuilder request, String body) throws Exception {
        MockHttpServletResponse res = call(request.contentType(MediaType.APPLICATION_JSON).content(body));
        String text = res.getContentAsString(StandardCharsets.UTF_8);
        assertThat(res.getStatus()).as(text).isEqualTo(403);
        assertThat(text).contains(FORBIDDEN);
    }

    private long count() {
        Long n = jdbc.queryForObject("SELECT count(*) FROM procurement_plans", Long.class);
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
