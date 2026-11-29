package com.g123.sfems.unit.procurement;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.procurement.PurchaseProposalLine;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.intake.EquipmentIntakeService;
import com.g123.sfems.module.school.procurement.AdequacyService;
import com.g123.sfems.module.school.procurement.PurchaseProposalRepository;
import com.g123.sfems.module.school.procurement.PurchaseProposalService;
import com.g123.sfems.module.school.voucher.DocumentNumberService;
import com.g123.sfems.module.school.voucher.InventoryFreeze;
import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.module.school.voucher.VoucherEventRepository;
import com.g123.sfems.module.school.voucher.VoucherForms;
import com.g123.sfems.module.school.voucher.VoucherServiceDeps;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.module.system.approvalflow.ApprovalFlowService;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Mock chung cho unit test đề xuất mua sắm (createProposal ... rejectProposal). Service dùng VoucherWorkflow THẬT
 * (chỉ các phụ thuộc của nó là mock) để trạng thái phiếu và nhật ký duyệt đổi đúng như chạy thật.
 *
 * <p>Dữ liệu: THPT Nguyễn Thị Minh Khai (id 101) thuộc Sở GD&ĐT TP.HCM (id 79); THPT Lê Quý Đôn (id 102) cùng Sở;
 * Sở GD&ĐT Hà Nội id 1. Danh mục 11 – Máy chiếu đa năng, 12 – Bảng tương tác thông minh; định mức máy chiếu: có 3,
 * định mức 10. Cơ sở Lý Chính Thắng id 5, Bà Huyện Thanh Quan id 6.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
abstract class ProposalUnitFixtures {

    static final String RESOURCE = "purchase_proposals";
    static final String CODE = "MS-79000786-26-0001";
    static final long SCHOOL_ID = 101L;
    static final long OTHER_SCHOOL_ID = 102L;
    static final long HCM_BODY_ID = 79L;
    static final long HANOI_BODY_ID = 1L;
    static final long LY_CHINH_THANG = 5L;
    static final long BA_HUYEN_THANH_QUAN = 6L;
    static final long HUNG_ID = 100L;
    static final String REASON = "Phòng Vật lý thiếu máy chiếu so với định mức tối thiểu";
    static final BigDecimal PROJECTOR_PRICE = new BigDecimal("15500000");
    static final BigDecimal BOARD_PRICE = new BigDecimal("42000000");
    static final LocalDate PROPOSAL_DATE = LocalDate.of(2026, 11, 23);

    // phụ thuộc của service
    @Mock RowLevelSecurity rowLevel;
    @Mock SchoolService schools;
    @Mock RowLevelPrincipalResolver principals;
    @Mock EntityManager entityManager;
    @Mock VoucherForms forms;
    @Mock VoucherCampus campus;
    @Mock PurchaseProposalRepository repository;
    @Mock EquipmentCatalogService catalogs;
    @Mock AdequacyService adequacy;
    @Mock EquipmentIntakeService intakes;

    // phụ thuộc của vòng duyệt
    @Mock VoucherEventRepository events;
    @Mock DocumentNumberService numbers;
    @Mock ManagedSchoolsCache managedSchools;
    @Mock JdbcTemplate jdbc;
    @Mock ApprovalFlowService approvalFlows;
    @Mock ApplicationEventPublisher publisher;
    @Mock InventoryFreeze inventoryFreeze;

    VoucherWorkflow workflow;
    PurchaseProposalService service;
    School school;
    EquipmentCatalog projector;
    EquipmentCatalog board;

