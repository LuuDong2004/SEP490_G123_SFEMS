package com.g123.sfems.module.school.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Ca của sheet approveSession, returnSession, rejectSession cần phạm vi dòng THẬT (mock trong InventoryFixture không lọc
 * theo trường): lãnh đạo trường khác không thấy biên bản, lãnh đạo trường không thấy biên bản còn nháp của trường mình
 * (117). Cả hai trả "Không tìm thấy phiếu kiểm kê" — không lộ biên bản có tồn tại.
 *
 * <p>Đi đường HTTP như người dùng: cán bộ thiết bị lập, kiểm đếm, trình; lãnh đạo trường khác / cùng trường bấm duyệt.
 * Chạy trong giao dịch, lùi hết sau mỗi ca.
 */
@SpringBootTest
@Transactional
class InventorySessionScopeTest {

    private static final String API = "/api/school/inventory_sessions";

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @Autowired
    EntityManager em;

    MockMvc mvc;
    String maker;
    String leader;
    String otherLeader;
    long school;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        List<Map<String, Object>> pair = jdbc.queryForList("SELECT u.username AS maker, a.username AS approver, us.school_id"
                + " FROM users u JOIN user_schools us ON us.id = u.id"
                + " JOIN user_schools as2 ON as2.school_id = us.school_id AND as2.campus_id IS NULL JOIN users a ON a.id = as2.id"
                + " WHERE us.campus_id IS NULL AND a.id <> u.id AND u.status = 'ACTIVE' AND a.status = 'ACTIVE'"
                + " AND " + has("u.id", "inventory_sessions:write") + " AND " + has("a.id", "inventory_sessions:approve")
                + " ORDER BY u.id, a.id LIMIT 1");
        Assumptions.assumeTrue(!pair.isEmpty(), "Thiếu cặp tài khoản lập và duyệt biên bản kiểm kê của một trường");
        maker = (String) pair.get(0).get("maker");
        leader = (String) pair.get(0).get("approver");
        school = ((Number) pair.get(0).get("school_id")).longValue();
        List<String> others = jdbc.queryForList("SELECT u.username FROM users u JOIN user_schools us ON us.id = u.id"
                + " WHERE us.school_id <> ? AND us.campus_id IS NULL AND u.status = 'ACTIVE'"
                + " AND " + has("u.id", "inventory_sessions:approve") + " ORDER BY u.id LIMIT 1", String.class, school);
        Assumptions.assumeTrue(!others.isEmpty(), "Thiếu lãnh đạo của trường thứ hai");
        otherLeader = others.get(0);
        // Phiếu dở của trường chặn phiếu mới trùng phạm vi — bỏ hết (giao dịch lùi lại sau mỗi ca).
        jdbc.update("UPDATE inventory_sessions SET status = 'CANCELLED' WHERE school_id = ?"
                + " AND status IN ('DRAFT', 'PENDING', 'APPROVED')", school);
    }

    @Test
    @DisplayName("approveSession UTCID10 - A: lãnh đạo trường khác duyệt biên bản chờ duyệt → Không tìm thấy phiếu kiểm kê")
    void approveSessionUtcid10() throws Exception {
        long id = pendingSession();
        assertNotFound(call(otherLeader, json(post(API + "/" + id + "/approve"), Map.of("note", "Đồng ý"))), id);
        assertThat(status(id)).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("approveSession UTCID12 - A: lãnh đạo trường duyệt biên bản còn Nháp → Không tìm thấy phiếu kiểm kê")
    void approveSessionUtcid12() throws Exception {
        long id = draftSession();
        assertNotFound(call(leader, json(post(API + "/" + id + "/approve"), Map.of("note", "Đồng ý"))), id);
        assertThat(status(id)).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("returnSession UTCID04 - A: lãnh đạo trường khác trả lại biên bản → Không tìm thấy phiếu kiểm kê")
    void returnSessionUtcid04() throws Exception {
        long id = pendingSession();
        assertNotFound(call(otherLeader, json(post(API + "/" + id + "/return"),
                Map.of("note", "  Kiểm đếm lại Phòng Tin học 2  "))), id);
        assertThat(status(id)).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("rejectSession UTCID03 - A: lãnh đạo trường từ chối biên bản còn Nháp → Không tìm thấy phiếu kiểm kê")
    void rejectSessionUtcid03() throws Exception {
        long id = draftSession();
        assertNotFound(call(leader, json(post(API + "/" + id + "/reject"),
                Map.of("note", "Kiểm đếm sai phạm vi, lập biên bản mới"))), id);
        assertThat(status(id)).isEqualTo("DRAFT");
    }

    // ------------------------------------------------------------------ dựng dữ liệu

    private static String has(String userId, String permission) {
        return "EXISTS (SELECT 1 FROM user_roles ur JOIN role_permissions rp ON rp.role_id = ur.role_id"
                + " JOIN permissions p ON p.id = rp.permission_id WHERE ur.user_id = " + userId
                + " AND p.code = '" + permission + "')";
    }

    /** Biên bản nháp một phòng có thiết bị đang dùng, lập bằng tài khoản cán bộ thiết bị. */
    private long draftSession() throws Exception {
        Long room = jdbc.query("""
                SELECT r.id FROM rooms r LEFT JOIN room_types rt ON rt.id = r.room_type_id
                WHERE r.school_id = ? AND rt.system_key IS DISTINCT FROM 'KHO'
                  AND EXISTS (SELECT 1 FROM equipment e WHERE e.room_id = r.id AND e.status = 'IN_USE')
                ORDER BY (SELECT COUNT(*) FROM equipment e WHERE e.room_id = r.id), r.id LIMIT 1""",
                rs -> rs.next() ? rs.getLong(1) : null, school);
        Assumptions.assumeTrue(room != null, "Trường thử không có phòng có thiết bị đang sử dụng");
        Map<String, Object> request = new HashMap<>(Map.of("title", "Kiểm kê thử phạm vi biên bản",
                "inventoryDate", LocalDate.now().toString(), "council", "Tổ kiểm kê thử", "room", Map.of("id", room)));
        JsonNode session = body(call(maker, json(post(API), request)), 201);
        reset();
        return session.path("id").asLong();
    }

    /** Biên bản đã kiểm hết dòng (đúng sổ), có kết luận, đã trình — đang chờ lãnh đạo trường duyệt. */
    private long pendingSession() throws Exception {
        long id = draftSession();
        JsonNode session = body(call(maker, post(API + "/" + id + "/count").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("lines", allFound(id))))), 200);
        assertThat(session.path("id").asLong()).isEqualTo(id);
        reset();
        body(call(maker, json(patch(API + "/" + id), Map.of("concludedBy", "Nguyễn Văn An",
                "conclusion", "Đã kiểm đủ thiết bị, đề nghị ghi kết quả vào sổ."))), 200);
        reset();
        JsonNode submitted = body(call(maker, post(API + "/" + id + "/submit")), 200);
        reset();
        assertThat(submitted.path("status").asText()).isEqualTo("PENDING");
        return id;
    }

    private List<Map<String, Object>> allFound(long id) {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (Long line : jdbc.queryForList("SELECT id FROM inventory_lines WHERE session_id = ? ORDER BY line_no",
                Long.class, id)) {
            lines.add(Map.of("lineId", line, "found", true));
        }
        return lines;
    }

    private String status(long id) {
        reset();
        return jdbc.queryForObject("SELECT status FROM inventory_sessions WHERE id = ?", String.class, id);
    }

    private void assertNotFound(MockHttpServletResponse response, long id) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString(StandardCharsets.UTF_8)).isEqualTo(404);
        assertThat(json.readTree(response.getContentAsString(StandardCharsets.UTF_8)).path("message").asString())
                .isEqualTo("Không tìm thấy phiếu kiểm kê (mã số " + id
                        + ") — có thể đã bị xoá hoặc nằm ngoài phạm vi dữ liệu của bạn");
    }

    /** Đẩy thay đổi xuống CSDL và bỏ bộ nhớ đệm — lần gọi sau đọc lại như một yêu cầu mới. */
    private void reset() {
        em.flush();
        em.clear();
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Map<String, ?> body)
            throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private MockHttpServletResponse call(String username, MockHttpServletRequestBuilder request) throws Exception {
        User user = users.findByUsernameOrEmail(username).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + username);
        MockHttpServletResponse response = mvc.perform(
                request.header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now()))).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }

    private JsonNode body(MockHttpServletResponse response, int status) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
        return json.readTree(response.getContentAsString());
    }
}
