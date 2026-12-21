package com.g123.sfems.unit.procurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.voucher.SchoolVoucher;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.module.school.procurement.ProcurementPlanController;
import com.g123.sfems.module.school.procurement.PurchaseProposalService;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/** Duyệt kế hoạch mua sắm, {@code ProcurementPlanService.approve}. Số UTCID theo sheet approvePlan của bộ unit test. */
class ApprovePlanTest extends PlanUnitFixtures {

    static final String MESSAGE = "Đưa vào kế hoạch mua sắm \"" + TITLE + "\" (năm 2027) đã được duyệt";

    ProcurementPlan plan;
    PurchaseProposal p21;
    PurchaseProposal p22;

    @BeforeEach
    void setUp() {
        loginAs(deptUser(THU, HCM));
        plan = plan(Status.PENDING);
        givenPlan(plan);
        givenUnpriced(List.of());
        givenAuthor(BAO);
        p21 = proposal(21L, CODE_21, school(SCHOOL_NTMK, "THPT Nguyễn Thị Minh Khai"), VoucherStatus.APPROVED, 2027,
                HUNG, line(211L, "Máy chiếu đa năng", 5, new BigDecimal("15000000"), 5));
        p22 = proposal(22L, CODE_22, school(SCHOOL_CVA, "THPT Chu Văn An"), VoucherStatus.APPROVED, 2027,
                THANH, line(221L, "Bảng tương tác", 2, new BigDecimal("30000000"), 2));
        p21.setPlan(plan);
        p22.setPlan(plan);
        // Workflow là mock nên phải tự chuyển phiếu sang Hoàn tất như VoucherWorkflow.complete.
        doAnswer(inv -> {
            ((SchoolVoucher) inv.getArgument(0)).setStatus(VoucherStatus.COMPLETED);
            return null;
        }).when(workflow).complete(any(), anyString(), anyString());
    }

    void expectError(String note, String message) {
        assertThatThrownBy(() -> service.approve(PLAN_ID, note))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(workflow, never()).complete(any(), anyString(), any());
        verify(repository, never()).save(any());
        verifyNoInteractions(notifications);
        assertThat(p21.getStatus()).isEqualTo(VoucherStatus.APPROVED);
    }

    void verifyAuthorNotified(String body) {
        verify(notifications).notify(eq(NotificationType.VOUCHER_RESULT), eq(BAO), eq(NotificationLevel.SUCCESS),
                contains("Kế hoạch mua sắm đã được duyệt"), eq(body), anyString());
    }

    @Test
    @DisplayName("approvePlan UTCID01")
    void utcid01() {
        inPlan.addAll(List.of(p21, p22));
        ProcurementPlan result = service.approve(PLAN_ID, "  Đồng ý mua sắm  ");
        assertThat(result.getStatus()).isEqualTo(Status.APPROVED);
        assertThat(result.getApprovedAt()).isNotNull();
        assertThat(result.getApprovalNote()).isEqualTo("Đồng ý mua sắm");
        verify(workflow).complete(p21, PurchaseProposalService.RESOURCE, MESSAGE);
        verify(workflow).complete(p22, PurchaseProposalService.RESOURCE, MESSAGE);
        assertThat(p21.getStatus()).isEqualTo(VoucherStatus.COMPLETED);
        assertThat(p22.getStatus()).isEqualTo(VoucherStatus.COMPLETED);
        verify(notifications).notify(eq(NotificationType.VOUCHER_RESULT), eq(HUNG), eq(NotificationLevel.SUCCESS),
                contains("đã vào kế hoạch được duyệt"), anyString(), anyString());
        verify(notifications).notify(eq(NotificationType.VOUCHER_RESULT), eq(THANH), eq(NotificationLevel.SUCCESS),
                contains("đã vào kế hoạch được duyệt"), anyString(), anyString());
        verifyAuthorNotified("Ý kiến: Đồng ý mua sắm");
    }

    @Test
    @DisplayName("approvePlan UTCID02")
    void utcid02() {
        p22.setStatus(VoucherStatus.COMPLETED);
        inPlan.addAll(List.of(p21, p22));
        ProcurementPlan result = service.approve(PLAN_ID, null);
        assertThat(result.getStatus()).isEqualTo(Status.APPROVED);
        verify(workflow).complete(p21, PurchaseProposalService.RESOURCE, MESSAGE);
        verify(workflow, never()).complete(eq(p22), anyString(), any());
        assertThat(p21.getStatus()).isEqualTo(VoucherStatus.COMPLETED);
    }

