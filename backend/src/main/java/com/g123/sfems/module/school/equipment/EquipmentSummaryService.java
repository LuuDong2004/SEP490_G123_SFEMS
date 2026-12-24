package com.g123.sfems.module.school.equipment;

import com.g123.sfems.domain.school.equipment.Equipment;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.organization.school.service.VisibleSchools;
import com.g123.sfems.module.school.facility.CampusScope;
import com.g123.sfems.module.school.facility.FacilityCounting;
import com.g123.sfems.shared.cache.SharedCache;
import com.g123.sfems.shared.office.XlsxWriter;
import com.g123.sfems.shared.web.ListParams;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tổng hợp số lượng thiết bị theo thiết bị hoặc theo kho/phòng, và danh sách từng thiết bị của màn Thiết bị.
 * Vật tư tiêu hao một bản ghi mang cả số lượng nên tổng là {@code SUM(quantity)}, không phải số bản ghi.
 * Dùng SQL thuần nên phạm vi đi qua {@link VisibleSchools}. Bộ lọc phải cùng nghĩa với
 * {@code EquipmentService.ownedFilters}.
 */
@Service
@Transactional(readOnly = true)
public class EquipmentSummaryService {

    public enum By { CATALOG, ROOM }

    /** Trạng thái đã ra khỏi sổ. */
    private static final String OFF_BOOK_SQL = "'LOST'";

    /**
     * Bộ lọc chung. {@code schoolIds} là các trường chọn khi xuất Excel, rỗng là không giới hạn thêm.
     * {@code assetStatus}, {@code condition} là một hoặc nhiều mã cách nhau dấu phẩy.
     */
    public record Filters(Long schoolId, String schoolBody, String catalogType, Long catalogTree, String subject,
                          String q, List<Long> schoolIds, String assetStatus, String condition,
                          /** in: trong danh mục của Sở. out: ngoài danh mục. Trống: cả hai. */
                          String catalogScope,
                          /** Cơ sở của phòng đặt thiết bị, chưa xếp phòng thì tính ở cơ sở chính. */
                          Long campusId) {
        public Filters(Long schoolId, String schoolBody, String catalogType, Long catalogTree, String subject, String q) {
            this(schoolId, schoolBody, catalogType, catalogTree, subject, q, null, null, null, null, null);
        }

        public Filters(Long schoolId, String schoolBody, String catalogType, Long catalogTree, String subject, String q,
                       List<Long> schoolIds) {
            this(schoolId, schoolBody, catalogType, catalogTree, subject, q, schoolIds, null, null, null, null);
        }

        Filters withSchool(Long id) {
            return new Filters(id, schoolBody, catalogType, catalogTree, subject, q, null, assetStatus, condition,
                    catalogScope, campusId);
        }

        /** Bỏ ô tìm, vì danh sách từng thiết bị tự tìm trên mã và tên của nó. */
        Filters withoutQuery() {
            return new Filters(schoolId, schoolBody, catalogType, catalogTree, subject, null, schoolIds, assetStatus,
                    condition, catalogScope, campusId);
        }
    }

    /** Thời gian đệm kết quả khi xem nhiều trường, xem {@link #screen}. */
    static final int CACHE_SECONDS = 30;

    /** Số nhóm (trường và phòng) tối đa trên một trang của bảng theo kho/phòng. */
    static final int MAX_ROOM_PAGE = 200;

    private final JdbcTemplate jdbc;
    private final VisibleSchools visible;
    private final EquipmentCatalogService catalogs;
    private final SummaryCache<Map<String, Object>> cache;
    private final SummaryCache<Long> countCache;
    private final CampusScope campusScope;
    private final com.g123.sfems.module.school.procurement.AdequacyService adequacy;

    public EquipmentSummaryService(JdbcTemplate jdbc, VisibleSchools visible, EquipmentCatalogService catalogs,
                                   SharedCache shared, CampusScope campusScope,
                                   com.g123.sfems.module.school.procurement.AdequacyService adequacy) {
        this.adequacy = adequacy;
        this.jdbc = jdbc;
        this.visible = visible;
        this.catalogs = catalogs;
        this.campusScope = campusScope;
        Duration ttl = Duration.ofSeconds(CACHE_SECONDS);
        this.cache = new SummaryCache<>(ttl, 300, shared, "equipment-summary", shared.mapType(String.class, Object.class));
        this.countCache = new SummaryCache<>(ttl, 500, shared, "equipment-items-count", shared.type(Long.class));
    }

