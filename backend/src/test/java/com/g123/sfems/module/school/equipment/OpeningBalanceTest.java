package com.g123.sfems.module.school.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.support.TestAccounts;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Khai tay / nhập từ tệp (số dư đầu kỳ) khớp với các luồng có duyệt: chốt số dư thì thiết bị mới phải qua phiếu ghi
 * tăng; đang kiểm kê thì không thêm vào chỗ đang kiểm; mã cũ giữ làm mã hiện hành cho tới khi cấp mã chuẩn (TS-05);
 * hồ sơ có dòng lịch sử vào sổ (TS-04); hồ sơ khai nhầm chưa qua phiếu nào thì xoá được.
 */
@SpringBootTest
@Transactional
class OpeningBalanceTest {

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

    MockMvc mvc;
    Map<String, Object> sample;
    String staff;
    String leader;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        // Cán bộ thiết bị và lãnh đạo của cùng một trường THPT thử, chọn theo vai (TestAccounts).
        long school = TestAccounts.school(jdbc);
        staff = TestAccounts.schoolStaff(jdbc);
        leader = TestAccounts.schoolLeader(jdbc);
        sample = jdbc.queryForMap("SELECT catalog_id, unit_id, room_id FROM equipment WHERE school_id = ?"
                + " AND room_id IS NOT NULL ORDER BY id LIMIT 1", school);
        jdbc.update("DELETE FROM school_opening_balances WHERE school_id = ?", school);
        jdbc.update("UPDATE inventory_sessions SET status = 'CANCELLED' WHERE school_id = ? AND status IN ('DRAFT', 'PENDING')",
                school);
    }

    @Test
    void oldCodeStaysUntilStandardCodeIsAssigned() throws Exception {
        JsonNode item = body(create(staff, "SOCU-TEST-01"), 201);
        assertThat(item.path("code").asText()).isEqualTo("SOCU-TEST-01");
        assertThat(item.path("legacyCode").isNull() || item.path("legacyCode").isMissingNode()).isTrue();

        long id = item.path("id").asLong();
        JsonNode coded = body(call(staff, post("/api/school/equipment/" + id + "/standard-code")), 200);
        // TT.TR.MH.LT.ST.NC: số thứ tự bốn chữ số (mã cấp trước đó còn ba chữ số vẫn hợp lệ, Báo cáo 4).
        assertThat(coded.path("code").asText()).matches("^\\d{2}\\.[A-Z0-9]{2}\\.\\d{2}\\.(TB|PM|HL)\\.\\d{3,4}\\.\\d{2}$");
        assertThat(coded.path("legacyCode").asText()).isEqualTo("SOCU-TEST-01");

        JsonNode history = body(call(staff, get("/api/school/equipment/" + id + "/history")), 200);
        assertThat(history.toString()).contains("Vào sổ: số dư đầu kỳ").contains("Cấp mã chuẩn thay mã cũ SOCU-TEST-01");
    }

    /** BUG-01 / D-004 (IT-TS04-03): sửa serial, model trên hồ sơ phải hiện trên dòng thời gian của trường (TS-04). */
    @Test
    void editingSerialAndModelLeavesHistoryForSchool() throws Exception {
        long id = body(create(staff, null), 201).path("id").asLong();
        String serial = "SERIAL-LS-" + System.nanoTime();
        MockHttpServletResponse patched = call(staff, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .patch("/api/school/equipment/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("serialNumber", serial, "model", "EB-X51"))));
        body(patched, 200);

        JsonNode history = body(call(staff, get("/api/school/equipment/" + id + "/history")), 200);
        JsonNode serialRow = null;
        JsonNode modelRow = null;
        for (JsonNode row : history) {
            if ("serialNumber".equals(row.path("field").asText())) serialRow = row;
            if ("model".equals(row.path("field").asText())) modelRow = row;
        }
        assertThat(serialRow).as(history.toString()).isNotNull();
        assertThat(serialRow.path("toValue").asText()).isEqualTo(serial);
        assertThat(serialRow.path("actorName").asText()).isNotBlank();
        assertThat(serialRow.path("createdAt").asText()).isNotBlank();
        assertThat(modelRow).as(history.toString()).isNotNull();
        assertThat(modelRow.path("toValue").asText()).isEqualTo("EB-X51");
    }

    @Test
    void mistakenRecordWithoutVoucherCanBeDeletedWhileOpeningBalanceIsOpen() throws Exception {
        long id = body(create(staff, null), 201).path("id").asLong();
        assertThat(call(staff, delete("/api/school/equipment/" + id)).getStatus()).isEqualTo(200);
    }

    @Test
    void closingOpeningBalanceBlocksManualEntry() throws Exception {
        assertThat(call(staff, post("/api/school/equipment/opening-balance/close")).getStatus())
                .as("cán bộ thiết bị không tự chốt").isEqualTo(403);
        JsonNode state = body(call(leader, post("/api/school/equipment/opening-balance/close")), 200);
        assertThat(state.path("closedAt").isNull()).isFalse();
        assertThat(state.path("equipmentCount").asInt()).isPositive();

        MockHttpServletResponse refused = create(staff, null);
        assertThat(refused.getStatus()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("đã chốt số dư đầu kỳ").contains("phiếu ghi tăng");
        assertThat(call(leader, post("/api/school/equipment/opening-balance/close")).getStatus())
                .as("chốt lần hai").isEqualTo(422);
    }

    @Test
    void countingInventoryBlocksManualEntry() throws Exception {
        String session = json.writeValueAsString(Map.of("title", "Kiểm kê thử khoá khai tay",
                "inventoryDate", LocalDate.now().toString(), "council", "Tổ kiểm kê thử"));
        MockHttpServletResponse opened = call(staff, post("/api/school/inventory_sessions")
                .contentType(MediaType.APPLICATION_JSON).content(session));
        assertThat(opened.getStatus()).as(opened.getContentAsString()).isEqualTo(201);
        MockHttpServletResponse refused = create(staff, null);
        assertThat(refused.getStatus()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("Đang kiểm kê").contains("Thêm thiết bị vào sổ sau khi");
    }

    private MockHttpServletResponse create(String username, String code) throws Exception {
        Map<String, Object> request = new java.util.HashMap<>(Map.of(
                "name", "Thiết bị thử số dư đầu kỳ",
                "catalog", Map.of("id", sample.get("catalog_id")),
                "room", Map.of("id", sample.get("room_id")),
                "quantity", 1,
                "originalValue", 1_000_000,
                "usageStartYear", 2020));
        if (sample.get("unit_id") != null) {
            request.put("unit", Map.of("id", sample.get("unit_id")));
        }
        // Form gửi sẵn mã gợi ý của hệ thống; người dùng gõ đè khi thiết bị mang tem cũ.
        request.put("code", code != null ? code : body(call(username, get("/api/school/equipment/next-code")
                .param("catalogId", String.valueOf(sample.get("catalog_id")))), 200).path("code").asText());
        return call(username, post("/api/school/equipment").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request)));
    }

    private MockHttpServletResponse call(String username,
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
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
