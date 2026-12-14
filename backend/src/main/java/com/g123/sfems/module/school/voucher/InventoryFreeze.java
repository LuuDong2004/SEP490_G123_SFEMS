package com.g123.sfems.module.school.voucher;

import com.g123.sfems.module.school.facility.FacilityCounting;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Khoá số liệu khi đang kiểm kê. Từ lúc lập phiếu kiểm kê tới lúc duyệt, phiếu đưa thiết bị vào phạm vi đang kiểm
 * bị từ chối khi trình và khi duyệt, vì thiết bị mới không có trong danh sách đã chụp.
 * {@link VoucherWorkflow} gọi kiểm tra này cho mọi loại phiếu khai trong {@link #TOUCHES}.
 */
@Component
public class InventoryFreeze {

    /** Trạng thái của phiếu kiểm kê chưa duyệt xong. */
    public static final List<String> COUNTING = List.of("DRAFT", "PENDING");

    /** Với mỗi loại phiếu, các câu SQL trả về (trường, phòng) mà phiếu động tới. Tham số duy nhất là id phiếu. */
    private static final Map<String, List<String>> TOUCHES = Map.of(
            "equipment_intakes", List.of(
                    "SELECT v.school_id, l.room_id FROM equipment_intake_lines l"
                            + " JOIN equipment_intakes v ON v.id = l.intake_id WHERE v.id = ?"));

    private final JdbcTemplate jdbc;

    public InventoryFreeze(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Loại phiếu này có bị khoá khi kiểm kê không. */
    public static boolean covers(String resource) {
        return TOUCHES.containsKey(resource);
    }

    /** Báo lỗi nếu phiếu động tới phòng đang có phiếu kiểm kê chưa duyệt xong. */
    public void requireNotFrozen(String resource, Long id) {
        List<String> touches = TOUCHES.get(resource);
        if (touches == null || id == null) {
            return;
        }
        Object[] ids = Collections.nCopies(touches.size(), (Object) id).toArray();
        Map<String, Object> session = countingSession(String.join(" UNION ", touches), ids);
        if (session != null) {
            throw new FieldValidationException("lines", message(session));
        }
    }

    /** Báo lỗi nếu thêm thiết bị mới vào nơi đang kiểm kê, dùng khi khai tay và nhập từ tệp. */
    public void requirePlaceNotFrozen(Long schoolId, Long roomId, String field) {
        if (schoolId == null) {
            return;
        }
        Map<String, Object> session = countingSession("SELECT CAST(? AS BIGINT), CAST(? AS BIGINT)",
                new Object[] {schoolId, roomId});
        if (session != null) {
            throw new FieldValidationException(field, placeMessage(session));
        }
    }

    /** Phiếu kiểm kê chưa duyệt xong có phạm vi chứa một trong các cặp (trường, phòng) của câu {@code touched}. */
    private Map<String, Object> countingSession(String touched, Object[] touchedArgs) {
        // Kiểm kê toàn cơ sở chỉ khoá phòng của cơ sở đó, chưa có phòng thì tính vào cơ sở chính.
        String sql = "SELECT s.code, s.title, r.name AS room, c.name AS campus FROM inventory_sessions s"
                + " LEFT JOIN rooms r ON r.id = s.room_id LEFT JOIN campuses c ON c.id = s.campus_id"
                + " WHERE s.status IN (" + String.join(",", Collections.nCopies(COUNTING.size(), "?")) + ")"
                + " AND EXISTS (SELECT 1 FROM (" + touched + ") t(school_id, room_id)"
                + " WHERE t.school_id = s.school_id AND ((s.room_id IS NULL AND (s.campus_id IS NULL OR "
                + FacilityCounting.campusOfRoomSql("t.room_id", "t.school_id") + " = s.campus_id))"
                + " OR s.room_id = t.room_id))"
                + " ORDER BY s.id LIMIT 1";
        Object[] args = new Object[COUNTING.size() + touchedArgs.length];
        for (int i = 0; i < COUNTING.size(); i++) {
            args[i] = COUNTING.get(i);
        }
        System.arraycopy(touchedArgs, 0, args, COUNTING.size(), touchedArgs.length);
        List<Map<String, Object>> found = jdbc.queryForList(sql, args);
        return found.isEmpty() ? null : found.get(0);
    }

    static String placeMessage(Map<String, Object> session) {
        return "Đang kiểm kê %s theo %s — số liệu đang khoá. Thêm thiết bị vào sổ sau khi phiếu kiểm kê hoàn tất"
                .formatted(scope(session), which(session));
    }

    private static String which(Map<String, Object> session) {
        Object code = session.get("code");
        return code != null ? "phiếu kiểm kê " + code : "phiếu kiểm kê nháp \"" + session.get("title") + "\"";
    }

    private static String scope(Map<String, Object> session) {
        Object room = session.get("room");
        Object campus = session.get("campus");
        return room != null ? "phòng " + room : campus != null ? "cơ sở " + campus : "cả trường";
    }

    static String message(Map<String, Object> session) {
        return "Đang kiểm kê %s theo %s — số liệu đang khoá.".formatted(scope(session), which(session));
    }
}
