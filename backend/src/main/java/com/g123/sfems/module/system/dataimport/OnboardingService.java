package com.g123.sfems.module.system.dataimport;

import com.g123.sfems.domain.catalog.enums.AssetCategory;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.enums.StaffPosition;
import com.g123.sfems.domain.catalog.equipmentcatalog.CatalogOrigin;
import com.g123.sfems.domain.catalog.equipmentcatalog.TrackingType;
import com.g123.sfems.domain.catalog.originsource.OriginRule;
import com.g123.sfems.domain.school.staff.StaffType;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.catalog.equipmentcatalog.SchoolItemRequest;
import com.g123.sfems.module.organization.school.service.VisibleSchools;
import com.g123.sfems.module.school.equipment.EquipmentRequest;
import com.g123.sfems.module.school.equipment.EquipmentService;
import com.g123.sfems.module.school.facility.BuildingRequest;
import com.g123.sfems.module.school.facility.BuildingService;
import com.g123.sfems.module.school.facility.CampusRequest;
import com.g123.sfems.module.school.facility.CampusService;
import com.g123.sfems.module.school.facility.RoomRequest;
import com.g123.sfems.module.school.facility.RoomService;
import com.g123.sfems.module.school.schoolclass.SchoolClassRequest;
import com.g123.sfems.module.school.schoolclass.SchoolClassService;
import com.g123.sfems.module.school.staff.StaffRequest;
import com.g123.sfems.module.school.staff.StaffService;
import com.g123.sfems.module.school.student.StudentRequest;
import com.g123.sfems.module.school.student.StudentService;
import com.g123.sfems.module.school.team.SubjectTeamRequest;
import com.g123.sfems.module.school.team.SubjectTeamService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.BuildingRow;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.CampusRow;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.ClassRow;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.EquipmentRow;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.Message;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.NewItem;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.Result;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.RoomRow;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.Staged;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.StaffRow;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.StudentRow;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.office.SpreadsheetReader;
import com.g123.sfems.shared.office.SpreadsheetReader.NamedSheet;
import com.g123.sfems.shared.office.XlsxWriter;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Nhập dữ liệu đầu vào của một trường qua vùng chờ.
 *
 * <p>Mỗi dòng của tệp thành một dòng chờ giữ nguyên chữ người dùng gõ. Người nhập xem lỗi, sửa ô, bỏ dòng trên lưới (mỗi lần
 * sửa kiểm lại cả lô) rồi mới ghi. Ghi tất cả hoặc không gì, theo thứ tự {@link OnboardingSheet}, qua đúng service tạo của
 * từng loại dữ liệu. Ghi xong vẫn hoàn tác được cả lô khi dữ liệu chưa được nghiệp vụ nào dùng tới.
 */
@Service
public class OnboardingService {

    public static final String DRAFT = "DRAFT";
    public static final String COMMITTED = "COMMITTED";
    /** Số giờ được hoàn tác sau khi ghi. Giao diện có hằng số cùng tên. */
    public static final int UNDO_HOURS = 24;

    public record SheetCount(String sheet, String title, int total, int ok, int warning, int error, int exists,
            int skipped) {
    }

    /**
     * Một lô. {@code kind} là {@code school_data} (dữ liệu đầu vào của {@code school}) hoặc danh mục dùng chung ({@code schools},
     * {@code wards}). Lô danh mục có {@code school} rỗng và {@code preview} là kết quả kiểm tra cả lô.
     */
    public record Batch(long id, String kind, String kindTitle, IdName school, String fileName, String status,
            String createdAt, String createdBy, String committedAt, String committedBy, List<SheetCount> sheets,
            int errors, Map<String, Integer> created, Map<String, Object> preview, String createdByRole) {
    }

    /** Một trang danh sách lô. {@code total} là số lô khớp bộ lọc. */
    public record BatchPage(List<Batch> rows, long total) {
    }

    private static final int MAX_PAGE = 100;

    public record IdName(Long id, String name) {
    }

    public record StagedRow(long id, int rowNo, Map<String, String> data, boolean skipped, String status,
            List<Message> messages, Map<String, Object> resolved, String editSource, Map<String, String> editedCells) {
    }

    /** Một lần sửa ô, hiện ở tab Lịch sử. */
    public record Edit(long id, String sheet, int rowNo, Long rowId, String field, String oldValue, String newValue,
            String source, String editedAt, String editedBy) {
    }

    public record SheetInfo(String key, String title, List<OnboardingSheet.Column> columns) {
    }

    private static final TypeReference<Map<String, String>> DATA = new TypeReference<>() {
    };
    private static final TypeReference<List<Message>> MESSAGES = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, Object>> RESOLVED = new TypeReference<>() {
    };

    private final JdbcTemplate jdbc;

    @PersistenceContext
    private EntityManager entityManager;

    /** Tiến độ lượt ghi đang chạy: bước hiện tại, số bản ghi đã ghi và tổng số. */
    public record Progress(String step, int done, int total) {
    }

    /** Tiến độ theo id lô. Chỉ giữ trong bộ nhớ, ghi xong hoặc lỗi thì gỡ. */
    private final Map<Long, Progress> progress = new ConcurrentHashMap<>();

    /** Cứ ghi được từng này bản ghi thì báo tiến độ, hoặc xả bộ đệm Hibernate, một lần. */
    private static final int PROGRESS_EVERY = 25;
    private static final int CLEAR_EVERY = 200;
    private final ObjectMapper mapper;
    private final OnboardingValidator validator;
    private final VisibleSchools visibleSchools;
    private final RowLevelPrincipalResolver principals;
    private final CampusService campuses;
    private final StaffService staff;
    private final SubjectTeamService teams;
    private final BuildingService buildings;
    private final RoomService rooms;
    private final SchoolClassService classes;
    private final EquipmentService equipment;
    private final EquipmentCatalogService catalogs;
    private final CatalogImports catalogImports;
    private final StudentService students;
    private final OnboardingTemplate template;

    public OnboardingService(JdbcTemplate jdbc, ObjectMapper mapper, OnboardingValidator validator,
            VisibleSchools visibleSchools, RowLevelPrincipalResolver principals, CampusService campuses,
            StaffService staff, SubjectTeamService teams, BuildingService buildings, RoomService rooms,
            SchoolClassService classes, StudentService students, EquipmentService equipment,
            EquipmentCatalogService catalogs, CatalogImports catalogImports, OnboardingTemplate template) {
        this.template = template;
        this.catalogImports = catalogImports;
        this.students = students;
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.validator = validator;
        this.visibleSchools = visibleSchools;
        this.principals = principals;
        this.campuses = campuses;
        this.staff = staff;
        this.teams = teams;
        this.buildings = buildings;
        this.rooms = rooms;
        this.classes = classes;
        this.equipment = equipment;
        this.catalogs = catalogs;
    }


    public List<SheetInfo> sheets() {
        List<SheetInfo> out = new ArrayList<>(List.of(OnboardingSheet.values()).stream()
                .map(s -> new SheetInfo(s.key(), s.title(), s.columns())).toList());
        out.addAll(catalogImports.sheets());
        return out;
    }

    /**
     * Tệp mẫu điền sẵn của một trường ({@link OnboardingTemplate}). Tài khoản trường lấy trường của mình. Sở và quản trị viên
     * truyền {@code schoolId}, không truyền thì được mẫu chung chỉ có ô chọn.
     */
    public byte[] template(Long schoolId) {
        Long target = schoolId != null ? Long.valueOf(resolveSchool(schoolId))
                : principals.current().map(RowLevelPrincipal::schoolId).orElse(null);
        return template.build(target);
    }

    /** Mẫu trống, không điền sẵn. */
    public byte[] template() {
        List<XlsxWriter.Tab> tabs = new ArrayList<>();
        for (OnboardingSheet s : OnboardingSheet.values()) {
            List<XlsxWriter.Column> columns = s.columns().stream()
                    .map(c -> new XlsxWriter.Column(c.key(), c.label() + (c.required() ? " (*)" : ""), "text"))
                    .toList();
            Map<String, Object> hint = new HashMap<>();
            s.columns().forEach(c -> hint.put(c.key(), c.hint()));
            tabs.add(new XlsxWriter.Tab(s.title(), new XlsxWriter.Sheet("Mẫu nhập: " + s.title(),
                    "Cột có (*) là bắt buộc. Dòng dưới tiêu đề là hướng dẫn, ghi dữ liệu từ dòng kế tiếp.", columns,
                    List.of(hint))));
        }
        return XlsxWriter.writeAll(tabs);
    }

    @Transactional(readOnly = true)
    public BatchPage list(Long schoolId, String kind, int start, int end) {
        List<Map<String, Object>> rows = visibleBatches(schoolId).stream()
                .filter(m -> kind == null || kind.equals(kindKey(m))).toList();
        int from = Math.min(Math.max(start, 0), rows.size());
        int to = Math.min(from + Math.min(Math.max(end - start, 1), MAX_PAGE), rows.size());
        return new BatchPage(rows.subList(from, to).stream().map(m -> summary(((Number) m.get("id")).longValue())).toList(),
                rows.size());
    }

    /** Số lô người xem thấy được theo từng loại dữ liệu, hiện cạnh tên các tab. */
    @Transactional(readOnly = true)
    public Map<String, Long> countByKind() {
        return visibleBatches(null).stream().collect(Collectors.groupingBy(OnboardingService::kindKey, Collectors.counting()));
    }

    private static String kindKey(Map<String, Object> batch) {
        CatalogImports.Kind kind = CatalogImports.kindOf(batch.get("kind"));
        return kind == null ? "school_data" : kind.key();
    }

    /** Các lô người xem thấy được, mới nhất trước. Chỉ lấy id vì tóm tắt một lô tốn ba câu truy vấn. */
    private List<Map<String, Object>> visibleBatches(Long schoolId) {
        Set<Long> visible = visibleSchools.current();
        Set<CatalogImports.Kind> allowed = EnumSet.noneOf(CatalogImports.Kind.class);
        for (CatalogImports.Kind k : CatalogImports.Kind.values()) {
            if (schoolId == null && catalogImports.allowed(k)) {
                allowed.add(k);
            }
        }
        return jdbc.queryForList("SELECT id, school_id, kind FROM data_import_batches ORDER BY created_at DESC, id DESC")
                .stream()
                .filter(m -> {
                    CatalogImports.Kind kind = CatalogImports.kindOf(m.get("kind"));
                    if (kind != null) {
                        return allowed.contains(kind);
                    }
                    long school = ((Number) m.get("school_id")).longValue();
                    return (visible == null || visible.contains(school)) && (schoolId == null || schoolId.equals(school));
                }).toList();
    }

