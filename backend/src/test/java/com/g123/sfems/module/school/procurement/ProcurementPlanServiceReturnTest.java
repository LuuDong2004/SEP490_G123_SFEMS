package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.SO_HCM;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Sheet "returnPlan" — ProcurementPlanService.returnToDraft(Long id, String note) (NC-06 2a: trả lại kế hoạch
 * KHMS-2027-001). Người trả lại: Võ Thị Thu – Phó Giám đốc Sở GD&ĐT TP.HCM; người lập: Trần Quốc Bảo (501). Lý do bắt
 * buộc, tối thiểu 5 ký tự, phải có chữ.
 */
class ProcurementPlanServiceReturnTest extends ProcurementPlanServiceTestBase {

    static final long TRAN_QUOC_BAO = 501L;

    ProcurementPlan plan;

    @BeforeEach
    void setUp() {
        loginAs(ProcurementFixtures.lanhDaoSo());
        plan = ProcurementFixtures.plan(1L, SO_HCM, Status.PENDING);
        givenPlan(plan);
        givenAuthor(1L, TRAN_QUOC_BAO);
    }

    void expectError(String note, String message) {
        assertThatThrownBy(() -> service.returnToDraft(1L, note))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(repository, never()).save(any());
        verify(notifications, never()).notify(any(), anyLong(), any(), anyString(), anyString(), anyString());
        verify(workflow, never()).log(anyString(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("UTCID01 - N: trả lại có lý do → về Nháp, lưu lý do đã trim, ghi quá trình duyệt, báo người lập")
    void utcid01() {
        ProcurementPlan result = service.returnToDraft(1L, "  Giảm số máy chiếu còn 3  ");
        assertThat(result.getStatus()).isEqualTo(Status.DRAFT);
        assertThat(result.getApprovalNote()).isEqualTo("Giảm số máy chiếu còn 3");
        verify(repository).save(plan);
        verify(workflow).log(ProcurementPlanService.RESOURCE, 1L, VoucherEvent.Action.RETURN, VoucherStatus.PENDING,
                VoucherStatus.DRAFT, ApprovalStep.MANAGING_BODY, "Giảm số máy chiếu còn 3");
        verify(notifications).notify(NotificationType.VOUCHER_RESULT, TRAN_QUOC_BAO, NotificationLevel.WARNING,
                "Kế hoạch mua sắm bị trả lại: Kế hoạch mua sắm thiết bị năm 2027", "Giảm số máy chiếu còn 3",
                "/procurement-plans/show/1");
    }

    @Test
    @DisplayName("UTCID02 - A: không ghi lý do (MSG26)")
    void utcid02() {
        expectError(null, "Ghi lý do trả lại để chuyên viên biết phải sửa gì");
        assertThat(plan.getStatus()).isEqualTo(Status.PENDING);
    }

    @Test
    @DisplayName("UTCID03 - B: lý do chỉ có khoảng trắng (MSG26)")
    void utcid03() {
        expectError("   ", "Ghi lý do trả lại để chuyên viên biết phải sửa gì");
    }

    @Test
    @DisplayName("UTCID04 - A: kế hoạch đang Nháp")
    void utcid04() {
        plan.setStatus(Status.DRAFT);
        expectError("Bổ sung đơn giá", "Kế hoạch không ở trạng thái chờ duyệt");
    }

    @Test
    @DisplayName("UTCID05 - A: kế hoạch đã Đã duyệt")
    void utcid05() {
        plan.setStatus(Status.APPROVED);
        expectError("Bổ sung đơn giá", "Kế hoạch không ở trạng thái chờ duyệt");
    }

    @Test
    @DisplayName("UTCID06 - A: lãnh đạo Sở GD&ĐT Hà Nội trả lại (MSG27)")
    void utcid06() {
        loginAs(ProcurementFixtures.lanhDaoSoHaNoi());
        expectError("Bổ sung đơn giá", "Chỉ lãnh đạo Sở lập kế hoạch mới duyệt được kế hoạch này");
    }

    @Test
    @DisplayName("UTCID07 - B: lý do đúng 5 ký tự → trả lại được")
    void utcid07() {
        assertThat(service.returnToDraft(1L, "Thiếu").getApprovalNote()).isEqualTo("Thiếu");
    }

    @Test
    @DisplayName("UTCID08 - B: lý do 4 ký tự → quá ngắn")
    void utcid08() {
        expectError("Sai.", "Lý do tối thiểu 5 ký tự");
        assertThat(plan.getStatus()).isEqualTo(Status.PENDING);
    }

    @Test
    @DisplayName("UTCID09 - A: lý do không có chữ")
    void utcid09() {
        expectError(".....", "Lý do phải có chữ, không chứa ký tự điều khiển");
    }
}
