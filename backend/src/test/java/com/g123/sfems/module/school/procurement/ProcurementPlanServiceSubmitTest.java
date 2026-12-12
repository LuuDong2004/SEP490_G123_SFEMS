package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.SO_HCM;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Sheet "submitPlan" — ProcurementPlanService.submit(Long id) (NC-05 bước 7–8: trình kế hoạch KHMS-2027-001 của Sở
 * GD&ĐT TP.HCM). Lãnh đạo Sở có quyền duyệt kế hoạch: Võ Thị Thu (502).
 */
class ProcurementPlanServiceSubmitTest extends ProcurementPlanServiceTestBase {

    static final long VO_THI_THU = 502L;

    ProcurementPlan plan;

    @BeforeEach
    void setUp() {
        plan = ProcurementFixtures.plan(1L, SO_HCM, Status.DRAFT);
        plan.setApprovalNote("Giảm số máy chiếu còn 3");
        givenPlan(plan);
        when(bodyRecipients.holding("procurement_plans:approve", SO_HCM)).thenReturn(List.of(VO_THI_THU));
    }

    void expectError(String message) {
        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(repository, never()).save(any());
        verify(notifications, never()).notify(any(), anyLong(), any(), anyString(), anyString(), anyString());
        verify(workflow, never()).log(anyString(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("UTCID01 - N: kế hoạch hợp lệ → Chờ duyệt, xoá ý kiến trả lại cũ, báo lãnh đạo Sở (MSG49)")
    void utcid01() {
        givenProposalCount(1L, 2);
        givenPlannedSum(1L, 7);
        givenUnpriced(1L, List.of());
        ProcurementPlan result = service.submit(1L);
        assertThat(result.getStatus()).isEqualTo(Status.PENDING);
        assertThat(result.getApprovalNote()).isNull();
        verify(repository).save(plan);
        verify(workflow).log(ProcurementPlanService.RESOURCE, 1L, VoucherEvent.Action.SUBMIT, VoucherStatus.DRAFT,
                VoucherStatus.PENDING, null, null);
        verify(notifications).notify(NotificationType.VOUCHER_PENDING, VO_THI_THU, NotificationLevel.INFO,
                "Kế hoạch mua sắm chờ duyệt: Kế hoạch mua sắm thiết bị năm 2027",
                "Chuyên viên đã trình kế hoạch mua sắm năm 2027 — duyệt hoặc trả lại.", "/procurement-plans/show/1");
    }

    @Test
    @DisplayName("UTCID02 - A: kế hoạch chưa có đề xuất (MSG25)")
    void utcid02() {
        givenProposalCount(1L, 0);
        expectError("Kế hoạch chưa có đề xuất nào");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
    }

    @Test
    @DisplayName("UTCID03 - A: mọi dòng đều bằng 0 (MSG50)")
    void utcid03() {
        givenProposalCount(1L, 1);
        givenPlannedSum(1L, 0);
        expectError("Mọi dòng đều đang để 0");
    }

    @Test
    @DisplayName("UTCID04 - A: còn dòng chưa có đơn giá (MSG50)")
    void utcid04() {
        givenProposalCount(1L, 1);
        givenPlannedSum(1L, 5);
        givenUnpriced(1L, List.of("MS-2027-021 · Máy chiếu đa năng"));
        expectError("Nhập đơn giá cho 1 thiết bị trước khi trình / duyệt kế hoạch (MS-2027-021 · Máy chiếu đa năng)");
    }

    @Test
    @DisplayName("UTCID05 - B: tổng số đưa vào kế hoạch = 1")
    void utcid05() {
        givenProposalCount(1L, 1);
        givenPlannedSum(1L, 1);
        givenUnpriced(1L, List.of());
        assertThat(service.submit(1L).getStatus()).isEqualTo(Status.PENDING);
    }

    @Test
    @DisplayName("UTCID06 - A: chuyên viên Sở GD&ĐT Hà Nội trình")
    void utcid06() {
        loginAs(ProcurementFixtures.chuyenVienSoHaNoi());
        expectError("Chỉ Sở lập kế hoạch mới sửa được kế hoạch này");
    }

    @Test
    @DisplayName("UTCID07 - A: kế hoạch đã Chờ duyệt")
    void utcid07() {
        plan.setStatus(Status.PENDING);
        expectError("Chỉ sửa được kế hoạch nháp");
    }

    @Test
    @DisplayName("UTCID08 - B: 4 dòng chưa có giá → chỉ liệt kê 3 dòng đầu kèm dấu …")
    void utcid08() {
        givenProposalCount(1L, 3);
        givenPlannedSum(1L, 12);
        givenUnpriced(1L, List.of("MS-2027-021 · Máy chiếu đa năng", "MS-2027-021 · Bảng tương tác thông minh",
                "MS-2027-022 · Loa hội trường", "MS-2027-023 · Micro không dây"));
        expectError("Nhập đơn giá cho 4 thiết bị trước khi trình / duyệt kế hoạch (MS-2027-021 · Máy chiếu đa năng; "
                + "MS-2027-021 · Bảng tương tác thông minh; MS-2027-022 · Loa hội trường…)");
    }

    @Test
    @DisplayName("UTCID09 - A: đếm đề xuất trả về null (MSG25)")
    void utcid09() {
        givenProposalCount(1L, null);
        expectError("Kế hoạch chưa có đề xuất nào");
    }

    @Test
    @DisplayName("UTCID10 - B: Sở chưa có lãnh đạo có quyền duyệt → vẫn trình, không gửi thông báo")
    void utcid10() {
        when(bodyRecipients.holding("procurement_plans:approve", SO_HCM)).thenReturn(List.of());
        givenProposalCount(1L, 2);
        givenPlannedSum(1L, 7);
        givenUnpriced(1L, List.of());
        assertThat(service.submit(1L).getStatus()).isEqualTo(Status.PENDING);
        verify(notifications, never()).notify(any(), anyLong(), any(), anyString(), anyString(), anyString());
    }
}