    @Transactional(readOnly = true)
    public Batch get(long id) {
        requireVisible(id);
        return summary(id);
    }

    @Transactional(readOnly = true)
    public List<StagedRow> rows(long id, String sheet) {
        requireVisible(id);
        String sheetName = sheetName(id, sheet);
        if (hiddenSheet(sheetName)) {
            return List.of();
        }
        return jdbc.query("""
                SELECT r.id, r.row_no, r.data::text AS data, r.skipped, r.status, r.messages::text AS messages,
                       r.resolved::text AS resolved,
                       -- Dòng còn ô khác bản gốc hoặc đang bị bỏ qua mới mang nhãn sửa.
                       CASE WHEN ec.cells IS NOT NULL OR r.skipped THEN r.edit_source END AS edit_source,
                       ec.cells::text AS edited_cells
                FROM data_import_rows r
                -- Từng ô đã sửa → cách sửa GẦN NHẤT (tay / sửa nhanh): lưới tô đúng ô đó. Ô sửa rồi trả về đúng giá trị
                -- trong tệp (vd. gõ rồi xoá hết) thì không còn là ô đã sửa — so với giá trị trước lần sửa ĐẦU TIÊN.
                LEFT JOIN LATERAL (
                    SELECT jsonb_object_agg(x.field, x.source) AS cells FROM (
                        SELECT DISTINCT ON (e.field) e.field, e.source,
                               (SELECT f.old_value FROM data_import_edits f WHERE f.row_id = r.id AND f.field = e.field
                                ORDER BY f.edited_at, f.id LIMIT 1) AS original
                        FROM data_import_edits e
                        WHERE e.row_id = r.id AND e.field <> '_skip'
                        ORDER BY e.field, e.edited_at DESC, e.id DESC) x
                    WHERE COALESCE(x.original, '') <> COALESCE(r.data ->> x.field, '')) ec ON TRUE
                WHERE r.batch_id = ? AND r.sheet = ? ORDER BY r.row_no, r.id
                """, (rs, i) -> new StagedRow(rs.getLong("id"), rs.getInt("row_no"),
                mapper.readValue(rs.getString("data"), DATA), rs.getBoolean("skipped"), rs.getString("status"),
                mapper.readValue(rs.getString("messages"), MESSAGES),
                mapper.readValue(rs.getString("resolved"), RESOLVED), rs.getString("edit_source"),
                rs.getString("edited_cells") == null ? Map.of() : mapper.readValue(rs.getString("edited_cells"), DATA)),
                id, sheetName);
    }

    /** Lịch sử sửa ô của lô, mới nhất trước. */
    @Transactional(readOnly = true)
    public List<Edit> edits(long id) {
        requireVisible(id);
        return jdbc.query("""
                SELECT e.id, e.sheet, e.row_no, e.row_id, e.field, e.old_value, e.new_value, e.source,
                       to_char(e.edited_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'DD/MM/YYYY HH24:MI:SS') AS edited_at,
                       u.full_name AS edited_by
                FROM data_import_edits e LEFT JOIN users u ON u.id = e.edited_by_id
                WHERE e.batch_id = ? AND (? OR e.sheet <> ?) ORDER BY e.edited_at DESC, e.id DESC LIMIT 2000
                """, (rs, i) -> new Edit(rs.getLong("id"), rs.getString("sheet"), rs.getInt("row_no"),
                rs.getObject("row_id") == null ? null : rs.getLong("row_id"), rs.getString("field"),
                rs.getString("old_value"), rs.getString("new_value"), rs.getString("source"),
                rs.getString("edited_at"), rs.getString("edited_by")), id, mayReadStudents(),
                OnboardingSheet.STUDENT.name());
    }

    /** Quyền xem danh sách học sinh, chỉ vai trò của trường có. Thiếu thì trang Học sinh của lô bị ẩn. */
    private static boolean mayReadStudents() {
        return CurrentUser.has("students:read");
    }

    /** Ẩn trang Học sinh với người không có quyền xem học sinh, để dữ liệu cá nhân không lộ qua vùng chờ. */
    private static boolean hiddenSheet(String sheetName) {
        return OnboardingSheet.STUDENT.name().equals(sheetName) && !mayReadStudents();
    }

    /**
     * Giá trị chọn được cho từng ô của lô, theo trang rồi theo cột: danh mục chung, giá trị cố định và mã tham chiếu (mã đã có ở
     * trường cộng mã đang khai trong lô).
     */
    @Transactional(readOnly = true)
    public Map<String, Map<String, List<String>>> choices(long id) {
        requireVisible(id);
        CatalogImports.Kind kind = kindOf(id);
        if (kind != null) {
            return catalogImports.choices(kind);
        }
        long schoolId = ((Number) batchRow(id).get("school_id")).longValue();
        List<String> staff = codesOf(id, schoolId, "staff", OnboardingSheet.STAFF);
        List<String> rooms = codesOf(id, schoolId, "rooms", OnboardingSheet.ROOM);
        List<String> subjects = jdbc.queryForList("SELECT name FROM subjects WHERE active ORDER BY name", String.class);
        List<String> facility = List.of("Tốt", "Bình thường", "Cần sửa chữa", "Xuống cấp", "Hư hỏng nặng");
        Map<String, Map<String, List<String>>> out = new LinkedHashMap<>();
        out.put(OnboardingSheet.CAMPUS.key(), Map.of("primary", List.of("Có", "Không")));
        out.put(OnboardingSheet.STAFF.key(), Map.of(
                "type", List.of("Giáo viên", "Cán bộ"),
                "position", Arrays.stream(StaffPosition.values()).map(StaffPosition::label).toList(),
                "mainSubject", subjects));
        out.put(OnboardingSheet.BUILDING.key(), Map.of(
                "campus", codesOf(id, schoolId, "campuses", OnboardingSheet.CAMPUS),
                "condition", facility, "manager", staff));
        out.put(OnboardingSheet.ROOM.key(), Map.of(
                "building", codesOf(id, schoolId, "buildings", OnboardingSheet.BUILDING),
                "roomType", jdbc.queryForList("SELECT name FROM room_types WHERE active AND (school_id IS NULL OR school_id = ?)"
                        + " ORDER BY sort_order, name", String.class, schoolId),
                "subject", subjects, "condition", facility,
                "structure", List.of("Kiên cố", "Bán kiên cố", "Tạm", "Nhờ, mượn, thuê"),
                "usage", List.of("Đang sử dụng", "Bỏ trống", "Đang sửa chữa", "Ngừng sử dụng"),
                "manager", staff));
        out.put(OnboardingSheet.CLASS.key(), Map.of(
                "grade", jdbc.queryForList("SELECT name FROM grades WHERE active ORDER BY sort_order, name", String.class),
                // Lấy cặp năm "2026-2027" từ tên, không lấy mã "NH006", vì tệp của trường ghi cặp năm.
                "year", jdbc.query("SELECT code, name FROM school_years WHERE active ORDER BY start_date DESC NULLS LAST, code DESC",
                        (rs, i) -> OnboardingValidator.schoolYearLabel(rs.getString("code"), rs.getString("name"))),
                "teacher", staff, "room", rooms));
        out.put(OnboardingSheet.STUDENT.key(), Map.of(
                "class", codesOf(id, schoolId, "school_classes", OnboardingSheet.CLASS),
                "gender", List.of("Nam", "Nữ")));
        List<String> funding = new ArrayList<>(Arrays.stream(FundingSource.values())
                .filter(FundingSource::selectable).map(FundingSource::label).toList());
        funding.add(FundingSource.UNDETERMINED.label());
        Map<String, List<String>> equipment = Map.of(
                "unit", jdbc.queryForList("SELECT name FROM units WHERE active ORDER BY name", String.class),
                "tracking", List.of("Từng cái", "Theo lô"),
                "room", rooms, "manager", staff,
                "origin", Arrays.stream(OriginRule.values()).map(OriginRule::label).toList(),
                "funding", funding,
                "condition", List.of("Tốt", "Khá", "Trung bình", "Kém", "Hỏng", "Không sử dụng"));
        out.put(OnboardingSheet.EQUIPMENT.key(), equipment);
        Map<String, List<String>> outside = new LinkedHashMap<>(equipment);
        outside.put("subject", subjects);
        out.put(OnboardingSheet.EQUIPMENT_OUTSIDE.key(), outside);
        return out;
    }

    /** Mã của một loại đối tượng: đã có ở trường cộng mã đang khai trong lô, không kể dòng bỏ qua. */
    private List<String> codesOf(long batchId, long schoolId, String table, OnboardingSheet sheet) {
        Set<String> out = new TreeSet<>(jdbc.queryForList(
                "SELECT code FROM " + table + " WHERE school_id = ? AND code IS NOT NULL", String.class, schoolId));
        rows(batchId, sheet.key()).forEach(r -> {
            String code = r.data().get("code");
            if (code != null && !code.isBlank() && !r.skipped()) {
                out.add(code.trim());
            }
        });
        return List.copyOf(out);
    }

    /** Dữ liệu đã chuẩn hoá của lô theo khuôn tệp mẫu, không kể dòng bỏ qua. Tải lên lại được như một tệp mới. */
    @Transactional(readOnly = true)
    public byte[] cleanExport(long id) {
        requireVisible(id);
        if (kindOf(id) != null) {
            return catalogImports.export(id, kindOf(id), false);
        }
        List<XlsxWriter.Tab> tabs = new ArrayList<>();
        for (OnboardingSheet s : OnboardingSheet.values()) {
            // `rows` trả rỗng cho trang người xem không được thấy, nên trang đó không có trong tệp.
            List<Map<String, Object>> data = rows(id, s.key()).stream().filter(r -> !r.skipped())
                    .map(r -> (Map<String, Object>) new HashMap<String, Object>(r.data())).toList();
            if (data.isEmpty()) {
                continue;
            }
            List<XlsxWriter.Column> columns = s.columns().stream()
                    .map(c -> new XlsxWriter.Column(c.key(), c.label() + (c.required() ? " (*)" : ""), "text"))
                    .toList();
            tabs.add(new XlsxWriter.Tab(s.title(), new XlsxWriter.Sheet("Dữ liệu đã chuẩn hoá: " + s.title(),
                    "Cột có (*) là bắt buộc. Tải lên lại được ở Nhập dữ liệu đầu vào.", columns, data)));
        }
        if (tabs.isEmpty()) {
            throw new FieldValidationException("file", "Lô không có dòng dữ liệu nào");
        }
        return XlsxWriter.writeAll(tabs);
    }

