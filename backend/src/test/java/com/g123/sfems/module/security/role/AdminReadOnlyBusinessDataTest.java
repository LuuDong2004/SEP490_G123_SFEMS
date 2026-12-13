package com.g123.sfems.module.security.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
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
 * Quản trị viên với dữ liệu nghiệp vụ (Báo cáo 3 mục 4.4, D-003): xem, tra cứu, xem lịch sử thiết bị và phiếu ghi tăng
 * của mọi trường; không lập, sửa, trình, duyệt (403 "Bạn không có quyền thực hiện thao tác này", không phải 404 / 405).
 * Đợt và biên bản kiểm kê ở {@code InventoryAdminForbiddenTest}. Cùng thuộc tính với {@code PortalGateTest} để dùng chung
 * một context.
 */
@SpringBootTest(properties = "app.portal.admin-mfa-required=false")
class AdminReadOnlyBusinessDataTest {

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

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        User user = users.findByUsernameOrEmail("admin").orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản admin");
        admin = jwt.issueAccessToken(user, Instant.now());
    }

    // ------------------------------------------------------------------ xem (TS-01, TS-02, TS-04, PN-03)

    @Test
    @DisplayName("TS01-09: quản trị viên xem danh sách thiết bị của mọi trường")
    void adminListsEquipmentOfAllSchools() throws Exception {
        long total = count("SELECT count(*) FROM equipment");
        Assumptions.assumeTrue(total > 0, "CSDL chưa có thiết bị");
        MockHttpServletResponse res = call(get("/api/admin/equipment").param("_start", "0").param("_end", "5"));
        assertThat(res.getStatus()).isEqualTo(200);
        assertThat(Long.parseLong(res.getHeader("X-Total-Count"))).isEqualTo(total);
    }

    @Test
    @DisplayName("TS02-07 / TS04-04: quản trị viên tra đúng mã thiết bị, mở hồ sơ và lịch sử")
    void adminLooksUpEquipmentByCodeAndOpensHistory() throws Exception {
        List<java.util.Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, code FROM equipment WHERE code IS NOT NULL ORDER BY id LIMIT 1");
        Assumptions.assumeTrue(!rows.isEmpty(), "CSDL chưa có thiết bị có mã");
        long id = ((Number) rows.get(0).get("id")).longValue();
        String code = (String) rows.get(0).get("code");

        MockHttpServletResponse found = call(get("/api/admin/equipment").param("q", code)
                .param("_start", "0").param("_end", "5"));
        assertThat(found.getStatus()).isEqualTo(200);
        assertThat(body(found)).contains(code);

        assertThat(call(get("/api/admin/equipment/" + id)).getStatus()).isEqualTo(200);
        assertThat(call(get("/api/admin/equipment/" + id + "/history")).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("PN-TC32: quản trị viên xem danh sách và chi tiết phiếu ghi tăng của mọi trường")
    void adminReadsIntakes() throws Exception {
        long total = count("SELECT count(*) FROM equipment_intakes");
        Assumptions.assumeTrue(total > 0, "CSDL chưa có phiếu ghi tăng");
        MockHttpServletResponse list = call(get("/api/admin/equipment_intakes").param("_start", "0").param("_end", "5"));
        assertThat(list.getStatus()).isEqualTo(200);
        assertThat(Long.parseLong(list.getHeader("X-Total-Count"))).isEqualTo(total);

        long id = count("SELECT min(id) FROM equipment_intakes");
        assertThat(call(get("/api/admin/equipment_intakes/" + id)).getStatus()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ không lập, sửa, trình, duyệt

    @Test
    @DisplayName("Quản trị viên không lập, sửa, trình, duyệt thiết bị và phiếu ghi tăng — 403")
    void adminCannotWriteEquipmentOrIntakes() throws Exception {
        long equipment = count("SELECT coalesce(min(id), 0) FROM equipment");
        long intake = count("SELECT coalesce(min(id), 0) FROM equipment_intakes");
        assertThat(call(json(post("/api/admin/equipment_intakes"))).getStatus()).isEqualTo(403);
        assertThat(call(json(patch("/api/admin/equipment_intakes/" + intake))).getStatus()).isEqualTo(403);
        assertThat(call(json(post("/api/admin/equipment_intakes/" + intake + "/submit"))).getStatus()).isEqualTo(403);
        assertThat(call(json(post("/api/admin/equipment_intakes/" + intake + "/approve"))).getStatus()).isEqualTo(403);
        assertThat(call(json(patch("/api/admin/equipment/" + equipment))).getStatus()).isEqualTo(403);
        MockHttpServletResponse denied = call(json(post("/api/admin/equipment_intakes/" + intake + "/approve")));
        assertThat(body(denied)).contains("Bạn không có quyền thực hiện thao tác này");
        // Sai cổng vẫn 403 như trước (5.4 SEC-04): quản trị viên xem qua cổng Admin, không qua cổng trường / Sở.
        assertThat(call(get("/api/school/equipment")).getStatus()).isEqualTo(403);
        assertThat(call(get("/api/so/equipment_intakes")).getStatus()).isEqualTo(403);
    }

    // ------------------------------------------------------------------ helpers

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request) {
        return request.contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + admin)).andReturn().getResponse();
    }

    private static String body(MockHttpServletResponse res) throws Exception {
        return res.getContentAsString(StandardCharsets.UTF_8);
    }
}
