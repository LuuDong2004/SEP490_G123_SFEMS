package com.g123.sfems.unit.intake;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.enums.AssetCategory;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.catalog.equipmentcatalog.TrackingType;
import com.g123.sfems.domain.catalog.originsource.OriginRule;
import com.g123.sfems.domain.catalog.originsource.OriginSource;
import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.domain.catalog.unit.Unit;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.PhysicalDigitalType;
import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.intake.EquipmentIntakeLine;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.domain.catalog.acquisitionmethod.AcquisitionMethod;
import com.g123.sfems.module.catalog.acquisitionmethod.AcquisitionMethodService;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.catalog.originsource.OriginSourceService;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.catalog.unit.UnitService;
import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.equipment.EquipmentCodeService;
import com.g123.sfems.module.school.equipment.EquipmentRepository;
import com.g123.sfems.module.school.equipment.EquipmentService;
import com.g123.sfems.module.school.equipment.OpeningBalance;
import com.g123.sfems.module.school.equipment.history.EquipmentHistoryService;
import com.g123.sfems.module.school.facility.RoomService;
import com.g123.sfems.module.school.intake.EquipmentIntakeRepository;
import com.g123.sfems.module.school.intake.EquipmentIntakeService;
import com.g123.sfems.module.school.staff.StaffService;
import com.g123.sfems.module.school.voucher.DocumentNumberService;
import com.g123.sfems.module.school.voucher.InventoryFreeze;
import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.module.school.voucher.VoucherEventRepository;
import com.g123.sfems.module.school.voucher.VoucherForms;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.module.system.approvalflow.ApprovalFlowService;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Dựng {@link EquipmentIntakeService} cho 6 sheet trình / duyệt / trả lại / từ chối / huỷ / xoá phiếu ghi tăng.
 * Mọi phụ thuộc là mock, trừ {@link VoucherWorkflow}, {@link InventoryFreeze} và {@code EquipmentService.checkCodeCapacity}
 * chạy thật trên mock để câu báo là của code thật.
 *
 * <p>Phạm vi dữ liệu mô phỏng theo chính sách dòng thật: phiếu chỉ đọc / ghi được khi cùng trường với tài khoản, và
 * lãnh đạo trường không đọc được phiếu nháp chưa từng trình (changelog 117).
 */
class IntakeActionFixture {

    static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    static final LocalDate TODAY = LocalDate.now(VIETNAM);
    static final long ID = 311L;
    static final long AN_NGHIA = 786L;
    static final long AN_LAC = 805L;
    static final long NGHIA = 1001L;
    static final long TU = 1002L;
    static final long NAM = 1003L;
    static final String PROJECTOR = "Máy chiếu (hoặc Màn hình hiển thị)";
    static final String NACL = "Sodium chloride (NaCl)";
    static final String NOT_FOUND =
            "Không tìm thấy phiếu ghi tăng (mã số 311) — có thể đã bị xoá hoặc nằm ngoài phạm vi dữ liệu của bạn";

    final EquipmentIntakeRepository repository = mock(EquipmentIntakeRepository.class);
    final RowLevelSecurity rowLevel = mock(RowLevelSecurity.class, RETURNS_MOCKS);
    final SchoolService schools = mock(SchoolService.class);
    final RowLevelPrincipalResolver principals = mock(RowLevelPrincipalResolver.class);
    final EquipmentCatalogService catalogs = mock(EquipmentCatalogService.class);
    final RoomService rooms = mock(RoomService.class);
    final OriginSourceService originSources = mock(OriginSourceService.class);
    final AcquisitionMethodService acquisitionMethods = mock(AcquisitionMethodService.class);
    final EntityManager entityManager = mock(EntityManager.class);
    final VoucherForms forms = mock(VoucherForms.class);
    final SchoolYearService schoolYears = mock(SchoolYearService.class);
    final VoucherCampus campus = mock(VoucherCampus.class, RETURNS_MOCKS);