    /** Tệp Excel của lô: dữ liệu đang có trong vùng chờ, kèm kết quả kiểm tra và lỗi, cảnh báo của từng dòng. */
    @Transactional(readOnly = true)
    public byte[] errorReport(long id) {
        requireVisible(id);
        if (kindOf(id) != null) {
            return catalogImports.export(id, kindOf(id), true);
        }
        List<XlsxWriter.Tab> tabs = new ArrayList<>();
        for (OnboardingSheet s : OnboardingSheet.values()) {
            List<StagedRow> rows = rows(id, s.key());
            if (rows.isEmpty()) {
                continue;
            }
            List<XlsxWriter.Column> columns = new ArrayList<>();
            columns.add(new XlsxWriter.Column("_row", "Dòng", "text"));
            columns.add(new XlsxWriter.Column("_status", "Kết quả kiểm tra", "text"));
            columns.add(new XlsxWriter.Column("_messages", "Lỗi / cảnh báo", "text"));
            s.columns().forEach(c -> columns.add(new XlsxWriter.Column(c.key(), c.label(), "text")));
            List<Map<String, Object>> data = new ArrayList<>();
            for (StagedRow r : rows) {
                Map<String, Object> m = new HashMap<>(r.data());
                m.put("_row", String.valueOf(r.rowNo()));
                m.put("_status", statusLabel(r.status()));
                m.put("_messages", String.join("; ", r.messages().stream()
                        .map(x -> ("error".equals(x.level()) ? "Lỗi: " : "Lưu ý: ") + x.text()).toList()));
                data.add(m);
            }
            tabs.add(new XlsxWriter.Tab(s.title(), new XlsxWriter.Sheet("Kết quả kiểm tra: " + s.title(),
                    "Sửa ngay trên hệ thống, hoặc sửa tệp gốc rồi tải lên lại.", columns, data)));
        }
        if (tabs.isEmpty()) {
            throw new FieldValidationException("file", "Lô không có dòng dữ liệu nào");
        }
        return XlsxWriter.writeAll(tabs);
    }


    /** Câu báo khi ghi lô mà trường đã chốt số dư đầu kỳ, dòng Thiết bị bị bỏ qua. */
    static final String EQUIPMENT_LOCKED_COMMIT = "Trường đã chốt số dư đầu kỳ — trang Thiết bị không còn nhận: %d dòng"
            + " Thiết bị của lô đã được bỏ qua, không vào sổ. Thiết bị mới lập phiếu ghi tăng. Bấm Cập nhật lần nữa để ghi phần còn lại";

    /** Câu báo khi tệp chỉ có trang Thiết bị mà trường đã khoá khai thiết bị ban đầu. */
    static final String EQUIPMENT_LOCKED_FILE = "Trường đã khoá khai thiết bị ban đầu — trang Thiết bị không nhận nữa, "
            + "tệp không còn trang nào khác. Thiết bị mới lập phiếu ghi tăng";

    /** Câu báo khi tệp chỉ có trang Học sinh mà người tải không phải tài khoản của trường. */
    static final String STUDENTS_ONLY_FILE = "Danh sách học sinh chỉ tài khoản của trường nhập được — tệp không còn trang "
            + "nào khác";

    /** Câu báo khi ghi một lô chưa có dòng nào. */
    static final String EMPTY_BATCH = "Lô chưa có dòng dữ liệu nào — thêm dòng trên lưới (hoặc tải tệp đã điền) rồi cập nhật";

    @Transactional
    public Batch upload(Long requestedSchool, String filename, byte[] content) {
        long schoolId = resolveSchool(requestedSchool);
        List<NamedSheet> sheets = SpreadsheetReader.readAll(filename, content);
        // Tệp mẫu của hệ thống có trang ẩn chứa danh sách ô chọn. Dòng điền sẵn mà chưa ghi gì thêm thì bỏ.
        boolean template = sheets.stream().anyMatch(s -> TEMPLATE_MARK.equals(s.name()));
        Map<OnboardingSheet, List<Map.Entry<Integer, Map<String, String>>>> found = new LinkedHashMap<>();
        for (NamedSheet sheet : sheets) {
            if (TEMPLATE_MARK.equals(sheet.name())) {
                continue;
            }
            Detected d = detect(sheet.rows(), template);
            if (d == null) {
                continue;
            }
            if (found.containsKey(d.sheet())) {
                throw new FieldValidationException("file", "Tệp có hai trang " + d.sheet().title()
                        + " (\"" + sheet.name() + "\") — gộp lại thành một trang");
            }
            found.put(d.sheet(), d.sheet() == OnboardingSheet.ROOM ? fromHcmTemplate(d.rows()) : d.rows());
        }
        // Trường đã khoá khai thiết bị ban đầu thì bỏ trang Thiết bị, thiết bị mới vào sổ qua phiếu ghi tăng.
        // Tệp chỉ có trang Thiết bị thì báo lỗi luôn.
        boolean hadEquipment = found.containsKey(OnboardingSheet.EQUIPMENT) || found.containsKey(OnboardingSheet.EQUIPMENT_OUTSIDE);
        if (equipmentLocked(schoolId)) {
            found.remove(OnboardingSheet.EQUIPMENT);
            found.remove(OnboardingSheet.EQUIPMENT_OUTSIDE);
        }
        if (equipmentLocked(schoolId) && hadEquipment && found.isEmpty()) {
            throw new FieldValidationException("file", EQUIPMENT_LOCKED_FILE);
        }
        // Danh sách học sinh chỉ tài khoản của trường nhập được. Người khác tải lên thì bỏ trang này để họ tên học sinh
        // không vào vùng chờ.
        if (!CurrentUser.has(OnboardingValidator.STUDENTS_WRITE) && found.remove(OnboardingSheet.STUDENT) != null
                && found.isEmpty()) {
            throw new FieldValidationException("file", STUDENTS_ONLY_FILE);
        }
        if (found.isEmpty()) {
            throw new FieldValidationException("file", "Không nhận ra trang nào — dòng tiêu đề phải có đủ các cột "
                    + "bắt buộc của mẫu (tải tệp mẫu để xem)");
        }
        Long userId = CurrentUser.id().orElse(null);
        Long batchId = jdbc.queryForObject("""
                INSERT INTO data_import_batches (school_id, file_name, created_by_id, created_at)
                VALUES (?, ?, ?, now()) RETURNING id
                """, Long.class, schoolId, uniqueFileName(schoolId, filename), userId);
        List<Object[]> inserts = new ArrayList<>();
        found.forEach((s, rows) -> rows.forEach(r -> inserts.add(
                new Object[] {batchId, s.name(), r.getKey(), mapper.writeValueAsString(r.getValue())})));
        jdbc.batchUpdate("INSERT INTO data_import_rows (batch_id, sheet, row_no, data) VALUES (?, ?, ?, ?::jsonb)",
                inserts);
        revalidate(batchId);
        return summary(batchId);
    }

    /** Sửa một dòng chờ: ô gửi lên đè ô cũ, chuỗi rỗng là xoá ô. {@code skipped} để bỏ hoặc dùng lại dòng. */
    @Transactional
    public Batch updateRow(long id, long rowId, Map<String, String> data, Boolean skipped) {
        requireDraft(id);
        applyEdit(id, rowId, data, skipped, "manual");
        touch(id);
        revalidate(id);
        return summary(id);
    }

    /**
     * Một dòng trong lần sửa nhiều dòng. {@code source} được ghi vào lịch sử: để trống hoặc {@code manual} là sửa tay,
     * {@code rule} là sửa nhanh theo luật.
     */
    public record RowEdit(long rowId, Map<String, String> data, Boolean skipped,
            @Size(max = 40, message = "Nguồn sửa không hợp lệ") String source) {
    }

    /** Số dòng tối đa một lần sửa hoặc xoá trên lưới. */
    public static final int MAX_EDITS = 5000;

    @Transactional
    public Batch updateRows(long id, List<RowEdit> edits) {
        requireDraft(id);
        if (edits == null || edits.isEmpty()) {
            return summary(id);
        }
        if (edits.size() > MAX_EDITS) {
            throw new FieldValidationException("edits", "Mỗi lần sửa tối đa " + MAX_EDITS + " dòng");
        }
        for (RowEdit e : edits) {
            applyEdit(id, e.rowId(), e.data(), e.skipped(), e.source());
        }
        touch(id);
        revalidate(id);
        return summary(id);
    }

    private void applyEdit(long id, long rowId, Map<String, String> data, Boolean skipped, String source) {
        String src = "rule".equals(source) ? source : "manual";
        record Current(Map<String, String> data, boolean skipped, String sheet, int rowNo) {
        }
        Current cur = jdbc.query(
                "SELECT data::text, skipped, sheet, row_no FROM data_import_rows WHERE id = ? AND batch_id = ?",
                rs -> rs.next() ? new Current(mapper.readValue(rs.getString(1), DATA), rs.getBoolean(2),
                        rs.getString(3), rs.getInt(4)) : null, rowId, id);
        if (cur == null) {
            throw new ResourceNotFoundException("DataImportRow", rowId);
        }
        Map<String, String> current = cur.data();
        Long user = CurrentUser.id().orElse(null);
        boolean changed = false;
        if (data != null) {
            for (Map.Entry<String, String> e : data.entrySet()) {
                String k = e.getKey();
                String v = e.getValue() == null || e.getValue().isBlank() ? null : e.getValue().trim();
                String old = current.get(k);
                if (Objects.equals(old, v)) {
                    continue;
                }
                if (v == null) {
                    current.remove(k);
                } else {
                    current.put(k, v);
                }
                changed = true;
                logEdit(id, rowId, cur.sheet(), cur.rowNo(), k, old, v, src, user);
            }
        }
        if (skipped != null && skipped != cur.skipped()) {
            changed = true;
            logEdit(id, rowId, cur.sheet(), cur.rowNo(), "_skip", cur.skipped() ? "bỏ" : "dùng",
                    skipped ? "bỏ" : "dùng", src, user);
        }
        jdbc.update("UPDATE data_import_rows SET data = ?::jsonb, skipped = COALESCE(?, skipped),"
                + " edit_source = CASE WHEN ? THEN ? ELSE edit_source END WHERE id = ?",
                mapper.writeValueAsString(current), skipped, changed, src, rowId);
    }

