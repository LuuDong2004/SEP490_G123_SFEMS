package com.g123.sfems.module.school.voucher;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.school.facility.RoomService;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.JwtService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;

/**
 * Phiếu ghi tăng đưa thiết bị vào phòng đang kiểm kê thì không trình được: tính cả phòng riêng của từng cái và dòng
 * chưa chọn phòng, vì dòng đó về kho của trường lúc duyệt.
 */
@SpringBootTest
@Transactional
class InventoryFreezeIntakeTest {

    private static final String INTAKES = "equipment_intakes";

    @Autowired
    VoucherWorkflow workflow;

    @Autowired
    RoomService rooms;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager em;

    @Autowired
    JwtService jwt;

    @Autowired
    JwtDecoder decoder;

    @Autowired
    UserRepository users;

    long school;
    long counted;
    long free;
    long storeroom;
    long serial;
    long bulk;

    @BeforeEach
    void setUp() {
        List<Map<String, Object>> maker = jdbc.queryForList("""
                SELECT u.username, us.school_id FROM users u JOIN user_schools us ON us.id = u.id
                WHERE us.campus_id IS NULL AND u.status = 'ACTIVE' AND EXISTS (
                    SELECT 1 FROM user_roles ur JOIN role_permissions rp ON rp.role_id = ur.role_id
                    JOIN permissions p ON p.id = rp.permission_id
                    WHERE ur.user_id = u.id AND p.code = 'equipment_intakes:write')
                ORDER BY u.id LIMIT 1""");
        Assumptions.assumeTrue(!maker.isEmpty(), "Thiếu tài khoản lập phiếu ghi tăng");
        school = ((Number) maker.get(0).get("school_id")).longValue();
        signIn((String) maker.get(0).get("username"));
        // Phiếu kiểm kê dở của trường làm nhiễu, giao dịch test sẽ rollback.
        jdbc.update("UPDATE inventory_sessions SET status = 'CANCELLED' WHERE school_id = ?"
                + " AND status IN ('DRAFT', 'PENDING')", school);
        counted = room("THU-DEM");
        free = room("THU-TRONG");
        Room store = rooms.storeroomOf(school);
        if (store == null) {
            storeroom = room("THU-KHO");
            jdbc.update("UPDATE rooms SET name = 'Kho thử' WHERE id = ?", storeroom);
        } else {
            storeroom = store.getId();
        }
        serial = catalog("SERIAL");
        bulk = catalog("BULK");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void roomOfTheLineBeingCountedIsRefused() {
        count(counted);
        assertFrozen(intake(serial, 2, counted, null));
    }

    @Test
    void roomOfOneUnitBeingCountedIsRefused() {
        count(counted);
        // Cái thứ hai có phòng riêng là phòng đang kiểm, cái thứ nhất theo phòng của dòng.
        assertFrozen(intake(serial, 2, free, "\n" + counted));
    }

    @Test
    void lineWithoutRoomIsRefusedWhileTheStoreroomIsCounted() {
        count(storeroom);
        assertFrozen(intake(serial, 2, null, null));
        assertFrozen(intake(bulk, 3, null, null));
    }

    @Test
    void otherRoomsStayOpen() {
        count(counted);
        assertOpen(intake(serial, 2, free, null));
        assertOpen(intake(serial, 2, null, null));
    }

    @Test
    void unitRoomsThatApprovalIgnoresDoNotBlock() {
        count(counted);
        // Chỉ nhận một cái nên phòng của cái thứ hai không dùng tới.
        assertOpen(intake(serial, 1, free, "\n" + counted));
        // Vật tư theo số lượng là một hồ sơ, luôn theo phòng của dòng.
        assertOpen(intake(bulk, 2, free, "\n" + counted));
    }

    @Test
    void roomThatReceivesNothingDoesNotBlock() {
        count(counted);
        // Mọi cái đều có phòng riêng thì phòng của dòng không nhận thiết bị nào.
        assertOpen(intake(serial, 2, counted, free + "\n" + free));
        assertOpen(intake(serial, 0, counted, null));
    }

    @Test
    void storeroomIsNotTouchedWhenEveryUnitHasItsOwnRoom() {
        count(storeroom);
        assertOpen(intake(serial, 2, null, free + "\n" + free));
        assertFrozen(intake(serial, 2, null, free + "\n"));
    }

    @Test
    void lineWithoutRoomThatReceivesNothingDoesNotTouchTheStoreroom() {
        count(storeroom);
        assertOpen(intake(serial, 0, null, null));
    }

    private void assertFrozen(EquipmentIntake intake) {
        assertThatThrownBy(() -> workflow.submit(intake, INTAKES)).isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Đang kiểm kê phòng").hasMessageContaining("số liệu đang khoá");
    }

    private void assertOpen(EquipmentIntake intake) {
        assertThatCode(() -> workflow.submit(intake, INTAKES)).doesNotThrowAnyException();
    }

    private void count(long room) {
        jdbc.update("INSERT INTO inventory_sessions (school_id, title, inventory_date, room_id, status, created_at)"
                + " VALUES (?, 'Kiểm kê thử', CURRENT_DATE, ?, 'DRAFT', now())", school, room);
    }

    private long room(String code) {
        return jdbc.queryForObject("INSERT INTO rooms (school_id, code, name, created_at) VALUES (?, ?, ?, now())"
                + " RETURNING id", Long.class, school, code, "Phòng " + code);
    }

    private long catalog(String tracking) {
        List<Long> ids = jdbc.queryForList("SELECT id FROM equipment_catalogs WHERE tracking_type = ? AND active"
                + " ORDER BY id LIMIT 1", Long.class, tracking);
        Assumptions.assumeTrue(!ids.isEmpty(), "Thiếu thiết bị danh mục " + tracking);
        return ids.get(0);
    }

    private EquipmentIntake intake(long catalog, int received, Long room, String unitRooms) {
        Long id = jdbc.queryForObject("INSERT INTO equipment_intakes (school_id, intake_date, status, created_at)"
                + " VALUES (?, CURRENT_DATE, 'DRAFT', now()) RETURNING id", Long.class, school);
        jdbc.update("INSERT INTO equipment_intake_lines (intake_id, line_no, catalog_id, name, document_quantity,"
                + " received_quantity, variance_reason, room_id, unit_room_ids, created_at)"
                + " VALUES (?, 1, ?, 'Thử', ?, ?, ?, ?, ?, now())", id, catalog, Math.max(received, 1), received,
                received == 0 ? "Hàng chưa về" : null, room, unitRooms);
        return em.find(EquipmentIntake.class, id);
    }

    private void signIn(String username) {
        User user = users.findByUsernameOrEmail(username).orElseThrow();
        String token = jwt.issueAccessToken(user, Instant.now(), null);
        List<SimpleGrantedAuthority> granted = jdbc.queryForList("SELECT DISTINCT p.code FROM user_roles ur"
                + " JOIN role_permissions rp ON rp.role_id = ur.role_id JOIN permissions p ON p.id = rp.permission_id"
                + " WHERE ur.user_id = ?", String.class, user.getId()).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(decoder.decode(token), granted));
    }
}
