package com.g123.sfems.unit.procurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Trình kế hoạch mua sắm, {@code ProcurementPlanService.submit}. Số UTCID theo sheet submitPlan của bộ unit test. */
class SubmitPlanTest extends PlanUnitFixtures {

    static final String OLD_NOTE = "Giảm số máy chiếu còn 3";

    ProcurementPlan plan;

    @BeforeEach
    void setUp() {
        plan = plan(Status.DRAFT);
        plan.setApprovalNote(OLD_NOTE);
        givenPlan(plan);
        givenUnpriced(List.of());
        // Người có quyền duyệt kế hoạch của Sở.
        when(bodyRecipients.holding("procurement_plans:approve", HCM)).thenReturn(List.of(THU));
    }

    void expectError(String message) {
        assertThatThrownBy(() -> service.submit(PLAN_ID))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(repository, never()).save(any());
        assertThat(plan.getApprovalNote()).isEqualTo(OLD_NOTE);
        verifyNoInteractions(notifications);
    }

    void expectPending() {
        assertThat(plan.getStatus()).isEqualTo(Status.PENDING);
        assertThat(plan.getApprovalNote()).isNull();
        verify(repository).save(plan);
    }

    @Test
    @DisplayName("submitPlan UTCID01")
    void utcid01() {
        givenProposalCount(2);
        givenPlannedSum(7);
        ProcurementPlan result = service.submit(PLAN_ID);
        assertThat(result).isSameAs(plan);
        expectPending();
        verify(notifications).notify(eq(NotificationType.VOUCHER_PENDING), eq(THU), eq(NotificationLevel.INFO),
                contains("Kế hoạch mua sắm chờ duyệt"), anyString(), anyString());
    }

    @Test
    @DisplayName("submitPlan UTCID02")
    void utcid02() {
        givenProposalCount(0);
        expectError("Kế hoạch chưa có đề xuất nào");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
    }

    @Test
    @DisplayName("submitPlan UTCID03")
    void utcid03() {
        givenProposalCount(1);
        givenPlannedSum(0);
        expectError("Mọi dòng đều đang để 0");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
    }

    @Test
    @DisplayName("submitPlan UTCID04")
    void utcid04() {
        givenProposalCount(1);
        givenPlannedSum(5);
        givenUnpriced(List.of(CODE_21 + " · Máy chiếu đa năng"));
        expectError("Nhập đơn giá cho 1 thiết bị");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
    }

    @Test
    @DisplayName("submitPlan UTCID05")
    void utcid05() {
        givenProposalCount(1);
        givenPlannedSum(1);
        service.submit(PLAN_ID);
        expectPending();
    }

    @Test
    @DisplayName("submitPlan UTCID06")
    void utcid06() {
        loginAs(deptUser(LONG_HN, HANOI));
        givenProposalCount(2);
        givenPlannedSum(7);
        expectError("Chỉ Sở lập kế hoạch mới sửa được kế hoạch này");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
    }

    @Test
    @DisplayName("submitPlan UTCID07")
    void utcid07() {
        plan.setStatus(Status.PENDING);
        givenProposalCount(2);
        givenPlannedSum(7);
        expectError("Chỉ sửa được kế hoạch nháp");
        assertThat(plan.getStatus()).isEqualTo(Status.PENDING);
    }

    @Test
    @DisplayName("submitPlan UTCID08")
    void utcid08() {
        givenProposalCount(3);
        givenPlannedSum(12);
        givenUnpriced(List.of(CODE_21 + " · Máy chiếu đa năng", CODE_22 + " · Bảng tương tác",
                CODE_22 + " · Loa", "MS-79000805-26-0023 · Micro"));
        Throwable thrown = catchThrowable(() -> service.submit(PLAN_ID));
        assertThat(thrown)
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Nhập đơn giá cho 4 thiết bị")
                .hasMessageContaining(CODE_21 + " · Máy chiếu đa năng; " + CODE_22 + " · Bảng tương tác; "
                        + CODE_22 + " · Loa…");
        assertThat(thrown.getMessage()).doesNotContain("MS-79000805-26-0023");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
        verify(repository, never()).save(any());
        verifyNoInteractions(notifications);
    }

    @Test
    @DisplayName("submitPlan UTCID09")
    void utcid09() {
        givenProposalCount(null);
        expectError("Kế hoạch chưa có đề xuất nào");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
    }

    @Test
    @DisplayName("submitPlan UTCID10")
    void utcid10() {
        when(bodyRecipients.holding("procurement_plans:approve", HCM)).thenReturn(List.of());
        givenProposalCount(2);
        givenPlannedSum(7);
        service.submit(PLAN_ID);
        expectPending();
        verifyNoInteractions(notifications);
    }
}
