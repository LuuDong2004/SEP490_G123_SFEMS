package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.CS_BA_HUYEN_THANH_QUAN;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.CS_LY_CHINH_THANG;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.NTMK;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.U_HUNG;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.hieuTruong;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.hieuTruongLeQuyDon;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.lanhDaoSo;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.lanhDaoSoHaNoi;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.phoHieuTruongCoSo;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.quanTriVien;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Sheet "approveProposal" — VoucherWorkflow.approve(SchoolVoucher voucher, String resource, String note) trên đề
 * xuất MS-2027-001 (NC-03 duyệt cấp trường, NC-04 duyệt cấp Sở).
 */
class ProposalApproveTest extends ProposalWorkflowTestBase {

    void expectTierError(String stepLabel) {
        assertThatThrownBy(() -> workflow.approve(proposal, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang chờ " + stepLabel + " duyệt — tài khoản của bạn không thuộc cấp này");
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.PENDING);
        verify(events, never()).save(any());
    }

    @Test
    @DisplayName("UTCID01 - N: Hiệu trưởng duyệt → chuyển bước Sở, báo lãnh đạo Sở (MSG09)")
    void utcid01() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        assertThat(workflow.approve(proposal, RESOURCE, "Đồng ý, trình Sở")).isFalse();
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertThat(proposal.getApprovalStep()).isEqualTo(ApprovalStep.MANAGING_BODY);
        verify(events).save(any(VoucherEvent.class));
        assertThat(publishedEvent().getClass().getSimpleName()).isEqualTo("VoucherAwaiting");
    }

    @Test
    @DisplayName("UTCID02 - N: Phó Giám đốc Sở duyệt → Đã duyệt, báo người lập")
    void utcid02() {
        atStep(ApprovalStep.MANAGING_BODY);
        loginAs(lanhDaoSo());
        assertThat(workflow.approve(proposal, RESOURCE, null)).isTrue();
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.APPROVED);
        assertThat(proposal.getApprovalStep()).isNull();
        Object event = publishedEvent();
        assertThat(event.getClass().getSimpleName()).isEqualTo("VoucherApproved");
        assertThat(event).extracting("recipientId").isEqualTo(U_HUNG);
    }

    @Test
    @DisplayName("UTCID03 - A: Hiệu trưởng trường khác duyệt bước trường (MSG10)")
    void utcid03() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruongLeQuyDon());
        expectTierError("lãnh đạo trường");
    }

    @Test
    @DisplayName("UTCID04 - A: lãnh đạo Sở khác (Hà Nội) duyệt bước Sở (MSG10)")
    void utcid04() {
        atStep(ApprovalStep.MANAGING_BODY);
        loginAs(lanhDaoSoHaNoi());
        expectTierError("lãnh đạo Sở");
    }

    @Test
    @DisplayName("UTCID05 - A: Hiệu trưởng duyệt bước Sở (MSG10)")
    void utcid05() {
        atStep(ApprovalStep.MANAGING_BODY);
        loginAs(hieuTruong());
        expectTierError("lãnh đạo Sở");
    }

    @Test
    @DisplayName("UTCID06 - A: quản trị viên không thuộc cấp duyệt nào")
    void utcid06() {
        atStep(ApprovalStep.MANAGING_BODY);
        loginAs(quanTriVien());
        expectTierError("lãnh đạo Sở");
    }

    @Test
    @DisplayName("UTCID07 - A: chưa đăng nhập")
    void utcid07() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(null);
        expectTierError("lãnh đạo trường");
    }

    @Test
    @DisplayName("UTCID08 - A: đề xuất còn Nháp → không duyệt được")
    void utcid08() {
        proposal.setStatus(VoucherStatus.DRAFT);
        loginAs(hieuTruong());
        assertThatThrownBy(() -> workflow.approve(proposal, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang ở trạng thái \"nháp\", không duyệt được");
    }

    @Test
    @DisplayName("UTCID09 - B: trường chưa gán Sở → duyệt cấp trường là bước cuối")
    void utcid09() {
        proposal.setSchool(ProcurementFixtures.school(NTMK, null));
        atStep(ApprovalStep.SCHOOL);
        loginAs(hieuTruong());
        assertThat(workflow.approve(proposal, RESOURCE, null)).isTrue();
        assertThat(proposal.getStatus()).isEqualTo(VoucherStatus.APPROVED);
    }

    @Test
    @DisplayName("UTCID10 - A: đề xuất đã Đã duyệt → không duyệt lại được")
    void utcid10() {
        proposal.setStatus(VoucherStatus.APPROVED);
        loginAs(lanhDaoSo());
        assertThatThrownBy(() -> workflow.approve(proposal, RESOURCE, null))
                .hasMessageContaining("Phiếu đang ở trạng thái \"đã duyệt\", không duyệt được");
    }

    @Test
    @DisplayName("UTCID11 - N: Phó hiệu trưởng cơ sở Lý Chính Thắng duyệt đề xuất của cơ sở đó")
    void utcid11() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(phoHieuTruongCoSo());
        when(campus.touchedCampuses(proposal)).thenReturn(Set.of(CS_LY_CHINH_THANG));
        assertThat(workflow.approve(proposal, RESOURCE, null)).isFalse();
        assertThat(proposal.getApprovalStep()).isEqualTo(ApprovalStep.MANAGING_BODY);
    }

    @Test
    @DisplayName("UTCID12 - A: Phó hiệu trưởng cơ sở Lý Chính Thắng duyệt đề xuất cơ sở Bà Huyện Thanh Quan (MSG10)")
    void utcid12() {
        atStep(ApprovalStep.SCHOOL);
        loginAs(phoHieuTruongCoSo());
        when(campus.touchedCampuses(proposal)).thenReturn(Set.of(CS_BA_HUYEN_THANH_QUAN));
        expectTierError("lãnh đạo trường");
    }
}
