package com.g123.sfems.module.report;

import com.g123.sfems.domain.catalog.standard.EquipmentNorm;
import com.g123.sfems.domain.catalog.standard.NormBasis;
import com.g123.sfems.module.report.ReportService.Column;
import com.g123.sfems.module.report.ReportService.Params;
import com.g123.sfems.module.report.ReportService.Report;
import com.g123.sfems.module.school.facility.FacilityCounting;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Các báo cáo phân tích: nằm kho kéo dài, cập nhật dữ liệu của đơn vị, dữ liệu bất thường, sổ sách, chuẩn phòng bộ môn.
 * Không phải bean, {@link ReportService} tự tạo. Mọi truy vấn lọc phạm vi qua {@link ReportService#scope}.
 */
final class AnalysisReports {

    /** Trần dòng của sổ thiết bị, đủ cho trường lớn nhất. */
    static final int LEDGER_LIMIT = 20_000;

    /** Trạng thái còn dùng được, phải khớp {@code AdequacyService.USABLE}. */
    private static final String USABLE = " ('IN_STOCK', 'IN_USE') ";
    private static final String LOCAL_DATE = " AT TIME ZONE 'Asia/Ho_Chi_Minh')::date";

    private final JdbcTemplate jdbc;
    private final ReportService reports;

    AnalysisReports(JdbcTemplate jdbc, ReportService reports) {
        this.jdbc = jdbc;
        this.reports = reports;
    }

    // ------------------------------------------------------------------ nằm kho kéo dài

    /**
     * Thiết bị nằm kho từ {@code days} ngày, tính từ lần đổi trạng thái cuối, chưa đổi lần nào thì từ ngày tiếp nhận.
     */
    Report idle(Params p, int days) {
        String since = "COALESCE((u.changed_at" + LOCAL_DATE + ", e.received_date, (e.created_at" + LOCAL_DATE + ")";
        List<Map<String, Object>> rows = jdbc.queryForList("WITH u AS (SELECT h.equipment_id, MAX(h.created_at)"
                + " AS changed_at FROM equipment_history h WHERE h.field = 'status' GROUP BY h.equipment_id)"
                + " SELECT e.id AS equipment_id, s.name AS school, e.code, e.name, c.name AS catalog, r.name AS room, st.name AS manager,"
                + " e.received_date, " + since + " AS in_stock_since,"
                + " (CURRENT_DATE - " + since + ") AS idle_days, e.quantity, e.original_value"
                + " FROM equipment e JOIN schools s ON s.id = e.school_id"
                + " LEFT JOIN equipment_catalogs c ON c.id = e.catalog_id LEFT JOIN rooms r ON r.id = e.room_id"
                + " LEFT JOIN staff st ON st.id = e.manager_id LEFT JOIN u ON u.equipment_id = e.id"
                + " WHERE e.status = 'IN_STOCK' AND CURRENT_DATE - " + since + " >= ?"
                + reports.assets("e", p) + " ORDER BY idle_days DESC, s.name, e.code LIMIT "
                + ReportService.LIST_LIMIT, days);
        return new Report("idle-equipment", "Thiết bị nằm kho từ " + idleLabel(days) + " trở lên",
                reports.subtitle(p, null),
                List.of(col("school", "Trường", "text"), col("code", "Mã thiết bị", "text"),
                        col("name", "Tên thiết bị", "text"), col("catalog", "DM thiết bị", "text"),
                        col("room", "Kho", "text"), col("manager", "Người quản lý", "text"),
                        col("received_date", "Ngày tiếp nhận", "date"), col("in_stock_since", "Trong kho từ ngày", "date"),
                        col("idle_days", "Số ngày nằm kho", "number"), col("quantity", "Số lượng", "number"),
                        col("original_value", "Nguyên giá (đ)", "money")),
                rows);
    }

    static String idleLabel(int days) {
        return switch (days) {
            case 90 -> "3 tháng";
            case 365 -> "1 năm";
            default -> "6 tháng";
        };
    }

    // ------------------------------------------------------------------ cập nhật dữ liệu

    /**
     * Lần cuối mỗi trường cập nhật thiết bị, phiếu và cơ sở vật chất.
     * {@code staleDays} khác null thì chỉ giữ trường chưa có thiết bị hoặc không cập nhật từ ngần ấy ngày.
     */
    Report lastUpdate(Params p, Integer staleDays) {
        String vouchers = ReportService.voucherTables().keySet().stream()
                .map(t -> "SELECT school_id, updated_at FROM " + t)
                .collect(Collectors.joining(" UNION ALL "));
        String facilities = List.of("rooms", "buildings", "campuses", "school_classes", "staff").stream()
                .map(t -> "SELECT school_id, updated_at FROM " + t)
                .collect(Collectors.joining(" UNION ALL "));
        String sql = "WITH eq AS (SELECT school_id, MAX(updated_at) AS at, COUNT(*) AS n FROM equipment GROUP BY school_id),"
                + " v AS (SELECT school_id, MAX(updated_at) AS at FROM (" + vouchers + ") x GROUP BY school_id),"
                + " f AS (SELECT school_id, MAX(updated_at) AS at FROM (" + facilities + ") x GROUP BY school_id),"
                + " t AS (SELECT s.id, s.code, s.name, dob.name AS body, lv.name AS level, COALESCE(eq.n, 0) AS equipment,"
                + "   eq.at AS eq_at, v.at AS v_at, f.at AS f_at, GREATEST(eq.at, v.at, f.at) AS last_at"
                + "   FROM schools s LEFT JOIN departments_of_education dob ON dob.id = s.department_of_education_id"
                + "   LEFT JOIN education_levels lv ON lv.id = s.education_level_id"
                + "   LEFT JOIN eq ON eq.school_id = s.id LEFT JOIN v ON v.school_id = s.id LEFT JOIN f ON f.school_id = s.id"
                + "   WHERE s.status = 'ACTIVE'" + reports.scope("s.id", p) + ")"
                + " SELECT t.code, t.name, t.body, t.level, t.equipment, (t.eq_at" + LOCAL_DATE + " AS eq_at,"
                + " (t.v_at" + LOCAL_DATE + " AS v_at, (t.f_at" + LOCAL_DATE + " AS f_at,"
                + " (t.last_at" + LOCAL_DATE + " AS last_at, (CURRENT_DATE - (t.last_at" + LOCAL_DATE + ") AS days,"
                + " CASE WHEN t.last_at IS NULL THEN 'Chưa có dữ liệu nào' WHEN t.equipment = 0 THEN 'Chưa nhập thiết bị'"
                + "      ELSE 'Cập nhật ' || (CURRENT_DATE - (t.last_at" + LOCAL_DATE + ") || ' ngày trước' END AS note"
                + " FROM t" + (staleDays == null ? "" : " WHERE t.last_at IS NULL OR t.equipment = 0"
                + " OR t.last_at < now() - make_interval(days => " + staleDays.intValue() + ")")
                + " ORDER BY t.last_at ASC NULLS FIRST, t.name";
        List<Map<String, Object>> rows = jdbc.queryForList(sql);
        List<Column> columns = List.of(col("code", "Mã trường", "text"), col("name", "Trường", "text"),
                col("body", "Cơ quan quản lý", "text"), col("level", "Cấp học", "text"),
                col("equipment", "Số thiết bị", "number"), col("eq_at", "Thiết bị cập nhật", "date"),
                col("v_at", "Phiếu cập nhật", "date"), col("f_at", "Cơ sở vật chất, lớp, cán bộ", "date"),
                col("last_at", "Cập nhật gần nhất", "date"), col("days", "Số ngày", "number"),
                col("note", "Ghi chú", "text"));
        return staleDays == null
                ? new Report("last-update", "Thời điểm cập nhật dữ liệu gần nhất của từng đơn vị",
                        reports.subtitle(p, null), columns, rows)
                : new Report("stale-schools", "Đơn vị chưa cập nhật dữ liệu trong " + staleDays + " ngày",
                        reports.subtitle(p, null), columns, rows);
    }

    // ------------------------------------------------------------------ dữ liệu bất thường

    /**
     * Thiết bị có dữ liệu mâu thuẫn (ngày, trạng thái, số lượng, nguyên giá, serial). Một thiết bị có thể có nhiều
     * dòng.
     */
    Report anomalies(Params p) {
        String base = "SELECT e.id AS equipment_id, s.name AS school, e.code, e.name, %s AS issue, %s AS detail"
                + " FROM equipment e JOIN schools s ON s.id = e.school_id"
                + " LEFT JOIN rooms r ON r.id = e.room_id LEFT JOIN room_types rt ON rt.id = r.room_type_id"
                + " WHERE e.status NOT IN" + ReportService.OFF_BOOK + reports.assets("e", p) + " AND (%s)";
        String money = "to_char(%s, 'FM999G999G999G990')";
        List<String> checks = List.of(
                base.formatted("'Nguyên giá bằng 0 hoặc âm'", money.formatted("e.original_value"), "e.original_value <= 0"),
                base.formatted("'Ngày tiếp nhận ở tương lai'", "to_char(e.received_date, 'DD/MM/YYYY')",
                        "e.received_date > CURRENT_DATE"),
                base.formatted("'Đang sử dụng nhưng chưa xếp chỗ'", "''", "e.status = 'IN_USE' AND e.room_id IS NULL"),
                base.formatted("'Đang sử dụng nhưng nằm ở kho'", "r.name", "e.status = 'IN_USE' AND rt.system_key = 'KHO'"),
                base.formatted("'Trong kho nhưng đặt ở phòng không phải kho'", "r.name",
                        "e.status = 'IN_STOCK' AND r.id IS NOT NULL AND COALESCE(rt.system_key, '') <> 'KHO'"),
                base.formatted("'Số lượng bằng 0 hoặc âm'", "e.quantity::text", "e.quantity <= 0"),
                base.formatted("'Hết bảo hành trước ngày tiếp nhận'",
                        "to_char(e.warranty_expiry, 'DD/MM/YYYY') || ' < ' || to_char(e.received_date, 'DD/MM/YYYY')",
                        "e.warranty_expiry < e.received_date"),
                base.formatted("'Trùng số serial với thiết bị khác của trường'", "e.serial_number",
                        "e.serial_number IS NOT NULL AND btrim(e.serial_number) <> '' AND EXISTS (SELECT 1 FROM equipment o"
                                + " WHERE o.school_id = e.school_id AND o.id <> e.id AND o.serial_number = e.serial_number"
                                + " AND o.status NOT IN" + ReportService.OFF_BOOK + ")"));
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM (" + String.join(" UNION ALL ", checks)
                + ") a ORDER BY school, code, issue LIMIT " + ReportService.LIST_LIMIT);
        return new Report("data-anomalies", "Thiết bị có dữ liệu bất thường", reports.subtitle(p, null),
                List.of(col("school", "Trường", "text"), col("code", "Mã thiết bị", "text"),
                        col("name", "Tên thiết bị", "text"), col("issue", "Bất thường", "text"),
                        col("detail", "Giá trị", "text")),
                rows);
    }

    // ------------------------------------------------------------------ sổ sách thiết bị

    /** Loại sổ theo tham số {@code choice}: nhãn và điều kiện trên phân loại tài sản. */
    static final Map<String, String[]> LEDGERS = new LinkedHashMap<>();

    static {
        LEDGERS.put("all", new String[] {"Bảng theo dõi thiết bị", "TRUE"});
        LEDGERS.put("fixed", new String[] {"Bảng theo dõi tài sản cố định", "cat = 'FIXED_ASSET'"});
        LEDGERS.put("tool", new String[] {"Bảng theo dõi công cụ, dụng cụ", "cat = 'DURABLE_TOOL'"});
        LEDGERS.put("supply", new String[] {"Bảng theo dõi vật tư, hoá chất", "cat IN ('SUPPLY', 'CHEMICAL')"});
    }

    /** Sổ sách thiết bị còn trên sổ. Phân loại tài sản lấy của thiết bị, chưa khai thì lấy theo danh mục. */
    Report ledger(Params p, String choice) {
        String[] ledger = LEDGERS.getOrDefault(choice, LEDGERS.get("all"));
        String body = " FROM (SELECT e.id AS equipment_id, s.name AS school, e.code, e.name,"
                + " c.name AS catalog, u.name AS unit, e.quantity, ei.code AS voucher, e.received_date,"
                + " e.original_value, r.name AS room, st.name AS manager,"
                + " " + ReportService.statusLabel("e.status") + " AS status,"
                + " COALESCE(e.asset_category, c.asset_category) AS cat"
                + " FROM " + reports.equipment(p) + " e JOIN schools s ON s.id = e.school_id"
                + " LEFT JOIN equipment_catalogs c ON c.id = e.catalog_id LEFT JOIN units u ON u.id = e.unit_id"
                + " LEFT JOIN equipment_intake_lines il ON il.id = e.intake_line_id"
                + " LEFT JOIN equipment_intakes ei ON ei.id = il.intake_id"
                + " LEFT JOIN rooms r ON r.id = e.room_id LEFT JOIN staff st ON st.id = e.manager_id"
                + " WHERE e.status NOT IN" + ReportService.OFF_BOOK + reports.assets("e", p) + ") l"
                + " WHERE " + ledger[1];
        // Sổ phải đủ dòng, vượt trần thì phụ đề nói rõ đang hiện bao nhiêu trên bao nhiêu.
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT *" + body
                + " ORDER BY school, received_date NULLS LAST, code, equipment_id LIMIT " + (LEDGER_LIMIT + 1));
        String subtitle = reports.subtitle(p, null);
        if (rows.size() > LEDGER_LIMIT) {
            rows = new java.util.ArrayList<>(rows.subList(0, LEDGER_LIMIT));
            Long total = jdbc.queryForObject("SELECT COUNT(*)" + body, Long.class);
            subtitle += " · Chỉ hiện " + String.format(java.util.Locale.ROOT, "%,d", LEDGER_LIMIT).replace(',', '.') + " dòng đầu trên "
                    + String.format(java.util.Locale.ROOT, "%,d", total).replace(',', '.') + " — chọn một trường để xem đủ sổ";
        }
        rows.forEach(r -> r.remove("cat"));
        return new Report("equipment-ledger", ledger[0], subtitle,
                List.of(col("school", "Trường", "text"), col("code", "Mã thiết bị", "text"),
                        col("name", "Tên thiết bị", "text"), col("catalog", "DM thiết bị", "text"),
                        col("unit", "Đơn vị tính", "text"), col("quantity", "Số lượng", "number"),
                        col("voucher", "Chứng từ ghi tăng", "text"), col("received_date", "Ngày tiếp nhận", "date"),
                        col("original_value", "Nguyên giá (đ)", "money"),
                        col("room", "Chỗ để", "text"),
                        col("manager", "Người quản lý", "text"), col("status", "Trạng thái", "text")),
                rows);
    }

    // ------------------------------------------------------------------ chuẩn phòng bộ môn

    /**
     * Đánh giá từng phòng có gắn môn: so định mức tính theo phòng của môn đó với số thiết bị dùng được đang đặt tại
     * phòng. Một thiết bị có nhiều dòng định mức thì lấy số lớn nhất. Không tính dòng tự chọn và dòng không ghi số.
     */
    Report roomStandard(Params p) {
        List<Map<String, Object>> rows = jdbc.queryForList("WITH need AS ("
                // PER_ROOM_STUDENT: số cần của một phòng = số lượng × ⌈45 ÷ cỡ nhóm⌉.
                + "  SELECT r.id AS room_id, n.catalog_id, MAX(CASE WHEN n.norm_basis = 'PER_ROOM_STUDENT'"
                + "   THEN CEIL(n.min_quantity * CEIL(" + NormBasis.ROOM_STUDENTS + ".0 / COALESCE(n.basis_size, 1)))"
                + "   ELSE n.min_quantity END) AS required"
                + "  FROM rooms r JOIN schools s ON s.id = r.school_id"
                + "  JOIN equipment_standards sd ON sd.education_level_id = s.education_level_id AND sd.status = 'ACTIVE'"
                + "  JOIN equipment_norms n ON n.standard_id = sd.id AND n.norm_basis IN ('PER_ROOM', 'PER_ROOM_STUDENT')"
                + "   AND n.subject_id = r.subject_id AND NOT n.optional AND n.min_quantity IS NOT NULL"
                + "   AND n.catalog_id IS NOT NULL AND" + EquipmentNorm.effectiveTodaySql("n")
                + "  WHERE" + FacilityCounting.COUNTED_ROOM + "AND r.subject_id IS NOT NULL"
                + reports.scope("r.school_id", p) + reports.campusRoom("r.id", "r.school_id", p)
                + "  GROUP BY r.id, n.catalog_id),"
                + " have AS (SELECT need.room_id, need.catalog_id, need.required,"
                + "  (SELECT COALESCE(SUM(CASE WHEN c.tracking_type = 'BULK' THEN x.quantity ELSE 1 END), 0)"
                + "   FROM equipment x JOIN equipment_catalogs c ON c.id = x.catalog_id"
                + "   WHERE x.room_id = need.room_id AND x.catalog_id = need.catalog_id AND x.status IN" + USABLE
                + "  ) AS present FROM need)"
                + " SELECT r.id AS room_id, s.name AS school, r.name AS room, COALESCE(rt.name, 'Chưa phân loại') AS room_type,"
                + " sj.name AS subject, r.area, r.capacity,"
                + " (SELECT COUNT(*) FROM equipment x WHERE x.room_id = r.id AND x.status NOT IN" + ReportService.OFF_BOOK
                + ") AS equipment, COUNT(h.catalog_id) AS norms,"
                + " COUNT(h.catalog_id) FILTER (WHERE h.present >= h.required) AS met,"
                + " COUNT(h.catalog_id) FILTER (WHERE h.present < h.required) AS short,"
                // Tỷ lệ thiết bị đã đủ. Chưa có định mức thì để trống.
                + " CASE WHEN COUNT(h.catalog_id) = 0 THEN NULL ELSE ROUND(100.0 * COUNT(h.catalog_id)"
                + "   FILTER (WHERE h.present >= h.required) / COUNT(h.catalog_id)) END AS percent,"
                + " CASE WHEN COUNT(h.catalog_id) = 0 THEN 'Chưa xác định'"
                + "      WHEN COUNT(h.catalog_id) FILTER (WHERE h.present < h.required) = 0 THEN 'Đạt'"
                + "      ELSE 'Chưa đạt' END AS verdict"
                + " FROM rooms r JOIN schools s ON s.id = r.school_id"
                + " LEFT JOIN room_types rt ON rt.id = r.room_type_id LEFT JOIN subjects sj ON sj.id = r.subject_id"
                + " LEFT JOIN have h ON h.room_id = r.id"
                + " WHERE" + FacilityCounting.COUNTED_ROOM + "AND r.subject_id IS NOT NULL"
                + reports.scope("r.school_id", p) + reports.campusRoom("r.id", "r.school_id", p)
                + " GROUP BY s.name, r.id, r.name, rt.name, sj.name, r.area, r.capacity"
                // Phòng chưa đạt lên đầu, phòng chưa xác định xuống cuối.
                + " ORDER BY COUNT(h.catalog_id) = 0, short DESC, s.name, r.name");
        return new Report("room-standard", "Đánh giá chuẩn phòng bộ môn", reports.subtitle(p, null),
                List.of(col("school", "Trường", "text"), col("room", "Phòng", "text"),
                        col("room_type", "Loại phòng", "text"), col("subject", "Môn", "text"),
                        col("area", "Diện tích (m²)", "number"), col("capacity", "Sức chứa", "number"),
                        col("equipment", "Thiết bị trong phòng", "number"),
                        col("norms", "Thiết bị phải có theo phòng", "number"), col("met", "Đã đủ", "number"),
                        col("short", "Còn thiếu", "number"), col("percent", "% đạt", "number"),
                        col("verdict", "Kết luận", "text")),
                rows);
    }

    // ------------------------------------------------------------------ tiện ích

    private static Column col(String key, String label, String type) {
        return new Column(key, label, type);
    }

    private static String vn(LocalDate d) {
        return "%02d/%02d/%d".formatted(d.getDayOfMonth(), d.getMonthValue(), d.getYear());
    }
}