    final VoucherEventRepository events = mock(VoucherEventRepository.class);
    final DocumentNumberService numbers = mock(DocumentNumberService.class);
    final ManagedSchoolsCache managedSchools = mock(ManagedSchoolsCache.class);
    final JdbcTemplate workflowJdbc = mock(JdbcTemplate.class);
    final ApprovalFlowService approvalFlows = mock(ApprovalFlowService.class);
    final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    /** Phiếu kiểm kê đang kiểm mà InventoryFreeze đọc từ CSDL. */
    List<Map<String, Object>> countingSessions = new ArrayList<>();
    final JdbcTemplate freezeJdbc = mock(JdbcTemplate.class, inv ->
            "queryForList".equals(inv.getMethod().getName()) ? countingSessions : null);
    final InventoryFreeze freeze = new InventoryFreeze(freezeJdbc);

    final EquipmentCodeService codes = mock(EquipmentCodeService.class);
    final EquipmentService equipment = spy(new EquipmentService(mock(EquipmentRepository.class),
            mock(RowLevelSecurity.class, RETURNS_MOCKS), schools, principals, codes, catalogs, mock(UnitService.class),
            originSources, acquisitionMethods, rooms, mock(StaffService.class), mock(EquipmentHistoryService.class),
            mock(OpeningBalance.class), freeze));

    final VoucherWorkflow workflow = new VoucherWorkflow(events, numbers, principals, managedSchools, workflowJdbc,
            approvalFlows, publisher, freeze, campus);

    final EquipmentIntakeService service = new EquipmentIntakeService(repository, rowLevel, schools, principals,
            catalogs, rooms, originSources, acquisitionMethods, equipment, workflow, entityManager, forms, schoolYears,
            campus);

    // ----------------------------------------------------------------- dữ liệu
    final School anNghia = school(AN_NGHIA, "79000786", "THPT An Nghĩa");
    final School anLac = school(AN_LAC, "79000805", "THPT An Lạc");
    final Room equipmentRoom = room(50L, "Phòng thiết bị giáo dục", anNghia);
    final Room storeroom = room(51L, "Nhà kho", anNghia);
    final EquipmentCatalog projector = catalog(1L, PROJECTOR, TrackingType.SERIAL, AssetCategory.FIXED_ASSET, "bộ");
    final EquipmentCatalog nacl = catalog(2L, NACL, TrackingType.BULK, AssetCategory.CHEMICAL, "g");
    final SchoolYear schoolYear = new SchoolYear();
    final Map<OriginRule, OriginSource> origins = new HashMap<>();

    /** Chuỗi duyệt cấu hình cho phiếu ghi tăng. */
    List<ApprovalStep> chain = List.of(ApprovalStep.SCHOOL);
    /** Số tệp đính kèm. */
    long attachments = 1;
    /** Số mã còn lại trong bộ mã. */
    int codesLeft = 9999;
    /** Phiếu đã có nhật ký duyệt. */
    boolean hasEvents = false;
    /** Biên bản kiểm kê nguồn: (trường, trạng thái) và số thiết bị thừa theo nhóm. */
    List<Object[]> sourceHead = new ArrayList<>();
    List<Object[]> sourceRows = new ArrayList<>();

    private Action lastAction;
    private EquipmentIntake stored;