    @Test
    @DisplayName("approvePlan UTCID03")
    void utcid03() {
        inPlan.add(p21);
        givenUnpriced(List.of(CODE_21 + " · Máy chiếu đa năng"));
        expectError(null, "Nhập đơn giá cho 1 thiết bị");
        assertThat(plan.getStatus()).isEqualTo(Status.PENDING);
    }

    @Test
    @DisplayName("approvePlan UTCID04")
    void utcid04() {
        plan.setStatus(Status.DRAFT);
        inPlan.add(p21);
        expectError(null, "Kế hoạch không ở trạng thái chờ duyệt");
    }

    @Test
    @DisplayName("approvePlan UTCID05")
    void utcid05() {
        plan.setStatus(Status.APPROVED);
        inPlan.add(p21);
        expectError(null, "Kế hoạch không ở trạng thái chờ duyệt");
    }

    @Test
    @DisplayName("approvePlan UTCID06")
    void utcid06() {
        loginAs(deptUser(HUONG, HANOI));
        inPlan.add(p21);
        expectError(null, "Chỉ lãnh đạo Sở lập kế hoạch mới duyệt được kế hoạch này");
        assertThat(plan.getStatus()).isEqualTo(Status.PENDING);
    }

    @Test
    @DisplayName("approvePlan UTCID07")
    void utcid07() {
        loginAs(schoolUser(HUNG, SCHOOL_NTMK));
        inPlan.add(p21);
        expectError(null, "Chỉ lãnh đạo Sở lập kế hoạch mới duyệt được kế hoạch này");
        assertThat(plan.getStatus()).isEqualTo(Status.PENDING);
    }

    @Test
    @DisplayName("approvePlan UTCID08")
    void utcid08() {
        inPlan.add(p21);
        ProcurementPlan result = service.approve(PLAN_ID, "   ");
        assertThat(result.getStatus()).isEqualTo(Status.APPROVED);
        assertThat(result.getApprovalNote()).isNull();
        verifyAuthorNotified("Lãnh đạo Sở đã duyệt kế hoạch.");
    }

    @Test
    @DisplayName("approvePlan UTCID09")
    void utcid09() {
        ProcurementPlan result = service.approve(PLAN_ID, null);
        assertThat(result.getStatus()).isEqualTo(Status.APPROVED);
        verify(workflow, never()).complete(any(), anyString(), any());
    }

    /** Quyền chặn bằng @PreAuthorize ở controller, unit test không có Spring Security nên chỉ kiểm annotation. */
    @Test
    @DisplayName("approvePlan UTCID10")
    void utcid10() throws Exception {
        Method approve = ProcurementPlanController.class.getMethod("approve", Long.class,
                ProcurementPlanController.NoteRequest.class);
        PreAuthorize rule = approve.getAnnotation(PreAuthorize.class);
        assertThat(rule).isNotNull();
        assertThat(rule.value()).isEqualTo("hasAuthority('procurement_plans:approve')");
    }

    @Test
    @DisplayName("approvePlan UTCID11")
    void utcid11() {
        p22.getLines().get(0).setPlannedQuantity(0);
        inPlan.addAll(List.of(p21, p22));
        ProcurementPlan result = service.approve(PLAN_ID, null);
        assertThat(result.getStatus()).isEqualTo(Status.APPROVED);
        // Đề xuất thứ nhất hoàn tất.
        verify(workflow).complete(p21, PurchaseProposalService.RESOURCE, MESSAGE);
        assertThat(p21.getStatus()).isEqualTo(VoucherStatus.COMPLETED);
        // Đề xuất thứ hai rời kế hoạch, giữ Đã duyệt và bỏ số kế hoạch.
        verify(workflow, never()).complete(eq(p22), anyString(), any());
        assertThat(p22.getStatus()).isEqualTo(VoucherStatus.APPROVED);
        assertThat(p22.getPlan()).isNull();
        assertThat(p22.getLines().get(0).getPlannedQuantity()).isNull();
        verify(workflow).remark(eq(p22), eq(PurchaseProposalService.RESOURCE), eq(VoucherEvent.Action.RETURN),
                contains("Không đưa vào kế hoạch"));
        verify(notifications).notify(eq(NotificationType.VOUCHER_RESULT), eq(THANH), eq(NotificationLevel.WARNING),
                contains("chưa được đưa vào kế hoạch"), anyString(), anyString());
    }
}
