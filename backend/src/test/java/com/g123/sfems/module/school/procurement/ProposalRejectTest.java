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
 * Sheet "rejectProposal" — VoucherWorkflow.reject(SchoolVoucher voucher, String resource, String reason) trên đề xuất
 * MS-2027-001 (NC-03 3b, NC-04 2a: từ chối đề xuất). Lý do bắt buộc, tối thiểu 5 ký tự, phải có chữ.
 */
class ProposalRejectTest extends ProposalWorkflowTestBase {

    void expectError(String reason, String message) {
        assertThatThrownBy(() -> workflow.reject(proposal, RESOURCE, reason))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("UTCID01 - N: Hiệu trưởng từ chối có lý do → Bị từ chối, báo người lập")
    void utcid01() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        workflow.reject(proposal, RESOURCE, "Ngân sách năm 2027 không đủ");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.REJECTED);
        assertThat(proposal.getRejectReason()).isEqualTo("Ngân sách năm 2027 không đủ");
        assertThat(proposal.getApprovalStep()).isNull();
        verify(events).save(any());
        Object event = publishedEvent();
        assertThat(event.getClass().getSimpleName()).isEqualTo("VoucherDecided");
        assertThat(event).extracting("decision").hasToString("REJECTED");
        assertThat(event).extracting("recipientId").isEqualTo(U_HUNG);
    }

    @Test
    @DisplayName("UTCID02 - A: từ chối không ghi lý do")
    void utcid02() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        expectError(null, "Ghi lý do từ chối");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("UTCID03 - B: lý do từ chối chỉ có khoảng trắng")
    void utcid03() {
        atStep(ApprovalStep.MANAGING_BODY);
        loginAs(lanhDaoSo());
        expectError(" ", "Ghi lý do từ chối");
    }

    @Test
    @DisplayName("UTCID04 - A: Hiệu trưởng từ chối ở bước Sở (MSG10)")
    void utcid04() {
        atStep(ApprovalStep.MANAGING_BODY);
        loginAs(hieuTruong());
        expectError("Không còn nhu cầu", "Phiếu đang chờ lãnh đạo Sở duyệt — tài khoản của bạn không thuộc cấp này");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("UTCID05 - N: Phó Giám đốc Sở từ chối → Bị từ chối")
    void utcid05() {
        atStep(ApprovalStep.MANAGING_BODY);
        loginAs(lanhDaoSo());
        workflow.reject(proposal, RESOURCE, "Trùng với đề xuất MS-2027-005");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.REJECTED);
        assertThat(proposal.getRejectReason()).isEqualTo("Trùng với đề xuất MS-2027-005");
    }

    @Test
    @DisplayName("UTCID06 - A: từ chối đề xuất đang Nháp")
    void utcid06() {
        proposal.setStatus(VoucherStatus.DRAFT);
        loginAs(hieuTruong());
        expectError("Không còn nhu cầu", "Phiếu đang ở trạng thái \"nháp\", không từ chối được");
    }

    @Test
    @DisplayName("UTCID07 - B: lý do đúng 5 ký tự → từ chối được")
    void utcid07() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        workflow.reject(proposal, RESOURCE, "Trùng");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.REJECTED);
    }

    @Test
    @DisplayName("UTCID08 - B: lý do 4 ký tự → quá ngắn")
    void utcid08() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        expectError("Trùn", "Lý do tối thiểu 5 ký tự");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.PENDING);
    }

    @Test
    @DisplayName("UTCID09 - A: lý do không có chữ")
    void utcid09() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        expectError("@@@@@", "Lý do phải có chữ, không chứa ký tự điều khiển");
    }
}