    IntakeActionFixture() {
        schoolYear.setCode("2026-2027");
        schoolYear.setName("2026 - 2027");
        long id = 1;
        for (OriginRule rule : OriginRule.values()) {
            OriginSource origin = new OriginSource();
            ReflectionTestUtils.setField(origin, "id", id++);
            origin.setCode(rule.name());
            origin.setSystemKey(rule.name());
            origin.setName(rule.label());
            origins.put(rule, origin);
            when(originSources.of(rule)).thenReturn(origin);
        }
        when(schools.get(AN_NGHIA)).thenReturn(anNghia);
        when(schools.get(AN_LAC)).thenReturn(anLac);
        when(rooms.storeroomOf(AN_NGHIA)).thenReturn(storeroom);
        when(schoolYears.forDate(any())).thenReturn(schoolYear);
        when(campus.pinnedCampus()).thenReturn(null);
        when(repository.persist(any())).thenAnswer(inv -> inv.getArgument(0));
        when(numbers.reserve(any(), eq("NK"), any())).thenReturn("NK-79000786-26-0002");
        when(approvalFlows.chainOf(any())).thenAnswer(inv -> chain);
        when(events.existsByResourceAndVoucherId(any(), any())).thenAnswer(inv -> hasEvents);

        // Phạm vi dòng: rowLevel.byId ghi lại hành động, repository.findOne áp phạm vi lên phiếu đang lưu.
        when(rowLevel.byId(eq(EquipmentIntake.class), any(Action.class), anyLong())).thenAnswer(inv -> {
            lastAction = inv.getArgument(1);
            return mock(Specification.class, RETURNS_MOCKS);
        });
        when(repository.findOne(Mockito.<Specification<EquipmentIntake>>any()))
                .thenAnswer(inv -> Optional.ofNullable(inScope(stored) ? stored : null));

        // Mã thiết bị: bộ mã 79.D2.00.TB.xxx.26.
        when(codes.parts(any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new EquipmentCodeService.CodeParts("79", "D2", "00", "TB", "26")));
        when(codes.remaining(any(), any())).thenAnswer(inv -> codesLeft);
        doReturn(Optional.empty()).when(equipment).serialHolder(any(), any(), any());
        doReturn(List.of()).when(equipment).generateFromIntakeLine(any());
        doReturn(null).when(equipment).generateLotFromIntakeLine(any());

        // Tệp đính kèm.
        @SuppressWarnings("unchecked")
        TypedQuery<Long> count = mock(TypedQuery.class, RETURNS_SELF);
        when(count.getSingleResult()).thenAnswer(inv -> attachments);
        when(entityManager.createQuery(anyString(), eq(Long.class))).thenReturn(count);
        // Phiếu nguồn (biên bản kiểm kê) và phần đã nằm ở phiếu ghi tăng khác.
        Query head = mock(Query.class, RETURNS_SELF);
        when(head.getResultList()).thenAnswer(inv -> sourceHead);
        Query rows = mock(Query.class, RETURNS_SELF);
        when(rows.getResultList()).thenAnswer(inv -> sourceRows);
        when(entityManager.createNativeQuery(anyString()))
                .thenAnswer(inv -> ((String) inv.getArgument(0)).contains("FOR UPDATE") ? head : rows);
        @SuppressWarnings("unchecked")
        TypedQuery<Object[]> others = mock(TypedQuery.class, RETURNS_SELF);
        when(others.getResultList()).thenReturn(List.of());
        when(entityManager.createQuery(anyString(), eq(Object[].class))).thenReturn(others);
    }

    private boolean inScope(EquipmentIntake intake) {
        if (intake == null) {
            return false;
        }
        RowLevelPrincipal me = principals.current().orElse(null);
        if (me == null || me.schoolId() == null || !me.schoolId().equals(intake.getSchool().getId())) {
            return false;
        }
        boolean leader = me.roleCodes().contains("SCHOOL_LEADER");
        if (leader && lastAction == Action.READ) {
            return intake.getStatus() != VoucherStatus.DRAFT || intake.getReturnNote() != null;
        }
        if (leader) {
            return false;
        }
        return true;
    }

    // ----------------------------------------------------------------- tài khoản
    void signedInAs(long userId, Long schoolId, String role) {
        when(principals.current()).thenReturn(Optional.of(
                new RowLevelPrincipal(userId, schoolId, null, null, Set.of(role), Set.of())));
    }

    /** Nguyễn Vũ Nghĩa – Cán bộ thiết bị THPT An Nghĩa. */
    void officerNghia() {
        signedInAs(NGHIA, AN_NGHIA, "EQUIPMENT_OFFICER");
    }

    /** Trần Ngọc Tú – Hiệu trưởng THPT An Nghĩa. */
    void leaderTu() {
        signedInAs(TU, AN_NGHIA, "SCHOOL_LEADER");
    }

    /** Lê Bảo Nam – Hiệu trưởng THPT An Lạc. */
    void leaderNam() {
        signedInAs(NAM, AN_LAC, "SCHOOL_LEADER");
    }

    // ----------------------------------------------------------------- phiếu
    OriginSource origin(OriginRule rule) {
        return origins.get(rule);
    }

