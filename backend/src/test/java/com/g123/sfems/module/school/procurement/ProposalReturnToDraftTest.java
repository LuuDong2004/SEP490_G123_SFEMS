package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.U_HUNG;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.hieuTruong;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.lanhDaoSo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Sheet "returnProposal" — VoucherWorkflow.returnToDraft(SchoolVoucher voucher, String resource, String note) trên đề
 * xuất MS-2027-001 (NC-03 3a, NC-04 2a: trả lại đề xuất). Lời nhắn bắt buộc, tối thiểu 5 ký tự, phải có chữ.
 */
class ProposalReturnToDraftTest extends ProposalWorkflowTestBase {

    void expectError(String note, String message) {
        assertThatThrownBy(() -> workflow.returnToDraft(proposal, RESOURCE, note))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("UTCID01 - N: Hiệu trưởng trả lại có lời nhắn → về Nháp, giữ số phiếu, báo người lập")
    void utcid01() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        workflow.returnToDraft(proposal, RESOURCE, "  Bổ sung báo giá máy chiếu  ");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(proposal.getReturnNote()).isEqualTo("Bổ sung báo giá máy chiếu");
        assertThat(proposal.getApprovalStep()).isNull();
        assertThat(proposal.getCode()).isEqualTo("MS-2027-001");
        verify(events).save(any());
        Object event = publishedEvent();
        assertThat(event.getClass().getSimpleName()).isEqualTo("VoucherDecided");
        assertThat(event).extracting("decision").hasToString("RETURNED");
        assertThat(event).extracting("recipientId").isEqualTo(U_HUNG);
    }

    @Test
    @DisplayName("UTCID02 - A: trả lại không ghi lời nhắn (GBR-04)")
    void utcid02() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        expectError(null, "Ghi rõ cần sửa gì trước khi trả lại");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("UTCID03 - B: lời nhắn chỉ có khoảng trắng")
    void utcid03() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        expectError("   ", "Ghi rõ cần sửa gì trước khi trả lại");
    }

    @Test
    @DisplayName("UTCID04 - A: trả lại đề xuất đang Nháp")
    void utcid04() {
        proposal.setStatus(VoucherStatus.DRAFT);
        loginAs(hieuTruong());
        expectError("Bổ sung báo giá", "Phiếu đang ở trạng thái \"nháp\", không trả lại được");
    }

    @Test
    @DisplayName("UTCID05 - N: Phó Giám đốc Sở trả lại → về Nháp")
    void utcid05() {
        atStep(ApprovalStep.MANAGING_BODY);
        loginAs(lanhDaoSo());
        workflow.returnToDraft(proposal, RESOURCE, "Giảm số lượng còn 3 máy");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(proposal.getReturnNote()).isEqualTo("Giảm số lượng còn 3 máy");
    }

    @Test
    @DisplayName("UTCID06 - A: Hiệu trưởng trả lại ở bước Sở (MSG10)")
    void utcid06() {
        atStep(ApprovalStep.MANAGING_BODY);
        loginAs(hieuTruong());
        expectError("Bổ sung báo giá", "Phiếu đang chờ lãnh đạo Sở duyệt — tài khoản của bạn không thuộc cấp này");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("UTCID07 - B: lời nhắn đúng 5 ký tự → trả lại được")
    void utcid07() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        workflow.returnToDraft(proposal, RESOURCE, "Thiếu");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(proposal.getReturnNote()).isEqualTo("Thiếu");
    }

    @Test
    @DisplayName("UTCID08 - B: lời nhắn 4 ký tự → quá ngắn")
    void utcid08() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        expectError("Sai.", "Lý do tối thiểu 5 ký tự");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("UTCID09 - A: lời nhắn không có chữ")
    void utcid09() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        expectError(".....", "Lý do phải có chữ, không chứa ký tự điều khiển");
    }
}
