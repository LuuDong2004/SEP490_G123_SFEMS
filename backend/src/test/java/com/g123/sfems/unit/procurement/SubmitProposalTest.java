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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** submitProposal — PurchaseProposalService.submit(id), vòng duyệt thật (trường → Sở). */
class SubmitProposalTest extends ProposalUnitFixtures {

    @BeforeEach
    void setUp() {
        loginAs(equipmentOfficer());
    }

    private PurchaseProposal draft() {
        return standardProposal(VoucherStatus.DRAFT);
    }

    private void assertSubmitted(PurchaseProposal p) {
        assertThat(p.getCode()).isEqualTo(CODE);
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertThat(p.getApprovalStep()).isEqualTo(ApprovalStep.SCHOOL);
        VoucherEvent event = savedEvent();
        assertThat(event.getAction()).isEqualTo(VoucherEvent.Action.SUBMIT);
    }

    private void assertNotSubmitted(PurchaseProposal p) {
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        verify(events, never()).save(any());
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("submitProposal UTCID01")
    void utcid01() {
        PurchaseProposal p = draft();
        serviceFinds(p);

        PurchaseProposal result = service.submit(1L);

        assertSubmitted(result);
    }

    @Test
    @DisplayName("submitProposal UTCID02")
    void utcid02() {
        PurchaseProposal p = proposal(VoucherStatus.DRAFT);
        serviceFinds(p);

        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Đề xuất chưa có dòng nào");
        assertNotSubmitted(p);
    }

    @Test
    @DisplayName("submitProposal UTCID03")
    void utcid03() {
        PurchaseProposal p = draft();
        p.setReason(null);
        serviceFinds(p);

        // MSG21: Chưa nhập lý do đề xuất
        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("lý do đề xuất");
        assertNotSubmitted(p);
    }

    @Test
    @DisplayName("submitProposal UTCID04")
    void utcid04() {
        PurchaseProposal p = proposal(VoucherStatus.DRAFT, line(1, projector, 1, null));
        serviceFinds(p);

        PurchaseProposal result = service.submit(1L);

        assertSubmitted(result);
    }

    @Test
    @DisplayName("submitProposal UTCID05")
    void utcid05() {
        PurchaseProposal p = proposal(VoucherStatus.DRAFT, line(1, projector, 5, null), line(2, projector, 1, null));
        serviceFinds(p);

        // MSG18: Máy chiếu đa năng chọn hai lần
        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Máy chiếu đa năng")
                .hasMessageContaining("hai lần");
        assertNotSubmitted(p);
    }

    @Test
    @DisplayName("submitProposal UTCID06")
    void utcid06() {
        PurchaseProposal p = draft();
        p.setBudgetYear(2032);
        serviceFinds(p);

        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Năm ngân sách phải từ 2026 đến 2031");
        assertNotSubmitted(p);
    }

    @Test
    @DisplayName("submitProposal UTCID07")
    void utcid07() {
        PurchaseProposal p = proposal(VoucherStatus.DRAFT, line(1, projector, 5, null));
        serviceFinds(p);

        PurchaseProposal result = service.submit(1L);

        assertSubmitted(result);
    }

    @Test
    @DisplayName("submitProposal UTCID08")
    void utcid08() {
        PurchaseProposal p = draft();
        p.setBudgetYear(2025);
        serviceFinds(p);

        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Năm ngân sách phải từ 2026 đến 2031");
        assertNotSubmitted(p);
    }

    @Test
    @DisplayName("submitProposal UTCID09")
    void utcid09() {
        PurchaseProposal p = standardProposal(VoucherStatus.PENDING);
        p.setApprovalStep(ApprovalStep.SCHOOL);
        serviceFinds(p);

        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang ở trạng thái \"chờ duyệt\", không trình được");
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.PENDING);
        verify(events, never()).save(any());
    }

    @Test
    @DisplayName("submitProposal UTCID10")
    void utcid10() {
        school = school(SCHOOL_ID, "THPT Nguyễn Thị Minh Khai", null);
        PurchaseProposal p = draft();
        serviceFinds(p);

        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(
                        "Trường chưa được gán Sở quản lý, đề xuất không trình lên Sở được. Liên hệ quản trị viên.");
        assertNotSubmitted(p);
    }

    @Test
    @DisplayName("submitProposal UTCID11")
    void utcid11() {
        PurchaseProposal p = draft();
        p.setBudgetYear(null);
        serviceFinds(p);

        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Vui lòng nhập năm ngân sách trước khi trình");
        assertNotSubmitted(p);
    }

    @Test
    @DisplayName("submitProposal UTCID12")
    void utcid12() {
        school = school(SCHOOL_ID, "THPT Nguyễn Thị Minh Khai", null);
        PurchaseProposal p = draft();
        serviceFinds(p);

        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(
                        "Trường chưa được gán Sở quản lý, đề xuất không trình lên Sở được. Liên hệ quản trị viên.");
        assertNotSubmitted(p);
    }
}