    private void logEdit(long batchId, long rowId, String sheet, int rowNo, String field, String oldValue,
            String newValue, String source, Long user) {
        jdbc.update("INSERT INTO data_import_edits (batch_id, row_id, sheet, row_no, field, old_value, new_value,"
                + " source, edited_by_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                batchId, rowId, sheet, rowNo, field, oldValue, newValue, source, user);
    }

    /**
     * Xoá hẳn các dòng khỏi lô, khác với {@code skipped} là dòng vẫn còn và dùng lại được. Kiểm lại cả lô, dòng khác đang trỏ tới
     * mã vừa xoá sẽ báo lỗi.
     */
    @Transactional
    public Batch deleteRows(long id, List<Long> rowIds) {
        requireDraft(id);
        if (rowIds == null || rowIds.isEmpty()) {
            return summary(id);
        }
        if (rowIds.size() > MAX_EDITS) {
            throw new FieldValidationException("rowIds", "Mỗi lần xoá tối đa " + MAX_EDITS + " dòng");
        }
        jdbc.update("DELETE FROM data_import_rows WHERE batch_id = ? AND id = ANY (?)", id, rowIds.toArray(Long[]::new));
        touch(id);
        revalidate(id);
        return summary(id);
    }

    /** Thêm một dòng ngay trên lưới. Từng ô được ghi vào lịch sử như một lần sửa. */
    @Transactional
    public Batch addRow(long id, String sheet, Map<String, String> data, String source) {
        requireDraft(id);
        String sheetName = sheetName(id, sheet);
        if (OnboardingSheet.valueOf(sheetName).equipment() && equipmentLocked(schoolOfBatch(id))) {
            throw new FieldValidationException("sheet", "Trường đã khoá khai thiết bị ban đầu — không thêm dòng Thiết bị."
                    + " Thiết bị mới lập phiếu ghi tăng");
        }
        if (OnboardingSheet.STUDENT.name().equals(sheetName) && !CurrentUser.has(OnboardingValidator.STUDENTS_WRITE)) {
            throw new FieldValidationException("sheet", "Danh sách học sinh chỉ tài khoản của trường nhập được");
        }
        Integer next = jdbc.queryForObject(
                "SELECT COALESCE(MAX(row_no), 0) + 1 FROM data_import_rows WHERE batch_id = ? AND sheet = ?",
                Integer.class, id, sheetName);
        Map<String, String> clean = new LinkedHashMap<>();
        if (data != null) {
            data.forEach((k, v) -> {
                if (v != null && !v.isBlank()) {
                    clean.put(k, v.trim());
                }
            });
        }
        Long rowId = jdbc.queryForObject("INSERT INTO data_import_rows (batch_id, sheet, row_no, data)"
                + " VALUES (?, ?, ?, ?::jsonb) RETURNING id", Long.class, id, sheetName, next, mapper.writeValueAsString(clean));
        String src = "rule".equals(source) ? source : "manual";
        Long user = CurrentUser.id().orElse(null);
        clean.forEach((k, v) -> logEdit(id, rowId, sheetName, next, k, null, v, src, user));
        touch(id);
        revalidate(id);
        return summary(id);
    }

    @Transactional
    public Batch recheck(long id) {
        requireDraft(id);
        revalidate(id);
        return summary(id);
    }

    @Transactional
    public void delete(long id) {
        requireDraft(id);
        jdbc.update("DELETE FROM data_import_batches WHERE id = ?", id);
    }


    /**
     * Còn dòng lỗi lúc bấm ghi. Ném trước khi ghi và không rollback, để kết quả kiểm tra vừa chạy được giữ lại trên các dòng chờ.
     */
    static final class RowsInError extends FieldValidationException {
        RowsInError(String message) {
            super("file", message);
        }
    }

    /** Tiến độ lượt ghi đang chạy của lô, {@code null} khi không có lượt nào. */
    public Progress progress(long id) {
        requireVisible(id);
        return progress.get(id);
    }

    /** Ghi cả lô vào sổ của trường. Còn dòng lỗi thì không ghi gì. */
    @Transactional(noRollbackFor = RowsInError.class)
    public Batch commit(long id) {
        // Khoá lô trước khi kiểm trạng thái nháp. Kiểm trước thì bấm "Ghi" hai lần sẽ ghi lô hai lần, thiết bị bị nhân đôi.
        lockBatch(id);
        // Lô phải có dòng mới được ghi. Lô danh mục rỗng mà bật "ngừng mục không có trong tệp" sẽ ngừng cả danh mục.
        Boolean hasRows = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM data_import_rows WHERE batch_id = ? AND NOT skipped)", Boolean.class, id);
        if (!Boolean.TRUE.equals(hasRows)) {
            throw new FieldValidationException("file", EMPTY_BATCH);
        }
        CatalogImports.Kind kind = kindOf(id);
        if (kind != null) {
            requireDraft(id);
            catalogImports.commit(id, kind);
            return summary(id);
        }
        long schoolId = requireDraft(id);
        List<Staged> staged = staged(id);
        // Đã chốt số dư đầu kỳ thì dòng Thiết bị của lô tải trước đó bị bỏ qua và báo rõ.
        if (equipmentLocked(schoolId)) {
            long dropped = staged.stream().filter(r -> r.sheet().equipment() && !r.skipped()).count();
            if (dropped > 0) {
                jdbc.update("UPDATE data_import_rows SET skipped = TRUE WHERE batch_id = ? AND sheet IN (?, ?)", id,
                        OnboardingSheet.EQUIPMENT.name(), OnboardingSheet.EQUIPMENT_OUTSIDE.name());
                throw new RowsInError(EQUIPMENT_LOCKED_COMMIT.formatted(dropped));
            }
        }
        Map<Long, Result> results = validator.validate(schoolId, staged);
        persist(results);
        long errors = results.values().stream().filter(r -> OnboardingValidator.ERROR.equals(r.status())).count();
        if (errors > 0) {
            throw new RowsInError("Kiểm lại trước khi ghi thì thấy còn " + errors
                    + " dòng lỗi (đã đánh dấu đỏ trên bảng). Sửa hết rồi bấm Cập nhật lại. Chưa dòng nào được ghi");
        }
        // Tổng số bản ghi sẽ tạo: mỗi dòng một bản ghi, dòng thiết bị quản lý từng cái thì bằng số cái.
        int total = 0;
        for (Staged row : staged) {
            Result r = results.get(row.id());
            if (OnboardingValidator.OK.equals(r.status()) || OnboardingValidator.WARNING.equals(r.status())) {
                total += r.payload() instanceof EquipmentRow e ? e.copies() : 1;
            }
        }
        Writer w = new Writer(id, schoolId, total);
        try {
            for (OnboardingSheet s : OnboardingSheet.values()) {
                w.step = "Đang ghi " + s.title().toLowerCase(java.util.Locale.ROOT);
                for (Staged row : staged) {
                    if (row.sheet() != s) {
                        continue;
                    }
                    Result r = results.get(row.id());
                    if (!OnboardingValidator.OK.equals(r.status()) && !OnboardingValidator.WARNING.equals(r.status())) {
                        continue;
                    }
                    try {
                        w.write(s, r.payload());
                    } catch (RuntimeException e) {
                        throw new FieldValidationException("file", "Trang " + s.title() + ", dòng " + row.rowNo() + ": "
                                + e.getMessage() + " — chưa dòng nào được ghi");
                    }
                    if (!(r.payload() instanceof EquipmentRow)) {
                        w.tick();
                    }
                }
                if (s == OnboardingSheet.STAFF) {
                    w.teams();
                }
                if (s == OnboardingSheet.STUDENT) {
                    // Đếm lại sĩ số một lần sau cả trang, không đếm sau từng học sinh.
                    entityManager.flush();
                    students.recount(w.studentClasses, false);
                }
            }
        } finally {
            progress.remove(id);
        }
        if (!w.priorCounts.isEmpty()) {
            // Lô dữ liệu trường không dùng cột `preview` (của lô danh mục) nên lưu ở đó sĩ số nhập tay của các lớp
            // vừa có danh sách học sinh, để hoàn tác.
            Map<String, Object> prior = new HashMap<>();
            w.priorCounts.forEach((k, v) -> prior.put(String.valueOf(k), v));
            jdbc.update("UPDATE data_import_batches SET preview = ?::jsonb WHERE id = ?",
                    mapper.writeValueAsString(Map.of(PRIOR_COUNTS, prior)), id);
        }
        Integer history = w.equipmentIds.isEmpty() ? 0 : jdbc.queryForObject(
                "SELECT COUNT(*) FROM equipment_history WHERE equipment_id = ANY (?)", Integer.class,
                (Object) w.equipmentIds.toArray(Long[]::new));
        jdbc.update("""
                UPDATE data_import_batches SET status = ?, committed_at = now(), committed_by_id = ?, history_count = ?,
                       updated_at = now() WHERE id = ?
                """, COMMITTED, CurrentUser.id().orElse(null), history, id);
        return summary(id);
    }

