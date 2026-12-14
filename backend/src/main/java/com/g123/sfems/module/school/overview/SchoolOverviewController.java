package com.g123.sfems.module.school.overview;

import com.g123.sfems.shared.web.HeavyQuery;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.equipment.Equipment;
import com.g123.sfems.module.organization.school.repo.SchoolRepository;
import com.g123.sfems.module.school.facility.CampusScope;
import com.g123.sfems.module.school.facility.FacilityCounting;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.Permissions;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.criteria.JoinType;
import java.math.BigDecimal;
import java.sql.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API số liệu tổng hợp các trường {@code /api/school_overview}: cán bộ, cơ sở vật chất, thiết bị, lớp học.
 * Chỉ tính các trường người gọi đọc được theo phân quyền dòng.
 */
@HeavyQuery
@RestController
@RequestMapping("/api/school_overview")
public class SchoolOverviewController {

    private final SchoolRepository schools;
    private final RowLevelSecurity rowLevel;
    private final JdbcTemplate jdbc;
    private final CampusScope campusScope;

    public SchoolOverviewController(SchoolRepository schools, RowLevelSecurity rowLevel, JdbcTemplate jdbc,
            CampusScope campusScope) {
        this.schools = schools;
        this.rowLevel = rowLevel;
        this.jdbc = jdbc;
        this.campusScope = campusScope;
    }

    public record SchoolStats(
            Long id,
            String code,
            String name,
            String ward,
            long staff,
            long campuses,
            long buildings,
            long rooms,
            /** Số hồ sơ thiết bị trên sổ. Không cộng số lượng, vì vật tư theo lô có đơn vị tính khác nhau. */
            long equipment,
            BigDecimal equipmentValue,
            /** Số lớp đang hoạt động của năm học hiện hành. {@code students} là tổng sĩ số của các lớp đó. */
            long classes,
            long students) {
    }

    /**
     * @param schools các trường của một trang
     * @param totals  số liệu cộng trên toàn bộ phạm vi người gọi, không phải tổng của trang
     * @param total   tổng số trường trong phạm vi
     */
    public record Overview(List<SchoolStats> schools, SchoolStats totals, long total) {
    }

