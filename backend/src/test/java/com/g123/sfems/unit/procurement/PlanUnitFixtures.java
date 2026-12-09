package com.g123.sfems.unit.procurement;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.procurement.PurchaseProposalLine;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.organization.departmentofeducation.service.DepartmentOfEducationService;
import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.module.organization.school.service.VisibleSchools;
import com.g123.sfems.module.school.procurement.ProcurementPlanRepository;
import com.g123.sfems.module.school.procurement.ProcurementPlanService;
import com.g123.sfems.module.school.procurement.PurchaseProposalRepository;
import com.g123.sfems.module.school.voucher.BodyRecipients;
import com.g123.sfems.module.school.voucher.VoucherForms;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.module.system.notification.service.NotificationService;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Mock và dữ liệu chung cho unit test kế hoạch mua sắm (ProcurementPlanService): createPlan, setPlanProposals,
 * submitPlan, approvePlan, returnPlan. Kế hoạch KHMS-2027-001 (id 1) của Sở GD&ĐT TP.HCM.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
abstract class PlanUnitFixtures {

    static final Long PLAN_ID = 1L;
    static final Long HCM = 79L;
    static final Long HANOI = 1L;
    static final Long SCHOOL_NTMK = 786L;
    static final Long SCHOOL_CVA = 805L;

    /** Trần Quốc Bảo – Chuyên viên Sở GD&ĐT TP.HCM (người lập kế hoạch). */
    static final long BAO = 200L;
    /** Đỗ Hoàng Long – Chuyên viên Sở GD&ĐT Hà Nội. */
    static final long LONG_HN = 210L;
    /** Võ Thị Thu – Phó Giám đốc Sở GD&ĐT TP.HCM. */
    static final long THU = 300L;
    /** Bùi Thanh Hương – Phó Giám đốc Sở GD&ĐT Hà Nội. */
    static final long HUONG = 310L;
    /** Nguyễn Văn Hùng – Cán bộ thiết bị THPT Nguyễn Thị Minh Khai. */
    static final long HUNG = 401L;
    /** Trần Thị Thanh – người trình đề xuất MS-79000805-26-0022. */
    static final long THANH = 402L;
    /** Hoàng Văn Nam – Quản trị viên hệ thống. */
    static final long NAM = 1L;

    static final String CODE_21 = "MS-79000786-26-0021";
    static final String CODE_22 = "MS-79000805-26-0022";
    static final String TITLE = "Kế hoạch mua sắm thiết bị năm 2027";

    @Mock ProcurementPlanRepository repository;
    @Mock PurchaseProposalRepository proposals;
    @Mock RowLevelPrincipalResolver principals;
    @Mock RowLevelSecurity rowLevel;
    @Mock DepartmentOfEducationService bodies;
    @Mock ManagedSchoolsCache managedSchools;
    @Mock VoucherWorkflow workflow;
    @Mock VisibleSchools visibleSchools;
    @Mock JdbcTemplate jdbc;
    @Mock VoucherForms forms;
    @Mock SchoolYearService schoolYears;
    @Mock NotificationService notifications;
    @Mock BodyRecipients bodyRecipients;

    ProcurementPlanService service;