    @BeforeEach
    void baseSetUp() {
        workflow = new VoucherWorkflow(events, numbers, principals, managedSchools, jdbc, approvalFlows, publisher,
                inventoryFreeze, campus);
        VoucherServiceDeps deps = new VoucherServiceDeps(rowLevel, workflow, schools, principals, entityManager,
                forms, campus);
        service = spy(new PurchaseProposalService(deps, repository, catalogs, adequacy, intakes));

        school = school(SCHOOL_ID, "THPT Nguyễn Thị Minh Khai", HCM_BODY_ID);
        when(schools.get(SCHOOL_ID)).thenReturn(school);
        projector = catalog(11L, "Máy chiếu đa năng");
        board = catalog(12L, "Bảng tương tác thông minh");
        when(catalogs.get(11L)).thenReturn(projector);
        when(catalogs.get(12L)).thenReturn(board);
        when(repository.persist(any())).thenAnswer(inv -> inv.getArgument(0));
        when(adequacy.snapshot(anyLong(), anyLong())).thenReturn(new AdequacyService.Snapshot(0, null));
        when(adequacy.snapshot(SCHOOL_ID, 11L)).thenReturn(new AdequacyService.Snapshot(3, 10));
        when(numbers.reserve(any(), any(), any())).thenReturn(CODE);
        when(approvalFlows.chainOf(any())).thenReturn(List.of(ApprovalStep.SCHOOL, ApprovalStep.MANAGING_BODY));
        when(campus.touchedCampuses(any())).thenReturn(Set.of());
    }

    // ------------------------------------------------------------------ đăng nhập

    void loginAs(RowLevelPrincipal principal) {
        when(principals.current()).thenReturn(Optional.ofNullable(principal));
    }

    /** Nguyễn Văn Hùng – cán bộ thiết bị, cả trường. */
    static RowLevelPrincipal equipmentOfficer() {
        return new RowLevelPrincipal(HUNG_ID, SCHOOL_ID, null, null, Set.of("SCHOOL_STAFF"), Set.of());
    }

    /** Cán bộ thiết bị chỉ quản lý một cơ sở. */
    static RowLevelPrincipal equipmentOfficerOfCampus(long campusId) {
        return new RowLevelPrincipal(HUNG_ID, SCHOOL_ID, null, campusId, Set.of("SCHOOL_STAFF"), Set.of());
    }

    /** Lê Thị Mai – hiệu trưởng THPT Nguyễn Thị Minh Khai. */
    static RowLevelPrincipal principalOfSchool() {
        return new RowLevelPrincipal(110L, SCHOOL_ID, null, null, Set.of("SCHOOL_LEADER"), Set.of());
    }

    /** Phạm Minh Tuấn – hiệu trưởng THPT Lê Quý Đôn. */
    static RowLevelPrincipal principalOfOtherSchool() {
        return new RowLevelPrincipal(120L, OTHER_SCHOOL_ID, null, null, Set.of("SCHOOL_LEADER"), Set.of());
    }

    /** Ngô Thanh Hà – phó hiệu trưởng, cơ sở Lý Chính Thắng. */
    static RowLevelPrincipal vicePrincipalOfCampus(long campusId) {
        return new RowLevelPrincipal(130L, SCHOOL_ID, null, campusId, Set.of("SCHOOL_LEADER"), Set.of());
    }

    /** Võ Thị Thu – phó giám đốc Sở GD&ĐT TP.HCM. */
    static RowLevelPrincipal hcmDeputyDirector() {
        return new RowLevelPrincipal(200L, null, HCM_BODY_ID, null, Set.of("DEPT_LEADER"), Set.of());
    }

    /** Trần Quốc Bảo – chuyên viên Sở GD&ĐT TP.HCM. */
    static RowLevelPrincipal hcmSpecialist() {
        return new RowLevelPrincipal(210L, null, HCM_BODY_ID, null, Set.of("DEPT_STAFF"), Set.of());
    }

    /** Bùi Thanh Hương – phó giám đốc Sở GD&ĐT Hà Nội. */
    static RowLevelPrincipal hanoiDeputyDirector() {
        return new RowLevelPrincipal(300L, null, HANOI_BODY_ID, null, Set.of("DEPT_LEADER"), Set.of());
    }

    /** Hoàng Văn Nam – quản trị viên hệ thống. */
    static RowLevelPrincipal admin() {
        return new RowLevelPrincipal(1L, null, null, null, Set.of("ADMIN"), Set.of());
    }

    // ------------------------------------------------------------------ dữ liệu

