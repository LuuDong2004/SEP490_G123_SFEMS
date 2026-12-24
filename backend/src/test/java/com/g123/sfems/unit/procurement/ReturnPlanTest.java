package com.g123.sfems.unit.procurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Trả lại kế hoạch mua sắm, {@code ProcurementPlanService.returnToDraft}. Số UTCID theo sheet returnPlan. */
class ReturnPlanTest extends PlanUnitFixtures {

    ProcurementPlan plan;

    @BeforeEach
    void setUp() {
        loginAs(deptUser(THU, HCM));
        plan = plan(Status.PENDING);
        givenPlan(plan);
        givenAuthor(BAO);
    }

    void expectError(String note, String message) {
        Status before = plan.getStatus();
        assertThatThrownBy(() -> service.returnToDraft(PLAN_ID, note))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        assertThat(plan.getStatus()).isEqualTo(before);
        verify(repository, never()).save(any());
        verifyNoInteractions(notifications);
    }

    @Test
    @DisplayName("returnPlan UTCID01")
    void utcid01() {
        ProcurementPlan result = service.returnToDraft(PLAN_ID, "  Giảm số máy chiếu còn 3  ");
        assertThat(result.getStatus()).isEqualTo(Status.DRAFT);
        assertThat(result.getApprovalNote()).isEqualTo("Giảm số máy chiếu còn 3");
        verify(repository).save(plan);
        verify(notifications).notify(eq(NotificationType.VOUCHER_RESULT), eq(BAO), eq(NotificationLevel.WARNING),
                contains("Kế hoạch mua sắm bị trả lại"), eq("Giảm số máy chiếu còn 3"), anyString());
    }

    @Test
    @DisplayName("returnPlan UTCID02")
    void utcid02() {
        expectError(null, "Ghi lý do trả lại để chuyên viên biết phải sửa gì");
    }

    @Test
    @DisplayName("returnPlan UTCID03")
    void utcid03() {
        expectError("   ", "Ghi lý do trả lại để chuyên viên biết phải sửa gì");
    }

    @Test
    @DisplayName("returnPlan UTCID04")
    void utcid04() {
        plan.setStatus(Status.DRAFT);
        expectError("Bổ sung đơn giá", "Kế hoạch không ở trạng thái chờ duyệt");
    }

    @Test
    @DisplayName("returnPlan UTCID05")
    void utcid05() {
        plan.setStatus(Status.APPROVED);
        expectError("Bổ sung đơn giá", "Kế hoạch không ở trạng thái chờ duyệt");
    }

    @Test
    @DisplayName("returnPlan UTCID06")
    void utcid06() {
        loginAs(deptUser(HUONG, HANOI));
        expectError("Bổ sung đơn giá", "Chỉ lãnh đạo Sở lập kế hoạch mới duyệt được kế hoạch này");
    }

    @Test
    @DisplayName("returnPlan UTCID07")
    void utcid07() {
        ProcurementPlan result = service.returnToDraft(PLAN_ID, "Thiếu");
        assertThat(result.getStatus()).isEqualTo(Status.DRAFT);
        assertThat(result.getApprovalNote()).isEqualTo("Thiếu");
    }

    @Test
    @DisplayName("returnPlan UTCID08")
    void utcid08() {
        expectError("Sai.", "Lý do tối thiểu 5 ký tự");
    }

    @Test
    @DisplayName("returnPlan UTCID09")
    void utcid09() {
        expectError(".....", "Lý do phải có chữ, không chứa ký tự điều khiển");
    }
}