    /**
     * Hoàn tác: xoá mọi thứ lô đã tạo, đưa lô về nháp. Từ chối khi dữ liệu đã được dùng (thiết bị đã vào phiếu, phòng đã có thiết
     * bị khác, cán bộ đã có tài khoản…).
     */
    @Transactional
    public Batch rollback(long id) {
        // Khoá trước khi đọc trạng thái như ở commit, để bấm hoàn tác hai lần không chạy hai lần.
        lockBatch(id);
        Map<String, Object> batch = batchRow(id);
        requireVisible(id);
        CatalogImports.Kind catalogKind = kindOf(id);
        if (catalogKind != null) {
            catalogImports.rollback(id, catalogKind);
            return summary(id);
        }
        if (!COMMITTED.equals(batch.get("status"))) {
            throw new ConflictException("Lô này chưa ghi vào hệ thống");
        }
        Boolean expired = jdbc.queryForObject("SELECT committed_at < now() - make_interval(hours => ?) "
                + "FROM data_import_batches WHERE id = ?", Boolean.class, UNDO_HOURS, id);
        if (Boolean.TRUE.equals(expired)) {
            throw new ConflictException("Đã quá %d giờ kể từ lúc ghi — không hoàn tác được; sửa từng hồ sơ trên màn tương ứng"
                    .formatted(UNDO_HOURS));
        }
        Map<String, List<Long>> created = new HashMap<>();
        jdbc.query("SELECT resource, record_id FROM data_import_records WHERE batch_id = ?", rs -> {
            created.computeIfAbsent(rs.getString("resource"), k -> new ArrayList<>()).add(rs.getLong("record_id"));
        }, id);
        Long[] equipmentIds = ids(created, "equipment");
        // Đã chốt số dư đầu kỳ thì thiết bị chỉ ra khỏi sổ qua kiểm kê, không hoàn tác lô.
        if (equipmentIds.length > 0 && equipmentLocked(((Number) batch.get("school_id")).longValue())) {
            throw new ConflictException("Trường đã chốt số dư đầu kỳ — thiết bị của lô đã vào sổ, không hoàn tác được."
                    + " Thiết bị chỉ ra khỏi sổ qua biên bản kiểm kê");
        }
        Integer historyAtCommit = (Integer) batch.get("history_count");
        if (equipmentIds.length > 0) {
            Integer history = jdbc.queryForObject("SELECT COUNT(*) FROM equipment_history WHERE equipment_id = ANY (?)",
                    Integer.class, (Object) equipmentIds);
            if (historyAtCommit != null && history != null && history > historyAtCommit) {
                throw new ConflictException("Thiết bị của lô đã có thay đổi (cập nhật hồ sơ, kiểm kê…) — "
                        + "không hoàn tác được; sửa từng hồ sơ trên màn Thiết bị");
            }
        }
        Long[] staffIds = ids(created, "staff");
        refuseIf("SELECT EXISTS (SELECT 1 FROM staff WHERE id = ANY (?) AND user_id IS NOT NULL)", staffIds,
                "Cán bộ của lô đã được cấp tài khoản");
        rewindCodeSequences(((Number) batch.get("school_id")).longValue(), equipmentIds);
        try {
            delete("equipment", equipmentIds);
            delete("equipment_catalogs", ids(created, "equipment_catalogs"));
            delete("subject_teams", ids(created, "subject_teams"));
            // Xoá học sinh trước lớp vì có khoá ngoại. Lớp có từ trước mà lô thêm học sinh vào thì đếm lại sĩ số theo học
            // sinh còn lại. Không còn ai thì giữ sĩ số, `restorePriorCounts` trả về số nhập tay.
            Long[] studentIds = ids(created, "students");
            List<Long> studentClasses = studentIds.length == 0 ? List.of() : jdbc.queryForList(
                    "SELECT DISTINCT class_id FROM students WHERE id = ANY (?)", Long.class, (Object) studentIds);
            delete("students", studentIds);
            students.recount(studentClasses, false);
            restorePriorCounts(id);
            delete("school_classes", ids(created, "school_classes"));
            Long[] roomIds = ids(created, "rooms");
            refuseIf("SELECT EXISTS (SELECT 1 FROM equipment WHERE room_id = ANY (?))", roomIds,
                    "Phòng của lô đang có thiết bị khác");
            refuseIf("SELECT EXISTS (SELECT 1 FROM school_classes WHERE room_id = ANY (?))", roomIds,
                    "Phòng của lô đang là phòng học của lớp khác");
            delete("rooms", roomIds);
            delete("buildings", ids(created, "buildings"));
            for (String sql : List.of("SELECT EXISTS (SELECT 1 FROM equipment WHERE manager_id = ANY (?))",
                    "SELECT EXISTS (SELECT 1 FROM rooms WHERE managing_staff_id = ANY (?))",
                    "SELECT EXISTS (SELECT 1 FROM buildings WHERE managing_staff_id = ANY (?))",
                    "SELECT EXISTS (SELECT 1 FROM school_classes WHERE homeroom_teacher_id = ANY (?))",
                    "SELECT EXISTS (SELECT 1 FROM subject_teams WHERE leader_id = ANY (?))")) {
                refuseIf(sql, staffIds, "Cán bộ của lô đang được dùng ở dữ liệu khác (phụ trách phòng, quản lý thiết bị…)");
            }
            delete("staff", staffIds);
            delete("campuses", ids(created, "campuses"));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Dữ liệu của lô đã được dùng ở nơi khác (phiếu, kiểm kê, lịch sử thiết bị…) — "
                    + "không hoàn tác được");
        }
        jdbc.update("DELETE FROM data_import_records WHERE batch_id = ?", id);
        jdbc.update("""
                UPDATE data_import_batches SET status = ?, committed_at = NULL, committed_by_id = NULL,
                       history_count = NULL, preview = NULL, updated_at = now() WHERE id = ?
                """, DRAFT, id);
        revalidate(id);
        return summary(id);
    }

    /** Khoá trong {@code preview} của lô: id lớp và sĩ số nhập tay trước khi lô thêm học sinh. */
    private static final String PRIOR_COUNTS = "priorClassCounts";

    private static final TypeReference<Map<String, Map<String, Integer>>> PRIOR = new TypeReference<>() {
    };

    /** Lớp không còn học sinh nào sau hoàn tác thì trả lại sĩ số nhập tay trước khi ghi lô. */
    private void restorePriorCounts(long id) {
        String text = jdbc.queryForObject("SELECT preview::text FROM data_import_batches WHERE id = ?", String.class, id);
        if (text == null || !text.contains(PRIOR_COUNTS)) {
            return;
        }
        Map<String, Integer> prior = mapper.readValue(text, PRIOR).getOrDefault(PRIOR_COUNTS, Map.of());
        prior.forEach((classId, count) -> jdbc.update("""
                UPDATE school_classes k SET student_count = ?, updated_at = now()
                WHERE k.id = ? AND NOT EXISTS (SELECT 1 FROM students s WHERE s.class_id = k.id)
                """, count, Long.parseLong(classId)));
    }


    /** Một lượt ghi. Giữ mã và id của bản ghi vừa tạo hoặc đã có để trang sau tham chiếu. */
    private final class Writer {
        final long batchId;
        final long schoolId;
        final IdRef school;
        final Map<OnboardingSheet, Map<String, Long>> ids = new HashMap<>();
        final Map<String, List<Long>> teamMembers = new LinkedHashMap<>();
        final Map<String, Long> teamLeaders = new HashMap<>();
        final Map<String, Long> newItems = new HashMap<>();
        final List<Long> equipmentIds = new ArrayList<>();
        /** Khoá "tên lớp (chữ hoa)|id năm học" sang id lớp, gồm lớp đã có và lớp vừa ghi. */
        final Map<String, Long> classIds = new HashMap<>();
        /** Lớp vừa có thêm học sinh, cần đếm lại sĩ số sau trang Học sinh. */
        final Set<Long> studentClasses = new HashSet<>();
        /** Sĩ số nhập tay (có thể trống) của các lớp trước đó chưa có học sinh nào, để hoàn tác trả lại. */
        final Map<Long, Integer> priorCounts = new HashMap<>();
        final int total;
        int done;
        String step = "Đang chuẩn bị";

        Writer(long batchId, long schoolId, int total) {
            this.batchId = batchId;
            this.schoolId = schoolId;
            this.school = new IdRef(schoolId);
            this.total = total;
            progress.put(batchId, new Progress(step, 0, total));
            load(OnboardingSheet.CAMPUS, "campuses");
            load(OnboardingSheet.STAFF, "staff");
            load(OnboardingSheet.BUILDING, "buildings");
            load(OnboardingSheet.ROOM, "rooms");
            jdbc.query("SELECT id, code, school_year_id FROM school_classes WHERE school_id = ?", rs -> {
                classIds.put(OnboardingValidator.upper(rs.getString("code")) + "|" + rs.getLong("school_year_id"),
                        rs.getLong("id"));
            }, schoolId);
        }

        void load(OnboardingSheet s, String table) {
            Map<String, Long> m = ids.computeIfAbsent(s, k -> new HashMap<>());
            jdbc.query("SELECT id, code FROM " + table + " WHERE school_id = ?",
                    rs -> {
                        m.put(OnboardingValidator.upper(rs.getString("code")), rs.getLong("id"));
                    }, schoolId);
        }

        IdRef ref(OnboardingSheet s, String code) {
            if (code == null) {
                return null;
            }
            Long id = ids.get(s).get(OnboardingValidator.upper(code));
            return id == null ? null : new IdRef(id);
        }

        void put(OnboardingSheet s, String code, Long id) {
            ids.get(s).put(OnboardingValidator.upper(code), id);
        }

        /**
         * Đã ghi xong một bản ghi. Định kỳ báo tiến độ và xả bộ đệm Hibernate, vì mỗi truy vấn Hibernate soát lại mọi thực thể đang
         * giữ nên lô vài nghìn thiết bị sẽ chậm dần. Writer chỉ giữ id nên xả không mất gì.
         */
        void tick() {
            done++;
            if (done % PROGRESS_EVERY == 0 || done == total) {
                progress.put(batchId, new Progress(step, done, total));
            }
            if (done % CLEAR_EVERY == 0) {
                entityManager.flush();
                entityManager.clear();
            }
        }

        void record(String resource, Long id) {
            jdbc.update("INSERT INTO data_import_records (batch_id, resource, record_id) VALUES (?, ?, ?)", batchId,
                    resource, id);
        }

        void write(OnboardingSheet s, Object payload) {
            switch (payload) {
                case CampusRow c -> {
                    Long id = campuses.create(new CampusRequest(c.code(), c.name(), null, true, c.note(), school,
                            c.primary(), c.phone(), c.address(), null)).getId();
                    put(s, c.code(), id);
                    record("campuses", id);
                }
                case StaffRow c -> {
                    Long id = staff.create(new StaffRequest(c.code(), c.name(), null, true, c.note(), school, c.type(),
                            c.position(), c.department() != null ? c.department() : c.team(), c.phone(), c.email(),
                            c.subjects().stream().map(IdRef::new).toList(),
                            c.mainSubject() == null ? null : new IdRef(c.mainSubject()), null)).getId();
                    put(s, c.code(), id);
                    record("staff", id);
                    if (c.team() != null && c.type() == StaffType.TEACHER) {
                        teamMembers.computeIfAbsent(c.team(), k -> new ArrayList<>()).add(id);
                        if (c.position() == StaffPosition.TO_TRUONG) {
                            teamLeaders.putIfAbsent(c.team(), id);
                        }
                    }
                }
                case BuildingRow c -> {
                    Long id = buildings.create(new BuildingRequest(c.code(), c.name(), null, true, c.note(), school,
                            ref(OnboardingSheet.CAMPUS, c.campus()), c.floors(), c.year(), c.area(), c.condition(),
                            ref(OnboardingSheet.STAFF, c.manager()), null)).getId();
                    put(s, c.code(), id);
                    record("buildings", id);
                }
                case RoomRow c -> {
                    Long id = rooms.create(new RoomRequest(c.code(), c.name(), null, true, c.note(), school, null,
                            ref(OnboardingSheet.BUILDING, c.building()), new IdRef(c.roomType()),
                            c.subject() == null ? null : new IdRef(c.subject()), null, c.floor(), c.area(), c.capacity(),
                            c.condition(), c.usage(), ref(OnboardingSheet.STAFF, c.manager()), c.unit(), c.structure(), null,
                            null, null, null)).getId();
                    put(s, c.code(), id);
                    record("rooms", id);
                }
                case ClassRow c -> {
                    Long id = classes.create(new SchoolClassRequest(c.code(), c.code(), null, true, c.note(), school,
                            new IdRef(c.grade()), new IdRef(c.year()), ref(OnboardingSheet.STAFF, c.teacher()),
                            ref(OnboardingSheet.ROOM, c.room()), c.students())).getId();
                    record("school_classes", id);
                    classIds.put(OnboardingValidator.upper(c.code()) + "|" + c.year(), id);
                }
                case StudentRow c -> {
                    Long classId = classIds.get(OnboardingValidator.upper(c.classCode()) + "|" + c.year());
                    if (classId == null) {
                        throw new IllegalStateException("Không tìm thấy lớp " + c.classCode());
                    }
                    if (studentClasses.add(classId)) {
                        // Học sinh đầu tiên lô thêm vào lớp chưa có danh sách: giữ sĩ số nhập tay để hoàn tác trả lại.
                        jdbc.query("SELECT student_count FROM school_classes k WHERE k.id = ?"
                                + " AND NOT EXISTS (SELECT 1 FROM students s WHERE s.class_id = k.id)", rs -> {
                            priorCounts.put(classId, (Integer) rs.getObject(1));
                        }, classId);
                    }
                    Long id = students.createUncounted(new StudentRequest(c.code(), c.name(), null, true, c.note(),
                            school, new IdRef(classId), c.birthDate(), c.gender())).getId();
                    record("students", id);
                }
                case EquipmentRow c -> equipment(c);
                default -> throw new IllegalStateException("Dòng không đọc được");
            }
        }

        /** Tạo tổ bộ môn trường chưa có: thành viên là giáo viên ghi tổ đó, tổ trưởng là người mang chức vụ tổ trưởng. */
        void teams() {
            Map<String, Long> existing = new HashMap<>();
            jdbc.query("SELECT id, name FROM subject_teams WHERE school_id = ?", rs -> {
                existing.put(OnboardingValidator.norm(rs.getString("name")), rs.getLong("id"));
            }, schoolId);
            teamMembers.forEach((name, members) -> {
                if (existing.containsKey(OnboardingValidator.norm(name))) {
                    return;
                }
                Long leader = teamLeaders.get(name);
                Long id = teams.create(new SubjectTeamRequest(null, name, null, true, null, school,
                        leader == null ? null : new IdRef(leader), List.of(),
                        members.stream().map(IdRef::new).toList())).getId();
                existing.put(OnboardingValidator.norm(name), id);
                record("subject_teams", id);
            });
        }

        void equipment(EquipmentRow c) {
            Long catalog = c.catalog();
            if (catalog == null) {
                catalog = newItems.computeIfAbsent(c.newItem().key(), k -> createItem(c));
            }
            EquipmentRequest request = new EquipmentRequest(c.legacy(), c.name(), null, true, c.note(), school,
                    new IdRef(catalog), null, null, c.serial(), null, null, null, c.quantity(),
                    c.originSource() == null ? null : new IdRef(c.originSource()), null, c.funding(), null, c.year(),
                    c.receivedDate(), c.receivedDate(), c.originalValue(), null, null,
                    ref(OnboardingSheet.ROOM, c.room()), ref(OnboardingSheet.STAFF, c.manager()),
                    c.condition(), null);
            for (int i = 0; i < c.copies(); i++) {
                Long id = equipment.create(request).getId();
                equipmentIds.add(id);
                record("equipment", id);
                tick();
            }
            if (c.aliasCode() != null) {
                jdbc.update("INSERT INTO equipment_catalog_aliases (alias, catalog_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                        c.aliasCode(), c.catalog());
            }
        }

        /** Tạo thiết bị ngoài danh mục của trường cho dòng không ghép được vào danh mục. */
        Long createItem(EquipmentRow c) {
            NewItem n = c.newItem();
            Long unit = n.unit() != null ? n.unit() : lookup("SELECT id FROM units WHERE name = ? ORDER BY id LIMIT 1", "Cái");
            Long type = lookup("SELECT id FROM equipment_types WHERE code = ?", n.chemical() ? "HC" : "KH");
            AssetCategory category = n.chemical() ? AssetCategory.CHEMICAL
                    : n.bulk() ? AssetCategory.SUPPLY
                    : c.originalValue() != null && c.originalValue().compareTo(new BigDecimal("10000000")) >= 0
                            ? AssetCategory.FIXED_ASSET : AssetCategory.DURABLE_TOOL;
            CatalogOrigin origin = c.origin() == OriginRule.TU_LAM ? CatalogOrigin.SELF_MADE
                    : c.origin() == OriginRule.TANG_TAI_TRO ? CatalogOrigin.DONATED : CatalogOrigin.OUTSIDE_PURCHASE;
            Long id = catalogs.createForSchool(new SchoolItemRequest(n.name(), new IdRef(type),
                    n.subject() == null ? null : new IdRef(n.subject()), null, new IdRef(unit), category,
                    n.bulk() ? TrackingType.BULK : TrackingType.SERIAL, null, origin, null,
                    "Tạo khi nhập dữ liệu đầu vào"), schoolId).getId();
            record("equipment_catalogs", id);
            return id;
        }
    }


    record Detected(OnboardingSheet sheet, List<Map.Entry<Integer, Map<String, String>>> rows) {
    }

    /** Giá trị cột "Hiện trạng" trong mẫu phòng của CSDL ngành TP.HCM. Ở mẫu đó cột này là kết cấu, không phải chất lượng. */
    private static final Set<String> STRUCTURE_VALUES = Set.of("KIEN_CO", "BAN_KIEN_CO", "TAM", "NHO_MUON_THUE");

    /**
     * Trang phòng làm từ mẫu của CSDL ngành TP.HCM: chuyển cột "Hiện trạng" (Kiên cố, Bán kiên cố…) sang cột Kết cấu. Dòng không
     * có mã phòng thì cấp HM + số dòng.
     */
    static List<Map.Entry<Integer, Map<String, String>>> fromHcmTemplate(List<Map.Entry<Integer, Map<String, String>>> rows) {
        List<Map.Entry<Integer, Map<String, String>>> out = new ArrayList<>();
        for (Map.Entry<Integer, Map<String, String>> e : rows) {
            Map<String, String> data = new LinkedHashMap<>(e.getValue());
            String condition = data.get("condition");
            if (condition != null && data.get("structure") == null
                    && STRUCTURE_VALUES.contains(OnboardingValidator.fold(condition).replaceAll("(?:^_)|(?:_$)", ""))) {
                data.put("structure", data.remove("condition"));
            }
            if (data.get("code") == null || data.get("code").isBlank()) {
                data.put("code", "HM%04d".formatted(e.getKey()));
            }
            out.add(Map.entry(e.getKey(), data));
        }
        return out;
    }

    /**
     * Nhận ra trang theo dòng tiêu đề trong 15 dòng đầu. Tiêu đề hai tầng ("Giá trị" ở trên, "Nguyên giá" và "Còn lại" ở dưới) được
     * đọc gộp hai dòng, ưu tiên ô dòng dưới. Bỏ dòng hướng dẫn, dòng tổng cộng, tiêu đề nhóm và phần chữ ký.
     */
    static Detected detect(List<List<String>> rows) {
        return detect(rows, false);
    }

    /** {@code template}: tệp là tệp mẫu điền sẵn của hệ thống ({@link #TEMPLATE_MARK}). */
    static Detected detect(List<List<String>> rows, boolean template) {
        OnboardingSheet best = null;
        int bestStart = -1;
        int bestCount = 0;
        Map<Integer, String> bestKeys = null;
        for (int i = 0; i < Math.min(rows.size(), 15); i++) {
            List<String> top = rows.get(i);
            List<String> below = i + 1 < rows.size() ? rows.get(i + 1) : List.of();
            for (OnboardingSheet s : OnboardingSheet.values()) {
                Map<String, String> byLabel = labels(s);
                Map<Integer, String> one = headerKeys(byLabel, top, List.of());
                Map<Integer, String> two = headerKeys(byLabel, top, below);
                boolean useTwo = two.size() > one.size() && !one.isEmpty();
                Map<Integer, String> keys = useTwo ? two : one;
                boolean complete = keys.size() >= 2 && s.detectColumns().stream()
                        .allMatch(col -> keys.containsValue(col.key()));
                if (complete && keys.size() > bestCount) {
                    best = s;
                    bestStart = useTwo ? i + 2 : i + 1;
                    bestCount = keys.size();
                    bestKeys = keys;
                }
            }
        }
        if (best == null) {
            return null;
        }
        Set<String> hints = new HashSet<>();
        best.columns().forEach(c -> {
            if (!c.hint().isBlank()) {
                hints.add(c.hint());
            }
        });
        // Câu hướng dẫn ngắn của tệp mẫu hiện hành. Tệp mẫu cũ dùng câu ở OnboardingSheet, vẫn nhận.
        String prefix = best.name() + ".";
        OnboardingTemplate.HINTS.forEach((k, v) -> {
            if (k.startsWith(prefix)) {
                hints.add(v);
            }
        });
        // Tệp mẫu điền sẵn: bỏ dòng trường không ghi thêm gì, nếu không cả danh mục in sẵn sẽ thành thiết bị có
        // số lượng trống, tức là 1.
        Set<String> prefilled = template ? prefilledKeys(best) : Set.of();
        List<Map.Entry<Integer, Map<String, String>>> result = new ArrayList<>();
        for (int i = bestStart; i < rows.size(); i++) {
            List<String> cells = rows.get(i);
            Map<String, String> data = new LinkedHashMap<>();
            for (Map.Entry<Integer, String> k : bestKeys.entrySet()) {
                if (SKIPPED.equals(k.getValue())) {
                    continue;
                }
                String v = k.getKey() < cells.size() ? cells.get(k.getKey()) : null;
                if (v != null && !v.isBlank()) {
                    data.put(k.getValue(), v.trim());
                }
            }
            if (data.isEmpty()) {
                continue;
            }
            if (i <= bestStart + 1 && (isHint(data, hints) || isColumnNumbers(data))) {
                continue;
            }
            if (isJunk(cells, data)) {
                continue;
            }
            if (!prefilled.isEmpty() && prefilled.containsAll(data.keySet())) {
                continue;
            }
            result.add(Map.entry(i + 1, data));
        }
        return new Detected(best, result);
    }

    /** Tên trang ẩn chứa danh sách ô chọn của tệp mẫu ({@link OnboardingTemplate}). Có trang này là tệp do hệ thống sinh. */
    static final String TEMPLATE_MARK = "SFEMS - Danh sách";

    /** Các cột hệ thống điền sẵn của một trang. Dòng chỉ có các ô này là dòng trường chưa điền. */
    private static Set<String> prefilledKeys(OnboardingSheet sheet) {
        return sheet == OnboardingSheet.EQUIPMENT ? Set.of("catalog", "name", "unit")
                : sheet == OnboardingSheet.ROOM ? Set.of("roomType") : Set.of();
    }

    /** Khoá của cột được nhận là tiêu đề nhưng không đọc. */
    private static final String SKIPPED = "_skipped";

    /**
     * Tiêu đề hay gặp trong sổ cũ mà hệ thống không lưu vì không tính khấu hao. Vẫn phải nhận ra, nếu không tiêu đề hai tầng bị
     * đọc thành một dòng dữ liệu.
     */
    private static final List<String> SKIPPED_HEADERS = List.of("Giá trị còn lại", "Giá trị còn lại (đ)", "GTCL", "Còn lại",
            "Giá trị còn lại một cái");

    /** Nhãn và các tên khác của mọi cột trong trang, theo khoá so {@link #headerKey}. */
    private static Map<String, String> labels(OnboardingSheet s) {
        Map<String, String> byLabel = new HashMap<>();
        SKIPPED_HEADERS.forEach(h -> byLabel.put(headerKey(h), SKIPPED));
        for (OnboardingSheet.Column c : s.columns()) {
            byLabel.putIfAbsent(headerKey(c.label()), c.key());
            c.aliases().forEach(a -> byLabel.putIfAbsent(headerKey(a), c.key()));
        }
        // Nhãn chính của một cột được ưu tiên hơn tên khác của cột khác khi trùng.
        for (OnboardingSheet.Column c : s.columns()) {
            byLabel.put(headerKey(c.label()), c.key());
        }
        return byLabel;
    }

    /** Các cột nhận ra ở một dòng tiêu đề. Có {@code below} thì xét ô dòng dưới trước. */
    private static Map<Integer, String> headerKeys(Map<String, String> byLabel, List<String> top, List<String> below) {
        Map<Integer, String> keys = new HashMap<>();
        int width = Math.max(top.size(), below.size());
        for (int c = 0; c < width; c++) {
            String key = null;
            if (c < below.size()) {
                key = lookupHeader(byLabel, below.get(c));
            }
            if (key == null && c < top.size()) {
                key = lookupHeader(byLabel, top.get(c));
            }
            if (key != null && !keys.containsValue(key)) {
                keys.put(c, key);
            }
        }
        return keys;
    }

    private static String lookupHeader(Map<String, String> byLabel, String cell) {
        if (cell == null || cell.isBlank() || cell.length() > 80) {
            return null;
        }
        String key = byLabel.get(headerKey(cell));
        return key != null ? key : byLabel.get(headerKey(cell.replaceAll("\\([^)]*\\)", " ")));
    }

    /** Khoá so tiêu đề: bỏ dấu, "(*)", dấu câu và khoảng trắng, nên "Đ.V.T" bằng "ĐVT". */
    static String headerKey(String s) {
        return ImportValues.fold(s.replace("(*)", " ").replace("*", " ")).replace("_", "");
    }

    /** Dòng đánh số cột ngay dưới tiêu đề: (1) (2) (3)… hoặc 1 2 3… */
    private static boolean isColumnNumbers(Map<String, String> data) {
        return data.size() >= 3 && data.values().stream().allMatch(v -> v.matches("\\(?[0-9A-Za-z]{1,2}\\)?"))
                && data.values().stream().filter(v -> v.matches("\\(?\\d{1,2}\\)?")).count() >= 2;
    }

    private static final java.util.regex.Pattern TOTAL =
            java.util.regex.Pattern.compile("^(TONG_CONG(_.{0,30})?|TONG_SO(_CONG)?|TONG|CONG|TONG_GIA_TRI|"
                    + "CONG_(TRANG|NHOM|PHAN|MUC|LOAI|DON)(_.{0,10})?)$");
    /** Đầu dòng chữ ký cuối trang, so bằng lookingAt. */
    private static final java.util.regex.Pattern FOOTER = java.util.regex.Pattern.compile(
            "^(NGUOI_LAP|THU_TRUONG|KE_TOAN|HIEU_TRUONG|XAC_NHAN|KY_|KY$|DA_KY|CHU_TICH|PHU_TRACH_KE_TOAN|"
                    + "CAN_BO_THIET_BI|NGUOI_KIEM|TRUONG_BAN|THU_KHO|DAI_DIEN)");
    private static final java.util.regex.Pattern SECTION =
            java.util.regex.Pattern.compile("^(?:[IVXLC]{1,5}|[A-Z]|PHAN_[A-Z0-9]+|NHOM_[A-Z0-9]+)(?:_.*)?$");

    /**
     * Ô thuộc phần chữ ký cuối trang, {@code folded} đã bỏ dấu. "Ngày … tháng" so bằng startsWith và indexOf thay cho regex để
     * tránh thử lui chậm.
     */
    private static boolean isFooter(String folded) {
        return FOOTER.matcher(folded).lookingAt()
                || folded.startsWith("NGAY_") && folded.indexOf("THANG", "NGAY_".length()) >= 0;
    }

    /** Dòng không phải dữ liệu: tổng cộng, chữ ký cuối trang, tiêu đề nhóm. Dòng thật chỉ có tên thì vẫn giữ. */
    private static boolean isJunk(List<String> cells, Map<String, String> data) {
        List<String> filled = cells.stream().filter(c -> c != null && !c.isBlank()).map(String::trim).toList();
        if (filled.isEmpty()) {
            return true;
        }
        for (String c : filled) {
            String f = ImportValues.fold(c).replaceAll("(?:^_)|(?:_$)", "");
            if (f.length() <= 45 && TOTAL.matcher(f).matches()) {
                return true;
            }
        }
        if (filled.size() <= 3 && filled.stream()
                .allMatch(c -> isFooter(ImportValues.fold(c).replaceAll("^_", ""))
                        || c.matches("\\(.*\\)"))) {
            return true;
        }
        if (filled.size() <= 2 && data.size() <= 2) {
            String first = filled.get(0);
            String f = ImportValues.fold(first).replaceAll("(?:^_)|(?:_$)", "");
            boolean numbered = filled.size() == 2 && first.matches("[IVXLC]{1,5}\\.?|[A-Ha-h][.)]?");
            boolean titled = first.matches("^(?:[IVXLC]{1,5}|[A-H])[.)]\\s+\\S.*") || f.startsWith("PHAN_")
                    || f.startsWith("NHOM_");
            return (numbered || titled) && SECTION.matcher(f).matches();
        }
        return false;
    }

    private static boolean isHint(Map<String, String> data, Set<String> hints) {
        return data.values().stream().anyMatch(v -> hints.contains(v) || v.startsWith("Mã do trường đặt")
                || v.startsWith("Theo trang tính") || v.startsWith("Một trong:"));
    }

    private void revalidate(long id) {
        CatalogImports.Kind kind = kindOf(id);
        if (kind != null) {
            catalogImports.revalidate(id, kind);
            return;
        }
        long schoolId = ((Number) batchRow(id).get("school_id")).longValue();
        persist(validator.validate(schoolId, staged(id)));
    }

    private void persist(Map<Long, Result> results) {
        List<Object[]> updates = new ArrayList<>();
        results.forEach((rowId, r) -> updates.add(new Object[] {r.status(), mapper.writeValueAsString(r.messages()),
                mapper.writeValueAsString(r.resolved()), rowId}));
        jdbc.batchUpdate("UPDATE data_import_rows SET status = ?, messages = ?::jsonb, resolved = ?::jsonb WHERE id = ?",
                updates);
    }

    private List<Staged> staged(long id) {
        return jdbc.query("SELECT id, sheet, row_no, data::text AS data, skipped FROM data_import_rows "
                + "WHERE batch_id = ? ORDER BY row_no, id", (rs, i) -> new Staged(rs.getLong("id"),
                OnboardingSheet.valueOf(rs.getString("sheet")), rs.getInt("row_no"),
                mapper.readValue(rs.getString("data"), DATA), rs.getBoolean("skipped")), id);
    }

    private Batch summary(long id) {
        Map<String, Object> b = batchRow(id);
        Map<String, int[]> counts = new LinkedHashMap<>();
        jdbc.query("SELECT sheet, status, COUNT(*) AS n FROM data_import_rows WHERE batch_id = ? GROUP BY sheet, status",
                rs -> {
                    int[] c = counts.computeIfAbsent(rs.getString("sheet"), k -> new int[6]);
                    int n = rs.getInt("n");
                    c[0] += n;
                    switch (rs.getString("status")) {
                        case OnboardingValidator.OK -> c[1] += n;
                        case OnboardingValidator.WARNING -> c[2] += n;
                        case OnboardingValidator.ERROR -> c[3] += n;
                        case OnboardingValidator.EXISTS -> c[4] += n;
                        default -> c[5] += n;
                    }
                }, id);
        List<SheetCount> sheets = new ArrayList<>();
        int errors = 0;
        CatalogImports.Kind kind = CatalogImports.kindOf(b.get("kind"));
        if (kind != null) {
            int[] c = counts.getOrDefault(kind.name(), new int[6]);
            errors = c[3] + catalogImports.batchErrors(b.get("preview"));
            sheets.add(new SheetCount(kind.key(), kind.title(), c[0], c[1], c[2], c[3], c[4], c[5]));
        } else {
            // Trường đã khoá khai thiết bị ban đầu thì không hiện trang Thiết bị.
            boolean locked = b.get("school_id") != null && equipmentLocked(((Number) b.get("school_id")).longValue());
            for (OnboardingSheet s : OnboardingSheet.values()) {
                if (locked && s.equipment() || hiddenSheet(s.name())) {
                    continue;
                }
                int[] c = counts.getOrDefault(s.name(), new int[6]);
                errors += c[3];
                sheets.add(new SheetCount(s.key(), s.title(), c[0], c[1], c[2], c[3], c[4], c[5]));
            }
        }
        Map<String, Integer> created = new LinkedHashMap<>();
        jdbc.query("SELECT resource, COUNT(*) AS n FROM data_import_records WHERE batch_id = ? GROUP BY resource",
                rs -> {
                    created.put(rs.getString("resource"), rs.getInt("n"));
                }, id);
        IdName school = b.get("school_id") == null ? null
                : new IdName(((Number) b.get("school_id")).longValue(), (String) b.get("school_name"));
        return new Batch(id, kind == null ? "school_data" : kind.key(),
                kind == null ? "Dữ liệu đầu vào của trường" : kind.title(), school,
                (String) b.get("file_name"), (String) b.get("status"), iso(b.get("created_at")),
                (String) b.get("created_by"), iso(b.get("committed_at")), (String) b.get("committed_by"), sheets, errors,
                created, kind == null ? null : catalogImports.preview(b.get("preview")), (String) b.get("created_by_role"));
    }

    private Map<String, Object> batchRow(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT b.*, b.preview::text AS preview, s.name AS school_name,
                       COALESCE(cu.full_name, cu.username) AS created_by,
                       -- Vai trò của người tải lên — danh sách lô hiện vai trò, họ tên khi rê chuột.
                       (SELECT string_agg(r.name, ', ' ORDER BY r.name) FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                        WHERE ur.user_id = cu.id) AS created_by_role,
                       COALESCE(mu.full_name, mu.username) AS committed_by
                FROM data_import_batches b
                LEFT JOIN schools s ON s.id = b.school_id
                LEFT JOIN users cu ON cu.id = b.created_by_id
                LEFT JOIN users mu ON mu.id = b.committed_by_id
                WHERE b.id = ?
                """, id);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("DataImportBatch", id);
        }
        return rows.get(0);
    }

    private Long requireVisible(long id) {
        Map<String, Object> row = batchRow(id);
        CatalogImports.Kind kind = CatalogImports.kindOf(row.get("kind"));
        if (kind != null) {
            if (!catalogImports.allowed(kind)) {
                throw new ResourceNotFoundException("DataImportBatch", id);
            }
            return null;
        }
        long schoolId = ((Number) row.get("school_id")).longValue();
        Set<Long> visible = visibleSchools.current();
        if (visible != null && !visible.contains(schoolId)) {
            throw new ResourceNotFoundException("DataImportBatch", id);
        }
        return schoolId;
    }

    /**
     * Khoá dòng lô trước khi đọc trạng thái. Mọi thao tác ghi lên lô phải đi qua đây để chạy song song thì xếp hàng, ví dụ xoá lô
     * đúng lúc đang ghi. Không có lô thì trả 404.
     */
    private void lockBatch(long id) {
        if (jdbc.queryForList("SELECT id FROM data_import_batches WHERE id = ? FOR UPDATE", Long.class, id).isEmpty()) {
            throw new ResourceNotFoundException("DataImportBatch", id);
        }
    }

    private Long requireDraft(long id) {
        lockBatch(id);
        Long schoolId = requireVisible(id);
        if (!DRAFT.equals(batchRow(id).get("status"))) {
            throw new ConflictException("Lô đã ghi vào hệ thống — muốn sửa thì hoàn tác trước");
        }
        return schoolId;
    }

    private long resolveSchool(Long requested) {
        Set<Long> visible = visibleSchools.current();
        if (requested == null) {
            Long own = principals.current().map(RowLevelPrincipal::schoolId).orElse(null);
            if (own == null) {
                throw new FieldValidationException("schoolId", "Vui lòng chọn trường nhận dữ liệu");
            }
            return own;
        }
        if (visible != null && !visible.contains(requested)) {
            throw new ResourceNotFoundException("School", requested);
        }
        return requested;
    }

    private void touch(long id) {
        jdbc.update("UPDATE data_import_batches SET updated_at = now() WHERE id = ?", id);
    }

    /**
     * Trả lại số thứ tự của lô cho bộ đếm mã thiết bị. Phải chạy trước khi xoá thiết bị của lô vì cần đọc mã của chúng. Chỉ lùi khi
     * mọi số từ số nhỏ nhất của lô tới số hiện tại đều thuộc lô. Nếu không, số trong khoảng đó đã cấp cho thiết bị khác (kể cả hồ
     * sơ đã xoá) và cấp lại sẽ trùng mã. Không lùi được thì để nguyên, chỉ hụt vài số.
     */
    private void rewindCodeSequences(long schoolId, Long[] equipmentIds) {
        if (equipmentIds.length == 0) {
            return;
        }
        jdbc.update("""
                WITH lot AS (
                    SELECT split_part(code, '.', 1) || '.' || split_part(code, '.', 2) || '.'
                               || split_part(code, '.', 3) || '.' || split_part(code, '.', 4) || '.'
                               || split_part(code, '.', 6) AS prefix,
                           split_part(code, '.', 5)::int AS seq
                    FROM equipment
                    WHERE id = ANY (?)
                      AND code ~ '^[0-9]{2}\\.[A-Z0-9]{2}\\.[0-9]{2}\\.[A-Z]{2}\\.[0-9]{3,4}\\.[0-9]{2}$'
                ), span AS (
                    SELECT prefix, MIN(seq) AS lo, MAX(seq) AS hi, COUNT(DISTINCT seq) AS n FROM lot GROUP BY prefix
                )
                UPDATE equipment_code_sequences q SET current_number = s.lo - 1
                FROM span s
                WHERE q.school_id = ? AND q.code_prefix = s.prefix
                  AND q.current_number = s.hi AND s.n = s.hi - s.lo + 1
                """, equipmentIds, schoolId);
    }

    private void delete(String table, Long[] ids) {
        if (ids.length > 0) {
            jdbc.update("DELETE FROM " + table + " WHERE id = ANY (?)", (Object) ids);
        }
    }

    private void refuseIf(String sql, Long[] ids, String message) {
        if (ids.length > 0 && Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, (Object) ids))) {
            throw new ConflictException(message + " — không hoàn tác được");
        }
    }

    private Long lookup(String sql, Object... args) {
        return jdbc.queryForList(sql, Long.class, args).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Thiếu dữ liệu danh mục cho thiết bị ngoài danh mục"));
    }

    private static Long[] ids(Map<String, List<Long>> created, String resource) {
        return created.getOrDefault(resource, List.of()).toArray(Long[]::new);
    }

    /** Loại danh mục của lô, {@code null} là lô dữ liệu đầu vào của một trường. */
    private CatalogImports.Kind kindOf(long id) {
        return CatalogImports.kindOf(batchRow(id).get("kind"));
    }

    /** Tên tệp của lô mới. Trùng tên một lô trước của cùng trường (hoặc cùng là lô danh mục) thì thêm "(2)", "(3)"… */
    String uniqueFileName(Long schoolId, String filename) {
        String name = filename == null || filename.isBlank() ? "tep-nhap.xlsx" : filename.trim();
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        java.util.Set<String> taken = new java.util.HashSet<>(jdbc.queryForList(
                "SELECT lower(file_name) FROM data_import_batches WHERE school_id IS NOT DISTINCT FROM ?::bigint",
                String.class, schoolId));
        String candidate = name;
        for (int n = 2; taken.contains(candidate.toLowerCase(java.util.Locale.ROOT)); n++) {
            candidate = stem + " (" + n + ")" + ext;
        }
        return candidate;
    }

    /** Trường đã khoá khai thiết bị ban đầu (chốt số dư đầu kỳ) chưa. */
    private boolean equipmentLocked(Long schoolId) {
        return schoolId != null && Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM school_opening_balances WHERE school_id = ?)", Boolean.class, schoolId));
    }

    private Long schoolOfBatch(long id) {
        return jdbc.queryForList("SELECT school_id FROM data_import_batches WHERE id = ?", Long.class, id).stream()
                .findFirst().orElse(null);
    }

    private String sheetName(long id, String key) {
        CatalogImports.Kind kind = kindOf(id);
        return kind != null ? kind.name() : sheet(key).name();
    }

    /** Đổi tuỳ chọn ngừng mục không có trong tệp của lô danh mục rồi kiểm tra lại. */
    @Transactional
    public Batch setDeactivate(long id, boolean deactivateMissing) {
        requireDraft(id);
        CatalogImports.Kind kind = kindOf(id);
        if (kind == null) {
            throw new FieldValidationException("deactivateMissing", "Chỉ lô danh mục có tuỳ chọn này");
        }
        catalogImports.setDeactivate(id, kind, deactivateMissing);
        return summary(id);
    }

    /** Tạo lô danh mục mới từ tệp. */
    @Transactional
    public Batch uploadCatalog(String kindKey, String filename, byte[] content, boolean deactivateMissing) {
        CatalogImports.Kind kind = CatalogImports.Kind.of(kindKey);
        if (kind == null) {
            throw new FieldValidationException("kind", "Loại dữ liệu không đúng");
        }
        return summary(catalogImports.upload(kind, uniqueFileName(null, filename), content,
                deactivateMissing));
    }

    public byte[] catalogTemplate(String kindKey) {
        CatalogImports.Kind kind = CatalogImports.Kind.of(kindKey);
        if (kind == null) {
            throw new FieldValidationException("kind", "Loại dữ liệu không đúng");
        }
        return catalogImports.template(kind);
    }

    private static OnboardingSheet sheet(String key) {
        OnboardingSheet s = OnboardingSheet.of(key);
        if (s == null) {
            throw new ResourceNotFoundException("OnboardingSheet", key);
        }
        return s;
    }

    private static String iso(Object value) {
        if (value instanceof Timestamp t) {
            return t.toInstant().toString();
        }
        if (value instanceof OffsetDateTime t) {
            return t.toInstant().toString();
        }
        return value == null ? null : value.toString();
    }

    private static String statusLabel(String status) {
        return switch (status) {
            case OnboardingValidator.OK -> "Hợp lệ";
            case OnboardingValidator.WARNING -> "Có lưu ý";
            case OnboardingValidator.ERROR -> "Lỗi";
            case OnboardingValidator.EXISTS -> "Đã có trên hệ thống";
            default -> "Bỏ qua";
        };
    }
}