    static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    static DepartmentOfEducation body(Long id) {
        DepartmentOfEducation body = mock(DepartmentOfEducation.class);
        lenient().when(body.getId()).thenReturn(id);
        lenient().when(body.getName()).thenReturn("Sở GD&ĐT " + id);
        return body;
    }

    /** {@code bodyId == null}: trường chưa gán Sở. */
    static School school(Long id, String name, Long bodyId) {
        School school = mock(School.class);
        lenient().when(school.getId()).thenReturn(id);
        lenient().when(school.getName()).thenReturn(name);
        DepartmentOfEducation body = bodyId == null ? null : body(bodyId);
        lenient().when(school.getDepartmentOfEducation()).thenReturn(body);
        return school;
    }

    static EquipmentCatalog catalog(Long id, String name) {
        EquipmentCatalog catalog = withId(new EquipmentCatalog(), id);
        catalog.setCode("TB" + id);
        catalog.setName(name);
        return catalog;
    }

    static PurchaseProposalLine line(int lineNo, EquipmentCatalog catalog, Integer quantity, BigDecimal price) {
        PurchaseProposalLine line = withId(new PurchaseProposalLine(), (long) lineNo);
        line.setLineNo(lineNo);
        line.setKind(PurchaseProposalLine.Kind.NEW);
        line.setCatalog(catalog);
        line.setName(catalog.getName());
        line.setQuantity(quantity);
        line.setUnitPrice(price);
        return line;
    }

    /** Đề xuất MS-79000786-26-0001 (id 1) của trường, ngày 23/11/2026, năm ngân sách 2027, có lý do. */
    PurchaseProposal proposal(VoucherStatus status, PurchaseProposalLine... lines) {
        PurchaseProposal p = withId(new PurchaseProposal(), 1L);
        p.setSchool(school);
        p.setStatus(status);
        p.setCode(CODE);
        p.setProposalDate(PROPOSAL_DATE);
        p.setBudgetYear(2027);
        p.setReason(REASON);
        p.replaceLines(new ArrayList<>(List.of(lines)));
        p.setSubmittedById(HUNG_ID);
        return p;
    }

    /** Máy chiếu đa năng: 5 (15.500.000); Bảng tương tác thông minh: 2 (42.000.000). */
    PurchaseProposal standardProposal(VoucherStatus status) {
        return proposal(status, line(1, projector, 5, PROJECTOR_PRICE), line(2, board, 2, BOARD_PRICE));
    }

    PurchaseProposal pendingAt(ApprovalStep step) {
        PurchaseProposal p = standardProposal(VoucherStatus.PENDING);
        p.setApprovalStep(step);
        return p;
    }

    static ProcurementPlan plan(String title) {
        ProcurementPlan plan = withId(new ProcurementPlan(), 1L);
        plan.setStatus(ProcurementPlan.Status.DRAFT);
        plan.setTitle(title);
        plan.setBudgetYear(2027);
        plan.setCode("KHMS-2027-001");
        return plan;
    }

    /** Service đọc phiếu qua phạm vi dòng (Specification) — bỏ qua bằng cách trả thẳng phiếu. */
    void serviceFinds(PurchaseProposal proposal) {
        doReturn(proposal).when(service).writable(anyLong());
        doReturn(proposal).when(service).readable(anyLong());
    }

    // ------------------------------------------------------------------ kiểm nhật ký / sự kiện

    VoucherEvent savedEvent() {
        ArgumentCaptor<VoucherEvent> captor = ArgumentCaptor.forClass(VoucherEvent.class);
        verify(events).save(captor.capture());
        return captor.getValue();
    }

    /** Các sự kiện đã publish (record sự kiện là package-private của module voucher — đọc qua reflection). */
    List<Object> publishedEvents() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(publisher, org.mockito.Mockito.atLeast(0)).publishEvent(captor.capture());
        return captor.getAllValues();
    }

    Object publishedEvent(String simpleName) {
        return publishedEvents().stream()
                .filter(e -> e.getClass().getSimpleName().equals(simpleName))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Không có sự kiện " + simpleName + " được publish"));
    }

    static Object field(Object target, String name) {
        return ReflectionTestUtils.getField(target, name);
    }
}