    /**
     * Một trang của bảng tổng quan. Tham số phân trang theo data provider ({@code _start}, {@code _end}, {@code q}).
     */
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.SCHOOLS_READ + "')")
    @Transactional(readOnly = true)
    public ResponseEntity<Overview> overview(
            @RequestParam(name = "_start", defaultValue = "0") int start,
            @RequestParam(name = "_end", defaultValue = "50") int end,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "body", required = false) String body,
            @RequestParam(name = "sort", defaultValue = "name") String sort) {

        Specification<School> spec = rowLevel.scope(School.class, Action.READ);
        if (body != null && !body.isBlank()) {
            // "null" là nhóm trường chưa có cơ quan quản lý. Ghép AND sau phạm vi dòng nên không mở rộng được phạm vi.
            Long bodyId = "null".equals(body.trim()) ? null : Long.valueOf(body.trim());
            spec = spec.and((root, query, cb) -> bodyId == null
                    ? cb.isNull(root.get("departmentOfEducation"))
                    : cb.equal(root.get("departmentOfEducation").get("id"), bodyId));
        }
        Specification<School> term = search(q);
        if (term != null) {
            spec = spec.and(term);
        }

        long total = schools.count(spec);
        if (total == 0) {
            return withCount(new Overview(List.of(), empty(), 0), 0);
        }

        int size = Math.max(1, Math.min(end - start, MAX_PAGE));
        String metric = SORT_METRICS.get(sort);
        List<School> visible;
        if (metric == null) {
            visible = schools.findAll(spec, PageRequest.of(start / size, size, Sort.by("name", "id"))).getContent();
        } else {
            // Con số để xếp không nằm trên bảng trường, nên phải đếm cho cả phạm vi, xếp rồi mới cắt trang.
            Long[] all = scopeIds(spec);
            Map<Long, Long> value = count(metric, all);
            List<Long> page = Arrays.stream(all)
                    .sorted(Comparator.comparing((Long id) -> value.getOrDefault(id, 0L)).reversed()
                            .thenComparing(id -> id))
                    .skip(start)
                    .limit(size)
                    .toList();
            Map<Long, School> byId = new HashMap<>();
            schools.findAll(spec.and((root, query, cb) -> root.get("id").in(page))).forEach(x -> byId.put(x.getId(), x));
            visible = page.stream().map(byId::get).filter(Objects::nonNull).toList();
        }
        if (visible.isEmpty()) {
            return withCount(new Overview(List.of(), totalsOf(scopeIds(spec)), total), total);
        }
        Long[] ids = visible.stream().map(School::getId).toArray(Long[]::new);

        Pin pin = pin();
        Map<Long, Long> staff = count("SELECT school_id, count(*) FROM staff WHERE school_id = ANY(?)" + pin.staff()
                + " GROUP BY school_id", ids);
        Map<Long, Long> campuses = count("SELECT school_id, count(*) FROM campuses WHERE school_id = ANY(?)"
                + pin.campuses() + " GROUP BY school_id", ids);
        Map<Long, Long> buildings = count("SELECT school_id, count(*) FROM buildings WHERE school_id = ANY(?)"
                + pin.buildings() + " GROUP BY school_id", ids);
        Map<Long, Long> rooms = count("SELECT school_id, count(*) FROM rooms WHERE school_id = ANY(?)" + pin.rooms()
                + " GROUP BY school_id", ids);

        Map<Long, long[]> classes = new HashMap<>();
        withArray(ids, array -> jdbc.query(
                // Cách đếm lớp của năm học hiện hành dùng chung ở FacilityCounting.
                "SELECT cl.school_id, cl.classes, coalesce(cl.students, 0) FROM (" + pin.classCounts()
                        + ") cl WHERE cl.school_id = ANY(?)",
                rs -> {
                    classes.put(rs.getLong(1), new long[] {rs.getLong(2), rs.getLong(3)});
                },
                array));
        Map<Long, Long> equipment = new HashMap<>();
        Map<Long, BigDecimal> value = new HashMap<>();
        withArray(ids, array -> jdbc.query(
                "SELECT school_id, count(*),"
                        + " coalesce(sum(original_value), 0)"
                        + " FROM equipment WHERE school_id = ANY(?) AND status NOT IN " + OFF_BOOK + pin.equipment()
                        + " GROUP BY school_id",
                rs -> {
                    long sid = rs.getLong(1);
                    equipment.put(sid, rs.getLong(2));
                    value.put(sid, rs.getBigDecimal(3));
                },
                array));

        List<SchoolStats> rows = new ArrayList<>();
        for (School s : visible) {
            long[] c = classes.getOrDefault(s.getId(), new long[2]);
            rows.add(new SchoolStats(s.getId(), s.getCode(), s.getName(), s.getWard() == null ? s.getWardText() : s.getWard().getName(),
                    staff.getOrDefault(s.getId(), 0L), campuses.getOrDefault(s.getId(), 0L),
                    buildings.getOrDefault(s.getId(), 0L), rooms.getOrDefault(s.getId(), 0L),
                    equipment.getOrDefault(s.getId(), 0L), value.getOrDefault(s.getId(), BigDecimal.ZERO), c[0], c[1]));
        }
        // Tổng của toàn phạm vi, chỉ đọc danh sách id nên không nạp entity.
        return withCount(new Overview(rows, totalsOf(scopeIds(spec)), total), total);
    }

    /**
     * Một cơ quan quản lý kèm số trường và số liệu của các trường đó trong phạm vi người gọi.
     *
     * @param id   null ở dòng gộp các trường chưa có cơ quan quản lý
     * @param type {@code ManagingBodyType}, hoặc UNASSIGNED cho dòng gộp nói trên
     */
    public record BodyRow(
            Long id,
            String code,
            String name,
            String type,
            long schools,
            long staff,
            long rooms,
            long equipment) {
    }

    /**
     * Các cơ quan quản lý có ít nhất một trường trong phạm vi người gọi.
     * Số trường chỉ đếm trong phạm vi đó, để không lộ số liệu ngoài quyền xem.
     */
    @GetMapping("/bodies")
    @PreAuthorize("hasAuthority('" + Permissions.SCHOOLS_READ + "')")
    @Transactional(readOnly = true)
    public List<BodyRow> bodies() {
        Long[] ids = scopeIds(rowLevel.scope(School.class, Action.READ));
        if (ids.length == 0) {
            return List.of();
        }
        List<BodyRow> out = new ArrayList<>();
        // Đếm gộp theo trường trong truy vấn con rồi mới cộng lên cơ quan. JOIN thẳng các bảng con thì dòng bị nhân
        // lên.
        withArray(ids, array -> jdbc.query(
                "SELECT d.id, d.code, d.name, d.type, count(*),"
                        + " coalesce(sum(st.n), 0), coalesce(sum(rm.n), 0),"
                        + " coalesce(sum(eq.units), 0)"
                        + " FROM schools s"
                        + " JOIN departments_of_education d"
                        + "   ON d.id = s.department_of_education_id"
                        + " LEFT JOIN (SELECT school_id, count(*) n FROM staff GROUP BY school_id) st"
                        + "   ON st.school_id = s.id"
                        + " LEFT JOIN (SELECT school_id, count(*) n FROM rooms GROUP BY school_id) rm"
                        + "   ON rm.school_id = s.id"
                        + " LEFT JOIN (SELECT school_id, count(*) units"
                        + "            FROM equipment WHERE status NOT IN " + OFF_BOOK
                        + "            GROUP BY school_id) eq"
                        + "   ON eq.school_id = s.id"
                        + " WHERE s.id = ANY(?)"
                        + " GROUP BY d.id, d.code, d.name, d.type"
                        // Sở đứng trước, các cơ quan khác theo tên.
                        + " ORDER BY CASE d.type WHEN 'SO' THEN 0 ELSE 1 END, d.name",
                rs -> {
                    out.add(new BodyRow(rs.getLong(1), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getLong(5), rs.getLong(6), rs.getLong(7),
                            rs.getLong(8)));
                },
                array));

        // Thêm dòng gộp các trường chưa có cơ quan quản lý, để tổng các nhánh bằng tổng số trường.
        withArray(ids, array -> jdbc.query(
                "SELECT count(*) FROM schools s"
                        + " WHERE s.id = ANY(?) AND s.department_of_education_id IS NULL",
                rs -> {
                    long n = rs.getLong(1);
                    if (n > 0) {
                        out.add(new BodyRow(null, UNASSIGNED, "Chưa xác định cơ quan quản lý",
                                UNASSIGNED, n, 0, 0, 0));
                    }
                },
                array));
        return out;
    }

    /** Trạng thái đã ra khỏi sổ, không đếm là thiết bị của trường. */
    private static final String OFF_BOOK = "('LOST')";

    /** Các cách xếp danh sách trường theo số liệu: tên tham số và câu đếm theo trường. */
    private static final Map<String, String> SORT_METRICS = Map.of(
            "equipment", "SELECT school_id, count(*) FROM equipment WHERE school_id = ANY(?) AND status NOT IN "
                    + OFF_BOOK + " GROUP BY school_id",
            "rooms", "SELECT school_id, count(*) FROM rooms WHERE school_id = ANY(?) GROUP BY school_id",
            "staff", "SELECT school_id, count(*) FROM staff WHERE school_id = ANY(?) GROUP BY school_id");

    /** Loại của dòng gộp các trường chưa có cơ quan quản lý. */
    private static final String UNASSIGNED = "UNASSIGNED";

    /** Số liệu của một trường. Trường ngoài phạm vi trả 404, không phân biệt với id không tồn tại. */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.SCHOOLS_READ + "')")
    @Transactional(readOnly = true)
    public SchoolStats one(@PathVariable Long id) {
        Specification<School> spec = rowLevel.scope(School.class, Action.READ)
                .and((root, query, cb) -> cb.equal(root.get("id"), id));
        School school = schools.findAll(spec, PageRequest.of(0, 1)).stream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Trường", id));
        SchoolStats t = totalsOf(new Long[] {school.getId()});
        return new SchoolStats(
                school.getId(),
                school.getCode(),
                school.getName(),
                school.getWard() == null ? school.getWardText() : school.getWard().getName(),
                t.staff(), t.campuses(), t.buildings(), t.rooms(),
                t.equipment(),
                t.equipmentValue(), t.classes(), t.students());
    }

    /** Số dòng tối đa của một trang. */
    private static final int MAX_PAGE = 200;

    private static ResponseEntity<Overview> withCount(Overview body, long total) {
        // Cùng header X-Total-Count với các danh sách khác.
        return ResponseEntity.ok().header("X-Total-Count", Long.toString(total)).body(body);
    }

    /** Id của mọi trường trong phạm vi, để dùng trong các câu SQL gộp. */
    private Long[] scopeIds(Specification<School> spec) {
        return schools.findBy(spec, fluent -> fluent.project("id").all()).stream()
                .map(School::getId)
                .toArray(Long[]::new);
    }

    /** Tìm theo mã, tên và địa bàn. */
    private static Specification<School> search(String q) {
        if (q == null || q.isBlank()) {
            return null;
        }
        // Tìm không phân biệt dấu.
        String term = q.trim();
        return (root, query, cb) -> cb.or(
                ListParams.foldedLike(cb, root.get("code"), term),
                ListParams.foldedLike(cb, root.get("name"), term),
                ListParams.foldedLike(cb, root.join("ward", JoinType.LEFT).get("name"), term),
                ListParams.foldedLike(cb, root.get("wardText"), term));
    }

    /** Số liệu cộng trên một tập trường, tính bằng SQL gộp. */
    private SchoolStats totalsOf(Long[] ids) {
        if (ids.length == 0) {
            return empty();
        }
        Pin pin = pin();
        long staff = sum("SELECT count(*) FROM staff WHERE school_id = ANY(?)" + pin.staff(), ids);
        long campuses = sum("SELECT count(*) FROM campuses WHERE school_id = ANY(?)" + pin.campuses(), ids);
        long buildings = sum("SELECT count(*) FROM buildings WHERE school_id = ANY(?)" + pin.buildings(), ids);
        long rooms = sum("SELECT count(*) FROM rooms WHERE school_id = ANY(?)" + pin.rooms(), ids);
        long[] cls = new long[2];
        withArray(ids, array -> jdbc.query(
                "SELECT coalesce(sum(cl.classes), 0), coalesce(sum(cl.students), 0) FROM ("
                        + pin.classCounts() + ") cl WHERE cl.school_id = ANY(?)",
                rs -> {
                    cls[0] = rs.getLong(1);
                    cls[1] = rs.getLong(2);
                },
                array));

        long[] eq = new long[1];
        BigDecimal[] value = {BigDecimal.ZERO};
        withArray(ids, array -> jdbc.query(
                "SELECT count(*),"
                        + " coalesce(sum(original_value), 0)"
                        + " FROM equipment WHERE school_id = ANY(?) AND status NOT IN " + OFF_BOOK + pin.equipment(),
                rs -> {
                    eq[0] = rs.getLong(1);
                    value[0] = rs.getBigDecimal(2);
                },
                array));

        return new SchoolStats(null, null, "Tổng", null, staff, campuses, buildings, rooms,
                eq[0], value[0] == null ? BigDecimal.ZERO : value[0], cls[0], cls[1]);
    }

    /** Các vế SQL lọc theo cơ sở của tài khoản. Tài khoản không giới hạn cơ sở thì không lọc. */
    private record Pin(Long campus) {

        private String c() {
            return String.valueOf(campus.longValue());
        }

        String staff() {
            return campus == null ? " " : FacilityCounting.ownCampusInSql("staff.campus_id", "staff.school_id", c());
        }

        String campuses() {
            return campus == null ? " " : FacilityCounting.ownCampusInSql("campuses.id", "campuses.school_id", c());
        }

        String buildings() {
            return campus == null ? " "
                    : FacilityCounting.ownCampusInSql("buildings.campus_id", "buildings.school_id", c());
        }

        String rooms() {
            return campus == null ? " " : FacilityCounting.roomInCampusSql("rooms.id", "rooms.school_id", c());
        }

        String equipment() {
            return campus == null ? " "
                    : FacilityCounting.roomInCampusSql("equipment.room_id", "equipment.school_id", c());
        }

        String classCounts() {
            return campus == null ? FacilityCounting.CLASS_COUNTS : FacilityCounting.classCountsOf(campus);
        }
    }

    private Pin pin() {
        return new Pin(campusScope.pinnedCampusId());
    }

    private long sum(String sql, Long[] ids) {
        long[] out = {0};
        // Phải viết lambda dạng khối, vì dạng biểu thức khớp cả RowCallbackHandler lẫn ResultSetExtractor.
        withArray(ids, array -> jdbc.query(sql, rs -> {
            out[0] = rs.getLong(1);
        }, array));
        return out[0];
    }

    private Map<Long, Long> count(String sql, Long[] ids) {
        Map<Long, Long> out = new HashMap<>();
        withArray(ids, array -> jdbc.query(sql, rs -> {
            out.put(rs.getLong(1), rs.getLong(2));
        }, array));
        return out;
    }

    private void withArray(Long[] ids, java.util.function.Consumer<Array> body) {
        jdbc.execute((ConnectionCallback<Void>) con -> {
            Array array = con.createArrayOf("bigint", ids);
            try {
                body.accept(array);
            } finally {
                array.free();
            }
            return null;
        });
    }

    private static SchoolStats empty() {
        return new SchoolStats(null, null, "Tổng", null, 0, 0, 0, 0, 0, BigDecimal.ZERO, 0, 0);
    }
}
