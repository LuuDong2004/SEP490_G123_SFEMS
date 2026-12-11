package com.g123.sfems.module.school.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/**
 * Phòng đang kiểm kê khoá số liệu: tài sản chưa có phòng không xếp được vào phòng đó (KK-T08), và hồ sơ tài sản đang
 * nằm trong phòng đó không sửa được giữa chừng (TS-T14) — biên bản phải khớp bản sổ tổ kiểm kê đã chụp.
 */
@SpringBootTest
@Transactional
class EquipmentInventoryFreezeTest {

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
    long school;
    String staff;
    long room;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        school = TestAccounts.school(jdbc);
        staff = TestAccounts.schoolStaff(jdbc);
        jdbc.update("UPDATE inventory_sessions SET status = 'CANCELLED' WHERE school_id = ? AND status IN ('DRAFT', 'PENDING')",
                school);
        Long picked = jdbc.queryForList("""
                SELECT r.id FROM rooms r LEFT JOIN room_types rt ON rt.id = r.room_type_id
                WHERE r.school_id = ? AND rt.system_key IS DISTINCT FROM 'KHO'
                  AND EXISTS (SELECT 1 FROM equipment e WHERE e.room_id = r.id AND e.status = 'IN_USE')
                ORDER BY r.id LIMIT 1""", Long.class, school).stream().findFirst().orElse(null);
        Assumptions.assumeTrue(picked != null, "Trường thử không có phòng có thiết bị đang sử dụng");
        room = picked;
        MockHttpServletResponse opened = call(post("/api/school/inventory_sessions").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("title", "Kiểm kê thử khoá phòng", "inventoryDate",
                        LocalDate.now().toString(), "council", "Tổ kiểm kê thử", "room", Map.of("id", room)))));
        assertThat(opened.getStatus()).as(opened.getContentAsString()).isEqualTo(201);
    }

    @Test
    void unplacedItemCannotBePlacedIntoRoomBeingCounted() throws Exception {
        Long unplaced = jdbc.queryForList("""
                SELECT id FROM equipment WHERE school_id = ? AND room_id IS NULL AND status IN ('IN_STOCK', 'IN_USE')
                ORDER BY id LIMIT 1""", Long.class, school).stream().findFirst().orElse(null);
        if (unplaced == null) {
            unplaced = jdbc.queryForObject("SELECT id FROM equipment WHERE school_id = ? AND room_id IS NOT NULL"
                    + " AND room_id <> ? AND status = 'IN_STOCK' ORDER BY id LIMIT 1", Long.class, school, room);
            jdbc.update("UPDATE equipment SET room_id = NULL WHERE id = ?", unplaced);
        }

        MockHttpServletResponse refused = call(patch("/api/school/equipment/" + unplaced)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("room", Map.of("id", room)))));

        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("Đang kiểm kê");
        assertThat(jdbc.queryForObject("SELECT room_id FROM equipment WHERE id = ?", Long.class, unplaced)).isNull();
    }

    @Test
    void itemInRoomBeingCountedCannotBeEdited() throws Exception {
        Long item = jdbc.queryForObject("SELECT id FROM equipment WHERE room_id = ? AND status = 'IN_USE' ORDER BY id LIMIT 1",
                Long.class, room);

        MockHttpServletResponse refused = call(patch("/api/school/equipment/" + item)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("note", "Sửa giữa lúc kiểm kê"))));

        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("Đang kiểm kê").contains("Sửa hồ sơ thiết bị sau khi");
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