    /**
     * Xuất bảng tổng hợp ra Excel. {@code perSchool} thì thêm mỗi trường một trang tính, chỉ trường có thiết bị khớp bộ
     * lọc.
     */
    public byte[] excel(By by, Filters f, boolean perSchool) {
        boolean byRoom = by == By.ROOM;
        List<XlsxWriter.Tab> tabs = new ArrayList<>();
        tabs.add(new XlsxWriter.Tab(perSchool ? "Tổng hợp" : "Bao cao",
                sheet(by, f, byRoom ? "Thiết bị theo kho / phòng" : "Tổng hợp thiết bị", byRoom)));
        if (perSchool) {
            for (Map<String, Object> school : schoolsOf(f)) {
                Long id = ((Number) school.get("id")).longValue();
                String name = (String) school.get("name");
                Filters one = f.withSchool(id);
                // Trang của một trường không cần cột Trường.
                tabs.add(new XlsxWriter.Tab(name, sheet(by, one, name, false)));
            }
        }
        return XlsxWriter.writeAll(tabs);
    }

    /** Các trường trong phạm vi có thiết bị khớp bộ lọc, xếp theo tên. */
    private List<Map<String, Object>> schoolsOf(Filters f) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = commonWhere(f, args);
        return jdbc.queryForList("""
                SELECT DISTINCT sc.id, sc.name
                FROM equipment x
                JOIN schools sc ON sc.id = x.school_id
                JOIN equipment_catalogs c ON c.id = x.catalog_id
                WHERE x.status NOT IN (""" + OFF_BOOK_SQL + ")" + visible.sqlFilter("x.school_id") + " " + where
                + " ORDER BY sc.name", args.toArray());
    }

    @SuppressWarnings("unchecked")
    private XlsxWriter.Sheet sheet(By by, Filters f, String title, boolean schoolColumn) {
        boolean byRoom = by == By.ROOM;
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> r : (List<Map<String, Object>>) summarize(by, f).get("rows")) {
            Map<String, Object> row = new HashMap<>(r);
            row.put("tracking", "BULK".equals(r.get("tracking_type")) ? "Theo lô" : "Từng cái");
            row.put("minimum", Boolean.TRUE.equals(r.get("minimum_required")) ? "Có" : "");
            readable(row);
            rows.add(row);
        }
        List<XlsxWriter.Column> columns = new ArrayList<>();
        if (schoolColumn) {
            columns.add(new XlsxWriter.Column("school", "Trường", "text"));
        }
        if (byRoom) {
            columns.add(new XlsxWriter.Column("room", "Kho / phòng", "text"));
        }
        columns.add(new XlsxWriter.Column("code", "Mã DM thiết bị", "text"));
        columns.add(new XlsxWriter.Column("name", "Thiết bị", "text"));
        columns.add(new XlsxWriter.Column("subject", "Môn học", "text"));
        columns.add(new XlsxWriter.Column("unit", "ĐVT", "text"));
        columns.add(new XlsxWriter.Column("type", "Loại", "text"));
        columns.add(new XlsxWriter.Column("tracking", "Cách quản lý", "text"));
        columns.add(new XlsxWriter.Column("total", "Tổng", "number"));
        columns.add(new XlsxWriter.Column("in_use", "Đang dùng", "number"));
        columns.add(new XlsxWriter.Column("in_stock", "Trong kho", "number"));
        if (!byRoom) {
            columns.add(new XlsxWriter.Column("required", "Chuẩn tối thiểu: phải có", "number"));
            columns.add(new XlsxWriter.Column("shortage", "Chuẩn tối thiểu: còn thiếu", "number"));
        }
        columns.add(new XlsxWriter.Column("minimum", "Thuộc danh mục tối thiểu", "text"));
        return new XlsxWriter.Sheet(title, "Số lượng theo đơn vị tính của từng thiết bị", columns, rows);
    }

    /** Đơn vị nhỏ và đơn vị lớn gấp nghìn lần, theo tên viết thường trong danh mục Đơn vị tính. */
    private static final Map<String, String> THOUSANDFOLD = Map.of("gam", "Kg", "g", "Kg", "mililít", "Lít", "ml", "Lít");
    private static final List<String> QUANTITIES = List.of("total", "in_use", "in_stock", "required", "shortage");

    /** Đổi gam, mililít sang kg, lít khi tổng từ 1.000 trở lên, cùng cách hiện trên màn. Cả dòng dùng một đơn vị. */
    private static void readable(Map<String, Object> row) {
        Object unit = row.get("unit");
        String big = unit == null ? null : THOUSANDFOLD.get(unit.toString().trim().toLowerCase(Locale.ROOT));
        Object total = row.get("total");
        if (big == null || !(total instanceof Number t) || Math.abs(t.doubleValue()) < 1000) {
            return;
        }
        row.put("unit", big);
        for (String key : QUANTITIES) {
            if (row.get(key) instanceof Number q) {
                row.put(key, new BigDecimal(q.toString()).divide(BigDecimal.valueOf(1000)).setScale(2, RoundingMode.HALF_UP));
            }
        }
    }

    /**
     * Dữ liệu cho màn tổng hợp. Theo kho/phòng thì phân trang theo nhóm, để một phòng không bị tách qua hai trang.
     * Xem nhiều trường thì đệm {@value #CACHE_SECONDS} giây. Xem một trường thì không đệm, để vừa ghi tăng là thấy
     * ngay. {@code SUPPORTS} để người đang chờ kết quả đệm không giữ kết nối CSDL.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public Map<String, Object> screen(By by, Filters f, int start, int size) {
        int from = Math.max(0, start);
        int pageSize = Math.clamp(size, 1, MAX_ROOM_PAGE);
        Supplier<Map<String, Object>> work = by == By.ROOM ? () -> roomPage(f, from, pageSize) : () -> summarize(by, f);
        Set<Long> scope = visible.current();
        boolean wide = f.schoolId() == null && (scope == null || scope.size() > 1);
        if (!wide) {
            return work.get();
        }
        String key = (scope == null ? "*" : new TreeSet<>(scope).toString()) + "|" + by + "|" + f
                + "|c" + campusScope.effectiveFilter(f.campusId())
                + (by == By.ROOM ? "|" + from + "|" + pageSize : "");
        return cache.get(key, work);
    }

    /** Thiết bị còn trên sổ trong phạm vi người xem, nguồn chung của các phép tổng hợp. */
    private String itemsCte() {
        return """
                WITH items AS (
                    SELECT e.school_id, e.catalog_id, e.room_id, e.unit_id, COALESCE(e.quantity, 1) AS q, e.status,
                           e.condition
                    FROM equipment e
                    WHERE e.status NOT IN (""" + OFF_BOOK_SQL + ")" + visible.sqlFilter("e.school_id") + """
                )
                """;
    }

    // Khai SUPPORTS giống screen, vì screen gọi nội bộ nên không qua proxy giao dịch.
    @Transactional(propagation = Propagation.SUPPORTS)
    public Map<String, Object> summarize(By by, Filters f) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = commonWhere(f, args);
        List<Map<String, Object>> rows = jdbc.queryForList(summarySql(by == By.ROOM, where), args.toArray());
        if (by == By.CATALOG) {
            withStandard(rows, f);
        }
        long schools = rows.stream().map(r -> ((Number) r.get("schools")).longValue()).max(Long::compare).orElse(0L);
        return Map.of("by", by.name().toLowerCase(), "rows", rows, "maxSchools", schools);
    }

    /** Gắn số tối thiểu phải có và số còn thiếu vào từng dòng. Thiết bị không thuộc chuẩn thì để trống. */
    private void withStandard(List<Map<String, Object>> rows, Filters f) {
        Set<Long> schools = schoolsInFilter(f);
        Map<Long, int[]> totals = adequacy.catalogTotals(schools, f.campusId());
        for (Map<String, Object> r : rows) {
            int[] t = totals.get(((Number) r.get("catalog_id")).longValue());
            r.put("required", t == null ? null : t[0]);
            r.put("shortage", t == null ? null : t[1]);
            r.put("short_schools", t == null ? null : t[2]);
        }
    }

    /** Các trường mà bộ lọc chọn. null là cả phạm vi. */
    private Set<Long> schoolsInFilter(Filters f) {
        if (f.schoolId() != null) {
            return Set.of(f.schoolId());
        }
        if (f.schoolIds() != null && !f.schoolIds().isEmpty()) {
            return Set.copyOf(f.schoolIds());
        }
        if (f.schoolBody() != null && !f.schoolBody().isBlank()) {
            String body = f.schoolBody().trim();
            List<Long> ids = body.equals("none")
                    ? jdbc.queryForList("SELECT id FROM schools WHERE department_of_education_id IS NULL", Long.class)
                    : jdbc.queryForList("SELECT id FROM schools WHERE department_of_education_id = ?", Long.class,
                            Long.parseLong(body));
            return Set.copyOf(ids);
        }
        return null;
    }

    private String summarySql(boolean byRoom, CharSequence where) {
        return itemsCte() + """
                SELECT c.id AS catalog_id, c.code, c.name, c.tracking_type, c.minimum_required,
                       c.equipment_type_id AS type_id, c.subject_id AS subject_id,
                       c.self_made, c.asset_category, sj.name AS subject, t.name AS type,
                       string_agg(DISTINCT u.name, ' / ' ORDER BY u.name) AS unit,
                """ + (byRoom
                        ? " r.id AS room_id, COALESCE(r.name, 'Chưa xếp phòng') AS room, sc.name AS school, "
                        : " ") + """
                       COUNT(DISTINCT x.school_id) AS schools,
                       COUNT(*) AS records,
                       SUM(x.q) AS total,
                       SUM(x.q) FILTER (WHERE x.status IN ('IN_STOCK', 'IN_USE')) AS usable,
                       SUM(x.q) FILTER (WHERE x.status = 'IN_USE') AS in_use,
                       SUM(x.q) FILTER (WHERE x.status = 'IN_STOCK') AS in_stock
                FROM items x
                JOIN equipment_catalogs c ON c.id = x.catalog_id
                JOIN schools sc ON sc.id = x.school_id
                LEFT JOIN units u ON u.id = COALESCE(x.unit_id, c.unit_id)
                LEFT JOIN subjects sj ON sj.id = c.subject_id
                LEFT JOIN equipment_types t ON t.id = c.equipment_type_id
                """ + (byRoom ? " LEFT JOIN rooms r ON r.id = x.room_id " : " ") + """
                WHERE TRUE""" + " " + where + " " + """
                GROUP BY c.id, c.code, c.name, c.tracking_type, c.minimum_required, c.self_made, c.asset_category,
                         c.equipment_type_id, c.subject_id,
                         sj.name, t.name""" + (byRoom ? ", r.id, r.name, sc.name" : "")
                + " ORDER BY " + (byRoom ? "sc.name, room, " : "") + "c.name";
    }

    /**
     * Một trang của bảng theo kho/phòng: {@code size} nhóm (trường và phòng) từ nhóm thứ {@code start}.
     * Số phòng và số hồ sơ của mỗi trường đếm trên cả danh sách, không chỉ trang này.
     */
    Map<String, Object> roomPage(Filters f, int start, int size) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = commonWhere(f, args);
        String groupsSql = itemsCte() + """
                , g AS (
                    SELECT x.school_id, x.room_id, sc.name AS school, COALESCE(r.name, 'Chưa xếp phòng') AS room,
                           COUNT(*) AS records
                    FROM items x
                    JOIN equipment_catalogs c ON c.id = x.catalog_id
                    JOIN schools sc ON sc.id = x.school_id
                    LEFT JOIN rooms r ON r.id = x.room_id
                    WHERE TRUE""" + " " + where + " " + """
                    GROUP BY x.school_id, x.room_id, sc.name, r.name
                )
                SELECT g.school_id, g.room_id, g.school, g.records,
                       COUNT(*) OVER () AS total_groups,
                       COUNT(*) OVER (PARTITION BY g.school_id) AS school_rooms,
                       SUM(g.records) OVER (PARTITION BY g.school_id) AS school_records,
                       (SELECT COUNT(DISTINCT school_id) FROM g) AS school_count
                FROM g
                ORDER BY g.school, g.room, g.school_id, g.room_id NULLS FIRST
                LIMIT ? OFFSET ?""";
        List<Object> groupArgs = new ArrayList<>(args);
        groupArgs.add(size);
        groupArgs.add(start);
        List<Map<String, Object>> groups = jdbc.queryForList(groupsSql, groupArgs.toArray());
        if (groups.isEmpty()) {
            // Trang vượt quá trang cuối vẫn trả tổng số để màn hình quay về trang có dữ liệu.
            Long total = start == 0 ? Long.valueOf(0) : jdbc.queryForObject(itemsCte() + """
                    SELECT COUNT(DISTINCT (x.school_id, x.room_id)) FROM items x
                    JOIN equipment_catalogs c ON c.id = x.catalog_id
                    JOIN schools sc ON sc.id = x.school_id
                    WHERE TRUE""" + " " + where, Long.class, args.toArray());
            return Map.of("by", "room", "rows", List.of(), "maxSchools", 0L, "total", total == null ? 0L : total,
                    "schoolTotals", List.of());
        }

        // Chỉ đọc thiết bị của các nhóm nằm trên trang.
        StringBuilder pageWhere = new StringBuilder(where).append(" AND (x.school_id, COALESCE(x.room_id, -1)) IN (");
        List<Object> pageArgs = new ArrayList<>(args);
        Map<Long, Map<String, Object>> schoolTotals = new LinkedHashMap<>();
        for (int i = 0; i < groups.size(); i++) {
            Map<String, Object> g = groups.get(i);
            pageWhere.append(i == 0 ? "(?, ?)" : ", (?, ?)");
            pageArgs.add(((Number) g.get("school_id")).longValue());
            pageArgs.add(g.get("room_id") == null ? -1L : ((Number) g.get("room_id")).longValue());
            schoolTotals.computeIfAbsent(((Number) g.get("school_id")).longValue(), id -> {
                Map<String, Object> t = new LinkedHashMap<>();
                t.put("schoolId", id);
                t.put("school", g.get("school"));
                t.put("rooms", ((Number) g.get("school_rooms")).longValue());
                t.put("records", ((Number) g.get("school_records")).longValue());
                return t;
            });
        }
        pageWhere.append(") ");
        List<Map<String, Object>> rows = jdbc.queryForList(summarySql(true, pageWhere), pageArgs.toArray());
        Map<String, Object> first = groups.get(0);
        return Map.of("by", "room", "rows", rows,
                "maxSchools", ((Number) first.get("school_count")).longValue(),
                "total", ((Number) first.get("total_groups")).longValue(),
                "schoolTotals", List.copyOf(schoolTotals.values()));
    }

    /** Bộ lọc riêng của danh sách từng thiết bị. */
    public record ItemFilters(String kind, Long catalogId, String roomId, String status, Boolean profileComplete,
                              String legacyCode, Long intakeId, String expiry, Boolean available,
                              String serial, String originSource, Integer inUseYear) {
    }

    /** Còn từ ngần này ngày trở xuống thì tính là sắp hết hạn. */
    public static final int EXPIRY_WARNING_DAYS = 30;

    /** Một trang danh sách và tổng số dòng. */
    public record ItemPage(List<Map<String, Object>> rows, long total) {
    }

    /**
     * Danh sách từng thiết bị. Câu đầu chỉ lấy id của trang, câu sau mới đọc đủ cột cho các id đó, vì sổ có thể rất
     * lớn. Không lọc trạng thái thì gồm cả hồ sơ đã ghi Mất. Xem nhiều trường thì tổng số được đệm
     * {@value #CACHE_SECONDS} giây.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public ItemPage items(Filters f, ItemFilters i, int start, int size, String sortField, boolean desc) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = commonWhere(f.withoutQuery(), args);
        if (i.kind() != null && !i.kind().isBlank()) {
            // BULK là vật tư tiêu hao quản lý theo số lượng, còn lại quản lý từng cái.
            where.append(i.kind().trim().equalsIgnoreCase("bulk") ? " AND c.tracking_type = 'BULK' "
                    : " AND c.tracking_type IS DISTINCT FROM 'BULK' ");
        }
        if (i.catalogId() != null) {
            where.append(" AND x.catalog_id = ? ");
            args.add(i.catalogId());
        }
        if (i.roomId() != null && !i.roomId().isBlank()) {
            if (i.roomId().trim().equals("none")) {
                where.append(" AND x.room_id IS NULL ");
            } else {
                where.append(" AND x.room_id = ? ");
                args.add(Long.parseLong(i.roomId().trim()));
            }
        }
        if (i.status() != null && !i.status().isBlank()) {
            List<String> statuses = Arrays.stream(i.status().split(","))
                    .map(v -> v.trim().toUpperCase()).filter(v -> v.matches("[A-Z_]+")).toList();
            where.append(statuses.isEmpty() ? " AND FALSE "
                    : " AND x.status IN (" + String.join(",", Collections.nCopies(statuses.size(), "?")) + ") ");
            args.addAll(statuses);
        }
        // Không lọc trạng thái thì hiện cả hồ sơ đã ghi Mất. Các phép đếm tổng hợp vẫn bỏ chúng ra.
        if (i.intakeId() != null) {
            where.append(" AND EXISTS (SELECT 1 FROM equipment_intake_lines il WHERE il.id = x.intake_line_id"
                    + " AND il.intake_id = ?) ");
            args.add(i.intakeId());
        }
        if (i.profileComplete() != null) {
            // Phải cùng điều kiện với Equipment.missingProfile().
            where.append(" AND (x.code ~ ? AND x.unit_id IS NOT NULL"
                    + " AND x.funding_source IS NOT NULL AND x.received_date IS NOT NULL) = ? ");
            args.add(Equipment.STANDARD_CODE_SQL);
            args.add(i.profileComplete());
        }
        if (Boolean.TRUE.equals(i.available())) {
            where.append(" AND COALESCE(x.quantity, 1) > 0 ");
        }
        // expired: đã quá hạn. soon: còn hạn nhưng sắp hết trong EXPIRY_WARNING_DAYS ngày.
        if ("expired".equals(i.expiry())) {
            where.append(" AND x.expiry_date < CURRENT_DATE ");
        } else if ("soon".equals(i.expiry())) {
            where.append(" AND x.expiry_date >= CURRENT_DATE AND x.expiry_date <= CURRENT_DATE + ? ");
            args.add(EXPIRY_WARNING_DAYS);
        }
        if (i.legacyCode() != null && !i.legacyCode().isBlank()) {
            where.append(" AND lower(x.legacy_code) LIKE ? ");
            args.add(ListParams.contains(i.legacyCode().trim().toLowerCase()));
        }
        if (i.serial() != null && !i.serial().isBlank()) {
            where.append(" AND lower(x.serial_number) LIKE ? ");
            args.add(ListParams.contains(i.serial().trim().toLowerCase(Locale.ROOT)));
        }
        if (i.originSource() != null && !i.originSource().isBlank()) {
            // Nhận id, mã hiển thị (NG001), khoá hệ thống (MUA_SAM) hoặc none.
            String origin = i.originSource().trim();
            if (origin.equals("none")) {
                where.append(" AND " + ORIGIN_SQL + " IS NULL ");
            } else if (origin.matches("[0-9]+")) {
                where.append(" AND " + ORIGIN_SQL + " = ? ");
                args.add(Long.parseLong(origin));
            } else {
                where.append(" AND " + ORIGIN_SQL + " IN (SELECT id FROM origin_sources WHERE upper(code) = ? OR system_key = ?) ");
                args.add(origin.toUpperCase(Locale.ROOT));
                args.add(origin.toUpperCase(Locale.ROOT));
            }
        }
        if (i.inUseYear() != null) {
            where.append(" AND " + IN_USE_YEAR_SQL + " = ? ");
            args.add(i.inUseYear());
        }

        if (f.q() != null && !f.q().isBlank()) {
            // Tìm không dấu trên tên, mã, số serial của thiết bị và tên trong danh mục.
            where.append(" AND (").append(folded("x.name")).append(" LIKE ? OR ")
                    .append(folded("coalesce(x.code, '')")).append(" LIKE ? OR ")
                    .append(folded("coalesce(x.serial_number, '')")).append(" LIKE ? OR ")
                    .append(folded("c.name")).append(" LIKE ?) ");
            String pattern = ListParams.contains(ListParams.fold(f.q().trim()));
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }

        String dir = desc ? "DESC" : "ASC";
        String order = switch (sortField == null ? "" : sortField) {
            case "code" -> "x.code " + dir + " NULLS LAST, x.name";
            case "name" -> "x.name " + dir + ", x.code NULLS LAST";
            case "quantity" -> "COALESCE(x.quantity, 1) " + dir + ", x.name";
            case "status" -> "x.status " + dir + ", x.code NULLS LAST";
            case "serialNumber" -> "x.serial_number " + dir + " NULLS LAST, x.code NULLS LAST";
            case "room" -> "(SELECT r.name FROM rooms r WHERE r.id = x.room_id) " + dir + " NULLS LAST, x.code NULLS LAST";
            case "expiryDate" -> "x.expiry_date " + dir + " NULLS LAST, x.code NULLS LAST";
            case "inUseYear" -> IN_USE_YEAR_SQL + " " + dir + " NULLS LAST, x.code NULLS LAST";
            case "intake" -> "(SELECT i.code FROM equipment_intake_lines il JOIN equipment_intakes i ON i.id = il.intake_id"
                    + " WHERE il.id = x.intake_line_id) " + dir + " NULLS LAST, x.code NULLS LAST";
            // Bản xuất Excel xếp các dòng của một trường liền nhau.
            case "school" -> "sc.name, c.name, x.code NULLS LAST, x.id";
            default -> "c.name, x.code NULLS LAST";
        };
        String from = """
                FROM equipment x
                JOIN equipment_catalogs c ON c.id = x.catalog_id
                JOIN schools sc ON sc.id = x.school_id
                WHERE TRUE""" + visible.sqlFilter("x.school_id") + where;

        List<Object> paged = new ArrayList<>(args);
        paged.add(size);
        paged.add(start);
        List<Long> ids = jdbc.queryForList("SELECT x.id " + from + " ORDER BY (x.status IN (" + OFF_BOOK_SQL + ")), "
                + order + ", x.id LIMIT ? OFFSET ?", Long.class, paged.toArray());

        Set<Long> scope = visible.current();
        boolean wide = f.schoolId() == null && i.catalogId() == null && i.intakeId() == null
                && (scope == null || scope.size() > 1);
        Supplier<Long> count = () -> {
            Long n = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, args.toArray());
            return n == null ? 0L : n;
        };
        long total;
        if (start == 0 && ids.size() < size) {
            // Trang đầu chưa đầy thì tổng chính là số dòng vừa đọc.
            total = ids.size();
        } else if (wide) {
            String key = (scope == null ? "*" : new TreeSet<>(scope).toString()) + "|" + from + "|" + args;
            total = countCache.get(key, count);
        } else {
            total = count.get();
        }
        return new ItemPage(details(ids), total);
    }

    /** Nguồn hình thành của thiết bị, không có thì lấy của phiếu ghi tăng đã sinh ra nó. */
    private static final String ORIGIN_SQL = "COALESCE(x.origin_source_id, (SELECT i.origin_source_id"
            + " FROM equipment_intake_lines il JOIN equipment_intakes i ON i.id = il.intake_id"
            + " WHERE il.id = x.intake_line_id))";

    /** Năm đưa vào sử dụng, không khai thì lấy năm tiếp nhận. */
    private static final String IN_USE_YEAR_SQL =
            "COALESCE(x.usage_start_year, CAST(EXTRACT(YEAR FROM x.received_date) AS INTEGER))";

    /** Đọc đủ cột cho các id của trang, giữ đúng thứ tự. */
    private List<Map<String, Object>> details(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        List<Object> args = new ArrayList<>();
        args.add(Equipment.STANDARD_CODE_SQL);
        args.addAll(ids);
        Map<Long, Map<String, Object>> byId = new HashMap<>();
        for (Map<String, Object> r : jdbc.queryForList("""
                SELECT CASE WHEN c.tracking_type = 'BULK' THEN 'bulk' ELSE 'serial' END AS kind,
                       e.id, e.school_id, e.catalog_id, e.room_id, e.code, e.name, COALESCE(e.quantity, 1) AS quantity,
                       e.status, e.legacy_code, e.expiry_date, e.serial_number,
                       COALESCE(e.origin_source_id, i.origin_source_id) AS origin_source_id, os.name AS origin_source_name,
                       COALESCE(e.usage_start_year, CAST(EXTRACT(YEAR FROM e.received_date) AS INTEGER)) AS in_use_year,
                       i.id AS intake_id, i.code AS intake_code,
                       (e.code !~ ?) AS miss_code, (e.unit_id IS NULL) AS miss_unit,
                       (e.funding_source IS NULL) AS miss_funding, (e.received_date IS NULL) AS miss_received,
                       c.code AS catalog_code, c.name AS catalog_name, (c.owner_school_id IS NOT NULL) AS out_of_catalog,
                       u.name AS unit_name,
                       r.name AS room_name, sc.name AS school_name,
                       cp.id AS campus_id, cp.name AS campus_name, cp.is_primary AS campus_main,
                       cp.branch AS campus_branch,
                       ca.id AS cover_id, ca.cover_crop AS cover_crop
                FROM equipment e
                JOIN equipment_catalogs c ON c.id = e.catalog_id
                JOIN schools sc ON sc.id = e.school_id
                LEFT JOIN units u ON u.id = COALESCE(e.unit_id, c.unit_id)
                LEFT JOIN rooms r ON r.id = e.room_id
                LEFT JOIN equipment_intake_lines il ON il.id = e.intake_line_id
                LEFT JOIN equipment_intakes i ON i.id = il.intake_id
                LEFT JOIN origin_sources os ON os.id = COALESCE(e.origin_source_id, i.origin_source_id)
                LEFT JOIN attachments ca ON ca.resource = 'equipment' AND ca.record_id = e.id AND ca.is_cover
                LEFT JOIN campuses cp ON cp.id = """ + FacilityCounting.campusOfRoomSql("e.room_id", "e.school_id") + """
                WHERE e.id IN (""" + String.join(",", Collections.nCopies(ids.size(), "?")) + ")", args.toArray())) {
            byId.put(((Number) r.get("id")).longValue(), r);
        }
        return ids.stream().map(byId::get).filter(r -> r != null).map(EquipmentSummaryService::itemRow).toList();
    }

    /** Dùng thay {@code Map.of} vì cần nhận giá trị null. */
    private static Map<String, Object> ref(Object id, Object code, Object name) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        if (code != null) {
            m.put("code", code);
        }
        if (name != null) {
            m.put("name", name);
        }
        return m;
    }

    private static Map<String, Object> itemRow(Map<String, Object> r) {
        Long id = ((Number) r.get("id")).longValue();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("kind", r.get("kind"));
        out.put("equipmentId", id);
        out.put("code", r.get("code"));
        out.put("name", r.get("name"));
        out.put("catalog", ref(r.get("catalog_id"), r.get("catalog_code"), r.get("catalog_name")));
        out.put("outOfCatalog", Boolean.TRUE.equals(r.get("out_of_catalog")));
        out.put("room", r.get("room_id") == null ? null : ref(r.get("room_id"), null, r.get("room_name")));
        out.put("school", ref(r.get("school_id"), null, r.get("school_name")));
        // Cơ sở lấy theo phòng, rồi khối nhà, không có thì cơ sở chính.
        if (r.get("campus_id") == null) {
            out.put("campus", null);
        } else {
            Map<String, Object> campus = ref(r.get("campus_id"), null, r.get("campus_name"));
            campus.put("primary", Boolean.TRUE.equals(r.get("campus_main")));
            campus.put("branch", Boolean.TRUE.equals(r.get("campus_branch")));
            out.put("campus", campus);
        }
        out.put("quantity", r.get("quantity"));
        out.put("unit", r.get("unit_name"));
        out.put("status", r.get("status"));
        out.put("inStore", "IN_STOCK".equals(r.get("status")));
        out.put("legacyCode", r.get("legacy_code"));
        out.put("serialNumber", r.get("serial_number"));
        out.put("originSource", r.get("origin_source_id") == null ? null
                : ref(r.get("origin_source_id"), null, r.get("origin_source_name")));
        out.put("inUseYear", r.get("in_use_year"));
        out.put("expiryDate", r.get("expiry_date") == null ? null : r.get("expiry_date").toString());
        out.put("intake", r.get("intake_id") == null ? null : ref(r.get("intake_id"), r.get("intake_code"), null));
        // Ảnh đại diện để màn danh sách vẽ ảnh nhỏ đầu dòng.
        if (r.get("cover_id") == null) {
            out.put("cover", null);
        } else {
            Map<String, Object> cover = new LinkedHashMap<>();
            cover.put("id", ((Number) r.get("cover_id")).longValue());
            cover.put("crop", r.get("cover_crop"));
            out.put("cover", cover);
        }
        {
            List<String> missing = new ArrayList<>();
            if (Boolean.TRUE.equals(r.get("miss_code"))) missing.add("mã chuẩn");
            if (Boolean.TRUE.equals(r.get("miss_unit"))) missing.add("đơn vị tính");
            if (Boolean.TRUE.equals(r.get("miss_funding"))) missing.add("nguồn kinh phí");
            if (Boolean.TRUE.equals(r.get("miss_received"))) missing.add("ngày tiếp nhận");
            out.put("profileComplete", missing.isEmpty());
            out.put("missingProfile", missing);
        }
        return out;
    }

    /**
     * Bộ lọc chung cho bảng tổng hợp và danh sách từng thiết bị. Bí danh: x là thiết bị, sc là trường, c là danh mục.
     */
    private StringBuilder commonWhere(Filters f, List<Object> args) {
        StringBuilder where = new StringBuilder();
        if (f.schoolId() != null) {
            where.append(" AND x.school_id = ? ");
            args.add(f.schoolId());
        }
        if (f.schoolIds() != null && !f.schoolIds().isEmpty()) {
            where.append(" AND x.school_id IN (")
                    .append(f.schoolIds().stream().map(id -> "?").collect(Collectors.joining(","))).append(") ");
            args.addAll(f.schoolIds());
        }
        if (f.schoolBody() != null && !f.schoolBody().isBlank()) {
            if (f.schoolBody().trim().equals("none")) {
                where.append(" AND sc.department_of_education_id IS NULL ");
            } else {
                where.append(" AND sc.department_of_education_id = ? ");
                args.add(Long.parseLong(f.schoolBody().trim()));
            }
        }
        if (f.catalogType() != null && !f.catalogType().isBlank()) {
            if (f.catalogType().trim().equals("none")) {
                where.append(" AND c.equipment_type_id IS NULL ");
            } else {
                where.append(" AND c.equipment_type_id = ? ");
                args.add(Long.parseLong(f.catalogType().trim()));
            }
        }
        if (f.subject() != null && !f.subject().isBlank()) {
            if (f.subject().trim().equals("none")) {
                where.append(" AND c.subject_id IS NULL ");
            } else {
                where.append(" AND c.subject_id = ? ");
                args.add(Long.parseLong(f.subject().trim()));
            }
        }
        if (f.catalogTree() != null) {
            List<Long> ids = catalogs.subtreeIds(f.catalogTree());
            where.append(ids.isEmpty() ? " AND FALSE "
                    : " AND c.id IN (" + ids.stream().map(String::valueOf).collect(Collectors.joining(",")) + ") ");
        }
        // Tài khoản một cơ sở luôn bị lọc theo cơ sở của mình.
        where.append(campusScope.sqlFilter("x.room_id", "x.school_id", campusScope.effectiveFilter(f.campusId()), args));
        codes(where, args, "x.status", f.assetStatus());
        codes(where, args, "x.condition", f.condition());
        if ("in".equals(f.catalogScope())) {
            where.append(" AND c.owner_school_id IS NULL ");
        } else if ("out".equals(f.catalogScope())) {
            where.append(" AND c.owner_school_id IS NOT NULL ");
        }
        if (f.q() != null && !f.q().isBlank()) {
            // Tìm không phân biệt dấu, cùng cách với ListParams.foldedLike.
            where.append(" AND (").append(folded("c.name")).append(" LIKE ? OR ").append(folded("c.code"))
                    .append(" LIKE ?) ");
            String pattern = ListParams.contains(ListParams.fold(f.q().trim()));
            args.add(pattern);
            args.add(pattern);
        }
        return where;
    }

    /** Thêm {@code column IN (...)} từ danh sách mã cách nhau dấu phẩy. Không có mã nào hợp lệ thì trả rỗng. */
    private static void codes(StringBuilder where, List<Object> args, String column, String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        List<String> values = Arrays.stream(raw.split(","))
                .map(v -> v.trim().toUpperCase()).filter(v -> v.matches("[A-Z_]+")).distinct().toList();
        if (values.isEmpty()) {
            where.append(" AND FALSE ");
            return;
        }
        where.append(" AND ").append(column).append(" IN (")
                .append(String.join(",", Collections.nCopies(values.size(), "?"))).append(") ");
        args.addAll(values);
    }

    /** Bỏ dấu tiếng Việt trong SQL, tương ứng {@link ListParams#fold}. */
    private static String folded(String column) {
        return "translate(lower(" + column + "), '" + ListParams.VN_ACCENTED + "', '" + ListParams.VN_PLAIN + "')";
    }
}
