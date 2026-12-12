package com.g123.sfems.module.school.procurement;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.organization.departmentofeducation.service.DepartmentOfEducationService;
import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.module.organization.school.service.VisibleSchools;
import com.g123.sfems.module.school.voucher.BodyRecipients;
import com.g123.sfems.module.school.voucher.VoucherDates;
import com.g123.sfems.module.school.voucher.VoucherForms;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.module.system.notification.service.NotificationService;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Mock chung cho các test của {@link ProcurementPlanService}. Mặc định đăng nhập: Trần Quốc Bảo – Chuyên viên Sở
 * GD&ĐT TP.HCM.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
abstract class ProcurementPlanServiceTestBase {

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

    /** Ngày hệ thống cố định 23/11/2026 để kết quả không đổi theo ngày chạy test. */
    MockedStatic<VoucherDates> clock;

    @BeforeEach
    void baseSetUp() {
        clock = mockStatic(VoucherDates.class, CALLS_REAL_METHODS);
        clock.when(VoucherDates::today).thenReturn(ProcurementFixtures.HOM_NAY);
        service = spy(new ProcurementPlanService(repository, proposals, principals, rowLevel, bodies, managedSchools,
                workflow, visibleSchools, jdbc, forms, schoolYears, notifications, bodyRecipients));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(proposals.persist(any())).thenAnswer(inv -> inv.getArgument(0));
        // asSystem chỉ đổi ngữ cảnh phân quyền — trong unit test chạy thẳng phần việc bên trong.
        when(rowLevel.asSystem(anyString(), any(Supplier.class))).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        loginAs(ProcurementFixtures.chuyenVienSo());
    }

    void loginAs(RowLevelPrincipal principal) {
        when(principals.current()).thenReturn(Optional.ofNullable(principal));
    }

    /** Bỏ qua truy vấn có phân quyền của get(id): kế hoạch {@code id} là {@code plan}. */
    void givenPlan(ProcurementPlan plan) {
        doReturn(plan).when(service).get(plan.getId());
    }

    /** Người lập kế hoạch (cột created_by_id). */
    void givenAuthor(Long planId, Long userId) {
        when(jdbc.queryForList(contains("created_by_id"), eq(Long.class), eq(planId))).thenReturn(List.of(userId));
    }

    void givenProposalCount(Long planId, Integer count) {
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM purchase_proposals"), eq(Integer.class), eq(planId)))
                .thenReturn(count);
    }

    void givenPlannedSum(Long planId, Integer sum) {
        when(jdbc.queryForObject(contains("SUM(l.planned_quantity)"), eq(Integer.class), eq(planId))).thenReturn(sum);
    }

    void givenUnpriced(Long planId, List<String> rows) {
        when(jdbc.queryForList(contains("planned_unit_price"), eq(String.class), eq(planId))).thenReturn(rows);
    }

    @AfterEach
    void closeClock() {
        clock.close();
    }
}
