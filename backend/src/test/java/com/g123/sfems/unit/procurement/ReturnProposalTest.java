package com.g123.sfems.unit.procurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** returnProposal — VoucherWorkflow.returnToDraft(voucher, "purchase_proposals", note). */
class ReturnProposalTest extends ProposalUnitFixtures {

    private void assertReturned(PurchaseProposal p, String note) {
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getCode()).isEqualTo(CODE);
        assertThat(p.getApprovalStep()).isNull();
        assertThat(p.getReturnNote()).isEqualTo(note);
        VoucherEvent event = savedEvent();
        assertThat(event.getAction()).isEqualTo(VoucherEvent.Action.RETURN);
        assertThat(event.getNote()).isEqualTo(note);
        Object decided = publishedEvent("VoucherDecided");
        assertThat(field(decided, "recipientId")).isEqualTo(HUNG_ID);
        assertThat(field(decided, "note")).isEqualTo(note);
        assertThat(String.valueOf(field(decided, "decision"))).isEqualTo("RETURNED");
    }

    private void assertNotReturned(PurchaseProposal p, VoucherStatus status) {
        assertThat(p.getStatus()).isEqualTo(status);
        verify(events, never()).save(any());
        verify(publisher, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("returnProposal UTCID01")
    void utcid01() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        workflow.returnToDraft(p, RESOURCE, "  Bổ sung báo giá máy chiếu  ");

        assertReturned(p, "Bổ sung báo giá máy chiếu");
    }

    @Test
    @DisplayName("returnProposal UTCID02")
    void utcid02() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        assertThatThrownBy(() -> workflow.returnToDraft(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Ghi rõ cần sửa gì trước khi trả lại");
        assertNotReturned(p, VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("returnProposal UTCID03")
    void utcid03() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        assertThatThrownBy(() -> workflow.returnToDraft(p, RESOURCE, "   "))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Ghi rõ cần sửa gì trước khi trả lại");
        assertNotReturned(p, VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("returnProposal UTCID04")
    void utcid04() {
        loginAs(principalOfSchool());
        PurchaseProposal p = standardProposal(VoucherStatus.DRAFT);

        assertThatThrownBy(() -> workflow.returnToDraft(p, RESOURCE, "Bổ sung báo giá"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang ở trạng thái \"nháp\", không trả lại được");
        assertNotReturned(p, VoucherStatus.DRAFT);
    }

    @Test
    @DisplayName("returnProposal UTCID05")
    void utcid05() {
        loginAs(hcmDeputyDirector());
        PurchaseProposal p = pendingAt(ApprovalStep.MANAGING_BODY);

        workflow.returnToDraft(p, RESOURCE, "Giảm số lượng còn 3 máy");

        assertReturned(p, "Giảm số lượng còn 3 máy");
    }

    @Test
    @DisplayName("returnProposal UTCID06")
    void utcid06() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.MANAGING_BODY);

        // MSG10: Không thuộc cấp duyệt: Sở
        assertThatThrownBy(() -> workflow.returnToDraft(p, RESOURCE, "Bổ sung báo giá"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang chờ lãnh đạo Sở duyệt")
                .hasMessageContaining("không thuộc cấp này");
        assertNotReturned(p, VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("returnProposal UTCID07")
    void utcid07() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        workflow.returnToDraft(p, RESOURCE, "Thiếu");

        assertReturned(p, "Thiếu");
    }

    @Test
    @DisplayName("returnProposal UTCID08")
    void utcid08() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        assertThatThrownBy(() -> workflow.returnToDraft(p, RESOURCE, "Sai."))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Lý do tối thiểu 5 ký tự");
        assertNotReturned(p, VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("returnProposal UTCID09")
    void utcid09() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        assertThatThrownBy(() -> workflow.returnToDraft(p, RESOURCE, "....."))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Lý do phải có chữ, không chứa ký tự điều khiển");
        assertNotReturned(p, VoucherStatus.PENDING);
    }
}