    /**
     * Phiếu id 311 của THPT An Nghĩa: nguồn Trường tự mua sắm, hoá đơn Hồng Hà số 0001234, kinh phí Ngân sách,
     * 1 dòng Máy chiếu 5 / 5 bộ ở Phòng thiết bị giáo dục, 12.000.000 đ.
     */
    EquipmentIntake intake(VoucherStatus status) {
        EquipmentIntake intake = new EquipmentIntake();
        ReflectionTestUtils.setField(intake, "id", ID);
        intake.setSchool(anNghia);
        intake.setStatus(status);
        intake.setIntakeDate(TODAY);
        intake.setSchoolYear(schoolYear);
        intake.setOriginSource(origin(OriginRule.MUA_NGOAI_KH));
        intake.setSupplier("Công ty TNHH Thiết bị Giáo dục Hồng Hà");
        intake.setDocumentNo("0001234");
        intake.setDocumentDate(TODAY.minusDays(3));
        intake.setFundingSource(FundingSource.STATE_BUDGET);
        // Hàng tự mua phải có hình thức mua sắm (PN-T01).
        intake.setAcquisitionMethod(new AcquisitionMethod());
        if (status == VoucherStatus.PENDING) {
            intake.setCode("NK-79000786-26-0002");
            intake.setApprovalStep(ApprovalStep.SCHOOL);
            intake.setSubmittedById(NGHIA);
        }
        List<EquipmentIntakeLine> lines = new ArrayList<>();
        lines.add(line(intake, projector, 5, 5, equipmentRoom, new BigDecimal("12000000")));
        intake.replaceLines(lines);
        return intake;
    }

    EquipmentIntakeLine line(EquipmentIntake intake, EquipmentCatalog catalog, int documentQty, int receivedQty,
            Room room, BigDecimal unitPrice) {
        EquipmentIntakeLine line = new EquipmentIntakeLine();
        line.setIntake(intake);
        line.setLineNo(1);
        line.setCatalog(catalog);
        line.setName(catalog.getName());
        line.setPhysicalOrDigital(PhysicalDigitalType.PHYSICAL);
        line.setDocumentQuantity(documentQty);
        line.setReceivedQuantity(receivedQty);
        line.setRoom(room);
        line.setUnitPrice(unitPrice);
        return line;
    }

    EquipmentIntakeLine onlyLine(EquipmentIntake intake, EquipmentIntakeLine line) {
        intake.replaceLines(new ArrayList<>(List.of(line)));
        return line;
    }

    /** Phiếu nằm trong CSDL (repository trả về nếu nằm trong phạm vi của tài khoản). */
    void stored(EquipmentIntake intake) {
        this.stored = intake;
    }

    /** Có phiếu kiểm kê nháp (chưa có số) đang kiểm. */
    void countingDraft(String title, String room) {
        Map<String, Object> row = new HashMap<>();
        row.put("code", null);
        row.put("title", title);
        row.put("room", room);
        row.put("campus", null);
        countingSessions = new ArrayList<>(List.of(row));
    }

    List<VoucherEvent> recordedEvents() {
        ArgumentCaptor<VoucherEvent> captor = ArgumentCaptor.forClass(VoucherEvent.class);
        Mockito.verify(events, Mockito.atLeast(0)).save(captor.capture());
        return captor.getAllValues();
    }

    List<String> publishedEvents() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        Mockito.verify(publisher, Mockito.atLeast(0)).publishEvent(captor.capture());
        return captor.getAllValues().stream().map(String::valueOf).toList();
    }

    /** Câu báo trong sheet bỏ mã thông điệp đứng đầu (MSG33, GBR-04 …) — mã đó là số hiệu trong danh mục thông điệp. */
    static String sheetMessage(String text) {
        return text.replaceFirst("^(MSG\\d+|GBR-\\d+)\\s+", "");
    }

    // ----------------------------------------------------------------- entity
    static School school(Long id, String code, String name) {
        School school = new School(null, code, name);
        ReflectionTestUtils.setField(school, "id", id);
        school.setShortCode("D2");
        return school;
    }

    static Room room(Long id, String name, School school) {
        Room room = new Room();
        ReflectionTestUtils.setField(room, "id", id);
        room.setName(name);
        room.setSchool(school);
        room.setActive(true);
        return room;
    }

    static EquipmentCatalog catalog(Long id, String name, TrackingType tracking, AssetCategory category,
            String unitName) {
        EquipmentCatalog catalog = new EquipmentCatalog();
        ReflectionTestUtils.setField(catalog, "id", id);
        catalog.setName(name);
        catalog.setTrackingType(tracking);
        catalog.setAssetCategory(category);
        Unit unit = new Unit();
        unit.setName(unitName);
        catalog.setUnit(unit);
        return catalog;
    }
}
