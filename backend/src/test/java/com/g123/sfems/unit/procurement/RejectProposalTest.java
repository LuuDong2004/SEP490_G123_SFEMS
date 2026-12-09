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

/** rejectProposal — VoucherWorkflow.reject(voucher, "purchase_proposals", reason). */
class RejectProposalTest extends ProposalUnitFixtures {

    private void assertRejected(PurchaseProposal p, String reason) {
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.REJECTED);
        assertThat(p.getApprovalStep()).isNull();
        assertThat(p.getRejectReason()).isEqualTo(reason);
        VoucherEvent event = savedEvent();
        assertThat(event.getAction()).isEqualTo(VoucherEvent.Action.REJECT);
        assertThat(event.getNote()).isEqualTo(reason);
        Object decided = publishedEvent("VoucherDecided");
        assertThat(field(decided, "recipientId")).isEqualTo(HUNG_ID);
        assertThat(field(decided, "note")).isEqualTo(reason);
        assertThat(String.valueOf(field(decided, "decision"))).isEqualTo("REJECTED");
    }

    private void assertNotRejected(PurchaseProposal p, VoucherStatus status) {
        assertThat(p.getStatus()).isEqualTo(status);
        assertThat(p.getRejectReason()).isNull();
        verify(events, never()).save(any());
        verify(publisher, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("rejectProposal UTCID01")
    void utcid01() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        workflow.reject(p, RESOURCE, "Ngân sách năm 2027 không đủ");

        assertRejected(p, "Ngân sách năm 2027 không đủ");
    }

    @Test
    @DisplayName("rejectProposal UTCID02")
    void utcid02() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        assertThatThrownBy(() -> workflow.reject(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Ghi lý do từ chối");
        assertNotRejected(p, VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("rejectProposal UTCID03")
    void utcid03() {
        loginAs(hcmDeputyDirector());
        PurchaseProposal p = pendingAt(ApprovalStep.MANAGING_BODY);

        assertThatThrownBy(() -> workflow.reject(p, RESOURCE, " "))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Ghi lý do từ chối");
        assertNotRejected(p, VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("rejectProposal UTCID04")
    void utcid04() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.MANAGING_BODY);

        // MSG10: Không thuộc cấp duyệt: Sở
        assertThatThrownBy(() -> workflow.reject(p, RESOURCE, "Không còn nhu cầu"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang chờ lãnh đạo Sở duyệt")
                .hasMessageContaining("không thuộc cấp này");
        assertNotRejected(p, VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("rejectProposal UTCID05")
    void utcid05() {
        loginAs(hcmDeputyDirector());
        PurchaseProposal p = pendingAt(ApprovalStep.MANAGING_BODY);

        workflow.reject(p, RESOURCE, "Trùng với đề xuất MS-79000786-26-0005");

        assertRejected(p, "Trùng với đề xuất MS-79000786-26-0005");
    }

    @Test
    @DisplayName("rejectProposal UTCID06")
    void utcid06() {
        loginAs(principalOfSchool());
        PurchaseProposal p = standardProposal(VoucherStatus.DRAFT);

        assertThatThrownBy(() -> workflow.reject(p, RESOURCE, "Không còn nhu cầu"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang ở trạng thái \"nháp\", không từ chối được");
        assertNotRejected(p, VoucherStatus.DRAFT);
    }

    @Test
    @DisplayName("rejectProposal UTCID07")
    void utcid07() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        workflow.reject(p, RESOURCE, "Trùng");

        assertRejected(p, "Trùng");
    }

    @Test
    @DisplayName("rejectProposal UTCID08")
    void utcid08() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        assertThatThrownBy(() -> workflow.reject(p, RESOURCE, "Trùn"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Lý do tối thiểu 5 ký tự");
        assertNotRejected(p, VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("rejectProposal UTCID09")
    void utcid09() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        assertThatThrownBy(() -> workflow.reject(p, RESOURCE, "@@@@@"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Lý do phải có chữ, không chứa ký tự điều khiển");
        assertNotRejected(p, VoucherStatus.PENDING);
    }
}
