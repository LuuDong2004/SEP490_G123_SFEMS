package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.SO_HCM;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Kế hoạch nháp từng bị trả lại thì chỉ huỷ được, chưa trình lần nào thì chỉ xoá được. */
class ProcurementPlanServiceCancelTest extends ProcurementPlanServiceTestBase {

    ProcurementPlan given(Status status, String returnNote) {
        ProcurementPlan plan = ProcurementFixtures.plan(1L, SO_HCM, status);
        plan.setApprovalNote(returnNote);
        givenPlan(plan);
        return plan;
    }

    @Test
    @DisplayName("Kế hoạch bị trả về → Đã huỷ, giữ lý do trả lại, đề xuất rời kế hoạch")
    void cancelReturned() {
        ProcurementPlan plan = given(Status.DRAFT, "Giảm số máy chiếu");
        ProcurementPlan result = service.cancel(1L);
        assertThat(result.getStatus()).isEqualTo(Status.CANCELLED);
        assertThat(result.getApprovalNote()).isEqualTo("Giảm số máy chiếu");
        verify(jdbc).update(contains("plan_id = NULL"), (Object) any());
        verify(repository).save(plan);
        verify(workflow).log("procurement_plans", 1L, VoucherEvent.Action.CANCEL, VoucherStatus.DRAFT,
                VoucherStatus.CANCELLED, null, null);
    }

    @Test
    @DisplayName("Trả lại → ghi một bước vào quá trình duyệt kèm lý do")
    void returnIsLogged() {
        loginAs(ProcurementFixtures.lanhDaoSo());
        given(Status.PENDING, null);
        service.returnToDraft(1L, "Giảm số máy chiếu");
        verify(workflow).log("procurement_plans", 1L, VoucherEvent.Action.RETURN, VoucherStatus.PENDING,
                VoucherStatus.DRAFT, ApprovalStep.MANAGING_BODY, "Giảm số máy chiếu");
    }

    @Test
    @DisplayName("Kế hoạch nháp chưa trình lần nào → không huỷ, chỉ xoá")
    void cancelFresh() {
        given(Status.DRAFT, null);
        assertThatThrownBy(() -> service.cancel(1L)).isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("chưa trình");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Kế hoạch chờ duyệt / đã duyệt / đã huỷ → không huỷ được")
    void cancelNotDraft() {
        for (Status status : new Status[] {Status.PENDING, Status.APPROVED, Status.CANCELLED}) {
            given(status, "Giảm số máy chiếu");
            assertThatThrownBy(() -> service.cancel(1L)).isInstanceOf(FieldValidationException.class);
        }
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Kế hoạch bị trả về → không xoá được")
    void deleteReturned() {
        given(Status.DRAFT, "Giảm số máy chiếu");
        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Hãy huỷ kế hoạch");
        verify(repository, never()).delete(any(ProcurementPlan.class));
    }

    @Test
    @DisplayName("Kế hoạch nháp chưa trình → xoá được")
    void deleteFresh() {
        ProcurementPlan plan = given(Status.DRAFT, null);
        service.delete(1L);
        verify(repository).delete(plan);
    }

    @Test
    @DisplayName("Tệp: đã trình thì không thêm / xoá được")
    void filesLockedWhenSubmitted() {
        given(Status.PENDING, null);
        assertThatThrownBy(() -> service.getWritable(1L)).isInstanceOf(FieldValidationException.class);
    }
}
