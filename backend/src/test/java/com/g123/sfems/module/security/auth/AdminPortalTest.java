package com.g123.sfems.module.security.auth;

import com.g123.sfems.support.TempAccount;
import com.g123.sfems.support.TempPassword;
import com.g123.sfems.support.TestAccounts;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.AdminAccessDeniedException;
import com.g123.sfems.shared.security.AuthoritiesChanged;
import com.g123.sfems.shared.security.JwtService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Cổng Admin khi bật bắt buộc xác thực qua email và có danh sách IP được phép: 403 cho tài khoản quản trị chưa bật xác
 * thực, 403 cho IP ngoài danh sách, phiên quản trị ngắn hơn phiên thường.
 */
@SpringBootTest(properties = {
        "app.portal.admin-mfa-required=true",
        "app.portal.admin-allowed-ips=127.0.0.1, 10.1.0.0/16",
        "app.portal.admin-session-ttl=8h",
        "app.portal.admin-access-token-ttl=5m"})
class AdminPortalTest {

    static final String INVALID = "Sai tên đăng nhập hoặc mật khẩu";
    static final String ALLOWED_IP = "10.1.2.3";
    static final String BLOCKED_IP = "192.168.5.5";

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder encoder;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    ObjectMapper json;

    MockMvc mvc;
    String staff;
    // Quản trị tạm có mật khẩu biết trước để đăng nhập thật, không phụ thuộc mật khẩu của admin trong CSDL.
    TempAccount tmpAdmin;
    TempPassword staffPassword;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        staff = TestAccounts.schoolStaff(jdbc);
        tmpAdmin = TempAccount.create(users, encoder, jdbc);
        staffPassword = TempPassword.set(jdbc, encoder, staff);
    }

    @AfterEach
    void tearDown() {
        staffPassword.close();
        tmpAdmin.drop();
    }

    @Test
    void systemAccountSignsInAtBusinessLoginButStillIpGated() throws Exception {
        // Màn đăng nhập chung nhận mọi loại tài khoản, kể cả quản trị.
        String admin = tmpAdmin.username;
        String password = TempAccount.PASSWORD;
        MockHttpServletResponse business = login(admin, password, null, "127.0.0.1");
        assertThat(business.getStatus()).isNotEqualTo(401);
        assertThat(message(business)).isNotEqualTo(INVALID);

        // Danh sách IP của khu quản trị vẫn áp dụng khi vào từ màn chung.
        MockHttpServletResponse blocked = login(admin, password, "business", BLOCKED_IP);
        assertThat(blocked.getStatus()).isEqualTo(403);
        // Sai mật khẩu từ IP bị chặn vẫn nhận câu chung, không lộ đây là tài khoản quản trị.
        assertThat(message(login(admin, "sai-mat-khau", null, BLOCKED_IP))).isEqualTo(INVALID);
    }

    @Test
    void schoolAccountIsRejectedAtAdminLogin() throws Exception {
        String password = TempPassword.VALUE;
        MockHttpServletResponse admin = login(staff, password, "admin", "127.0.0.1");
        assertThat(admin.getStatus()).isEqualTo(401);
        // Cùng câu với sai mật khẩu, không lộ tài khoản có tồn tại ở khu kia.
        assertThat(message(admin)).isEqualTo(INVALID);
        assertThat(message(login(staff, "sai-mat-khau", "admin", "127.0.0.1"))).isEqualTo(INVALID);

        // Ở khu nghiệp vụ thì vào được, danh sách IP của khu quản trị không áp dụng.
        MockHttpServletResponse business = login(staff, password, null, BLOCKED_IP);
        assertThat(business.getStatus()).isEqualTo(200);
        assertThat(read(business).path("expiresIn").asLong()).isEqualTo(Duration.ofMinutes(15).toSeconds());
    }

    @Test
    void invalidAreaIsAValidationError() throws Exception {
        assertThat(login("admin", "x", "khac", "127.0.0.1").getStatus()).isEqualTo(422);
    }

    @Test
    void adminSignsInAtAdminAreaWithShortSession() throws Exception {
        // Quản trị tạm chưa bật xác thực qua email: đăng nhập được nhưng bị yêu cầu thiết lập.
        MockHttpServletResponse response = login(tmpAdmin.username, TempAccount.PASSWORD, "admin", ALLOWED_IP);
        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode body = read(response);
        assertThat(body.path("expiresIn").asLong()).isEqualTo(Duration.ofMinutes(5).toSeconds());
        assertThat(body.path("user").path("userType").asString()).isEqualTo("SYSTEM");
        assertThat(body.path("user").path("mfaSetupRequired").asBoolean()).isTrue();

        // Refresh token của phiên quản trị hết hạn không quá 8 giờ.
        String refresh = body.path("refreshToken").asString();
        assertThat(expiresAt(refresh)).isBefore(Instant.now().plus(Duration.ofHours(8)).plusSeconds(60));

        // Làm mới được từ IP cho phép. IP ngoài danh sách bị chặn và token vẫn còn dùng được.
        MockHttpServletResponse blocked = refresh(refresh, BLOCKED_IP);
        assertThat(blocked.getStatus()).isEqualTo(403);
        assertThat(read(blocked).path("adminBlock").asString()).isEqualTo("ip");
        MockHttpServletResponse renewed = refresh(refresh, ALLOWED_IP);
        assertThat(renewed.getStatus()).isEqualTo(200);
        assertThat(read(renewed).path("expiresIn").asLong()).isEqualTo(Duration.ofMinutes(5).toSeconds());
        // Làm mới không kéo phiên quá mốc 8 giờ tính từ lúc đăng nhập.
        assertThat(expiresAt(read(renewed).path("refreshToken").asString()))
                .isBefore(Instant.now().plus(Duration.ofHours(8)).plusSeconds(60));
    }

    private Instant expiresAt(String refreshToken) throws Exception {
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(refreshToken.getBytes(StandardCharsets.UTF_8)));
        return jdbc.queryForObject("select expires_at from refresh_tokens where token_hash = ?", Timestamp.class, hash)
                .toInstant();
    }

    @Test
    void adminLoginFromDisallowedIpIsBlocked() throws Exception {
        MockHttpServletResponse response = login(tmpAdmin.username, TempAccount.PASSWORD, "admin", BLOCKED_IP);
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(message(response)).isEqualTo(AdminAccessDeniedException.IP_MESSAGE);
        assertThat(read(response).path("adminBlock").asString()).isEqualTo("ip");
    }

    @Test
    void adminWithoutSecondFactorReachesOnlyAuthEndpoints() throws Exception {
        User admin = user("admin");
        Assumptions.assumeFalse(admin.isMfaEmail(), "admin đã bật xác thực qua email ở CSDL này");
        String token = jwt.issueAccessToken(admin, Instant.now());

        MockHttpServletResponse users = call(get("/api/admin/users"), token, "127.0.0.1");
        assertThat(users.getStatus()).isEqualTo(403);
        assertThat(message(users)).isEqualTo(AdminAccessDeniedException.MFA_MESSAGE);
        assertThat(read(users).path("adminBlock").asString()).isEqualTo("mfa");
        // Đường cũ không có tên cổng cũng bị chặn.
        assertThat(call(get("/api/users"), token, "127.0.0.1").getStatus()).isEqualTo(403);

        assertThat(call(get("/api/auth/mfa"), token, "127.0.0.1").getStatus()).isEqualTo(200);
        assertThat(call(get("/api/auth/permissions"), token, "127.0.0.1").getStatus()).isEqualTo(200);
        MockHttpServletResponse me = call(get("/api/auth/me"), token, "127.0.0.1");
        assertThat(me.getStatus()).isEqualTo(200);
        assertThat(read(me).path("mfaSetupRequired").asBoolean()).isTrue();
    }

    @Test
    void adminWithSecondFactorIsAdmitted() throws Exception {
        User admin = user("admin");
        Assumptions.assumeFalse(admin.isMfaEmail(), "admin đã bật xác thực qua email ở CSDL này");
        String token = jwt.issueAccessToken(admin, Instant.now());
        setMfaEmail(admin.getId(), true);
        try {
            assertThat(call(get("/api/admin/users"), token, "127.0.0.1").getStatus()).isEqualTo(200);
            assertThat(call(get("/api/admin/users"), token, ALLOWED_IP).getStatus()).isEqualTo(200);
            MockHttpServletResponse me = call(get("/api/auth/me"), token, "127.0.0.1");
            assertThat(read(me).path("mfaSetupRequired").asBoolean()).isFalse();
        } finally {
            setMfaEmail(admin.getId(), false);
        }
        // Tắt lại thì bị chặn ngay ở yêu cầu kế tiếp vì bộ nhớ đệm quyền đã bị xoá.
        assertThat(call(get("/api/admin/users"), token, "127.0.0.1").getStatus()).isEqualTo(403);
    }

    @Test
    void ipAllowlistGuardsAdminPortalAndSystemTokens() throws Exception {
        String admin = jwt.issueAccessToken(user("admin"), Instant.now());
        String school = jwt.issueAccessToken(user(staff), Instant.now());

        MockHttpServletResponse blocked = call(get("/api/admin/users"), admin, BLOCKED_IP);
        assertThat(blocked.getStatus()).isEqualTo(403);
        assertThat(read(blocked).path("adminBlock").asString()).isEqualTo("ip");
        // Token của tài khoản hệ thống bị chặn ở mọi đường từ IP ngoài danh sách, kể cả /api/auth/**.
        assertThat(call(get("/api/auth/me"), admin, BLOCKED_IP).getStatus()).isEqualTo(403);
        // IP nằm trong dải CIDR thì qua được bước kiểm IP.
        assertThat(call(get("/api/auth/me"), admin, ALLOWED_IP).getStatus()).isEqualTo(200);
        // Danh sách IP của khu quản trị không áp dụng cho tài khoản nghiệp vụ.
        assertThat(call(get("/api/school/rooms"), school, BLOCKED_IP).getStatus()).isEqualTo(200);
        // Sai loại tài khoản thì vẫn nhận 403 ở bước chặn cổng.
        assertThat(call(get("/api/admin/users"), school, "127.0.0.1").getStatus()).isEqualTo(403);
    }

    private void setMfaEmail(Long id, boolean on) {
        jdbc.update("update users set mfa_email = ? where id = ?", on, id);
        events.publishEvent(new AuthoritiesChanged.ForUser(id));
    }

    private User user(String username) {
        User user = users.findByUsernameOrEmail(username).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + username);
        return user;
    }


    private MockHttpServletResponse login(String username, String password, String area, String ip) throws Exception {
        Map<String, Object> body = area == null
                ? Map.of("username", username, "password", password)
                : Map.of("username", username, "password", password, "area", area);
        return mvc.perform(withIp(post("/api/auth/login"), ip).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andReturn().getResponse();
    }

    private MockHttpServletResponse refresh(String refreshToken, String ip) throws Exception {
        return mvc.perform(withIp(post("/api/auth/refresh"), ip).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("refreshToken", refreshToken)))).andReturn().getResponse();
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder request, String token, String ip)
            throws Exception {
        return mvc.perform(withIp(request, ip).header("Authorization", "Bearer " + token)).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder withIp(MockHttpServletRequestBuilder request, String ip) {
        return request.with(r -> {
            r.setRemoteAddr(ip);
            return r;
        });
    }

    private JsonNode read(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    }

    private String message(MockHttpServletResponse response) throws Exception {
        return read(response).path("message").asString();
    }
}