    /** Đề xuất đang nằm trong kế hoạch (đọc qua asSystem). */
    final List<PurchaseProposal> inPlan = new ArrayList<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void planBaseSetUp() {
        service = new ProcurementPlanService(repository, proposals, principals, rowLevel, bodies, managedSchools,
                workflow, visibleSchools, jdbc, forms, schoolYears, notifications, bodyRecipients);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(proposals.persist(any())).thenAnswer(inv -> inv.getArgument(0));
        // asSystem chỉ đổi ngữ cảnh phân quyền — trong unit test chạy thẳng phần việc bên trong.
        when(rowLevel.asSystem(anyString(), any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        when(rowLevel.<List<PurchaseProposal>>asSystem(eq("procurement_plans.proposals"), any(Supplier.class)))
                .thenReturn(inPlan);
        when(rowLevel.<List<PurchaseProposal>>asSystem(eq("procurement_plans.approve"), any(Supplier.class)))
                .thenReturn(inPlan);
        loginAs(deptUser(BAO, HCM));
    }

    void loginAs(RowLevelPrincipal principal) {
        when(principals.current()).thenReturn(Optional.ofNullable(principal));
    }

    /** get(id) đọc qua repository.findOne(spec): kế hoạch được tìm thấy là {@code plan}. */
    @SuppressWarnings("unchecked")
    void givenPlan(ProcurementPlan plan) {
        when(repository.findOne(any(Specification.class))).thenReturn(Optional.of(plan));
    }

    void givenProposalCount(Integer count) {
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM purchase_proposals"), eq(Integer.class), eq(PLAN_ID)))
                .thenReturn(count);
    }

    void givenPlannedSum(Integer sum) {
        when(jdbc.queryForObject(contains("SUM(l.planned_quantity)"), eq(Integer.class), eq(PLAN_ID))).thenReturn(sum);
    }

    void givenUnpriced(List<String> rows) {
        when(jdbc.queryForList(contains("planned_unit_price"), eq(String.class), eq(PLAN_ID))).thenReturn(rows);
    }

    /** Người lập kế hoạch (procurement_plans.created_by_id). */
    void givenAuthor(Long userId) {
        when(jdbc.queryForList(contains("created_by_id"), eq(Long.class), eq(PLAN_ID))).thenReturn(List.of(userId));
    }

    // ------------------------------------------------------------------ dữ liệu

    static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    static DepartmentOfEducation body(Long id) {
        DepartmentOfEducation body = mock(DepartmentOfEducation.class);
        lenient().when(body.getId()).thenReturn(id);
        lenient().when(body.getName()).thenReturn(id.equals(HCM) ? "Sở GD&ĐT TP.HCM" : "Sở GD&ĐT Hà Nội");
        return body;
    }

    static School school(Long id, String name) {
        School school = mock(School.class);
        lenient().when(school.getId()).thenReturn(id);
        lenient().when(school.getName()).thenReturn(name);
        return school;
    }

    static PurchaseProposalLine line(Long id, String name, Integer quantity, BigDecimal unitPrice, Integer planned) {
        PurchaseProposalLine line = withId(new PurchaseProposalLine(), id);
        line.setLineNo(1);
        line.setKind(PurchaseProposalLine.Kind.NEW);
        line.setName(name);
        line.setQuantity(quantity);
        line.setUnitPrice(unitPrice);
        line.setPlannedQuantity(planned);
        return line;
    }

    static PurchaseProposal proposal(Long id, String code, School school, VoucherStatus status, Integer budgetYear,
            Long submittedBy, PurchaseProposalLine... lines) {
        PurchaseProposal p = withId(new PurchaseProposal(), id);
        p.setSchool(school);
        p.setCode(code);
        p.setStatus(status);
        p.setBudgetYear(budgetYear);
        p.setSubmittedById(submittedBy);
        p.replaceLines(List.of(lines));
        return p;
    }

    static ProcurementPlan plan(ProcurementPlan.Status status) {
        ProcurementPlan plan = withId(new ProcurementPlan(), PLAN_ID);
        plan.setManagingBody(body(HCM));
        plan.setStatus(status);
        plan.setTitle(TITLE);
        plan.setBudgetYear(2027);
        plan.setCode("KHMS-2027-001");
        return plan;
    }

    static RowLevelPrincipal deptUser(long userId, Long bodyId) {
        return new RowLevelPrincipal(userId, null, bodyId, null, Set.of("DEPT_STAFF"), Set.of());
    }

    static RowLevelPrincipal schoolUser(long userId, Long schoolId) {
        return new RowLevelPrincipal(userId, schoolId, null, null, Set.of("SCHOOL_STAFF"), Set.of());
    }

    static RowLevelPrincipal admin() {
        return new RowLevelPrincipal(NAM, null, null, null, Set.of("ADMIN"), Set.of());
    }
}
