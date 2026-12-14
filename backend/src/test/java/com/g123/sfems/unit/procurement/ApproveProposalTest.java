package com.g123.sfems.unit.procurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Duyệt đề xuất mua sắm qua cấp trường rồi cấp Sở, {@code VoucherWorkflow.approve}. Số UTCID theo bộ unit test. */
class ApproveProposalTest extends ProposalUnitFixtures {

    private static final String SCHOOL_TIER = "Phiếu đang chờ lãnh đạo trường duyệt";
    private static final String BODY_TIER = "Phiếu đang chờ lãnh đạo Sở duyệt";
    private static final String NOT_IN_TIER = "không thuộc cấp này";

    private void assertNoApprovalLog() {
        verify(events, never()).save(any());
        verify(publisher, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("approveProposal UTCID01")
    void utcid01() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        boolean last = workflow.approve(p, RESOURCE, "Đồng ý, trình Sở");

        assertThat(last).isFalse();
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertThat(p.getApprovalStep()).isEqualTo(ApprovalStep.MANAGING_BODY);
        VoucherEvent event = savedEvent();
        assertThat(event.getAction()).isEqualTo(VoucherEvent.Action.APPROVE);
        assertThat(event.getNote()).isEqualTo("Đồng ý, trình Sở");
        Object awaiting = publishedEvent("VoucherAwaiting");
        assertThat(field(awaiting, "step")).isEqualTo(ApprovalStep.MANAGING_BODY);
        assertThat(field(awaiting, "voucherId")).isEqualTo(1L);
    }

    @Test
    @DisplayName("approveProposal UTCID02")
    void utcid02() {
        loginAs(hcmDeputyDirector());
        PurchaseProposal p = pendingAt(ApprovalStep.MANAGING_BODY);

        boolean last = workflow.approve(p, RESOURCE, null);

        assertThat(last).isTrue();
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.APPROVED);
        assertThat(p.getApprovalStep()).isNull();
        assertThat(savedEvent().getAction()).isEqualTo(VoucherEvent.Action.APPROVE);
        Object approved = publishedEvent("VoucherApproved");
        assertThat(field(approved, "recipientId")).isEqualTo(HUNG_ID);
    }

    @Test
    @DisplayName("approveProposal UTCID03")
    void utcid03() {
        loginAs(principalOfOtherSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        assertThatThrownBy(() -> workflow.approve(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(SCHOOL_TIER)
                .hasMessageContaining(NOT_IN_TIER);
        assertThat(p.getApprovalStep()).isEqualTo(ApprovalStep.SCHOOL);
        assertNoApprovalLog();
    }

    @Test
    @DisplayName("approveProposal UTCID04")
    void utcid04() {
        loginAs(hanoiDeputyDirector());
        PurchaseProposal p = pendingAt(ApprovalStep.MANAGING_BODY);

        assertThatThrownBy(() -> workflow.approve(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BODY_TIER)
                .hasMessageContaining(NOT_IN_TIER);
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertNoApprovalLog();
    }

    @Test
    @DisplayName("approveProposal UTCID05")
    void utcid05() {
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.MANAGING_BODY);

        assertThatThrownBy(() -> workflow.approve(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BODY_TIER)
                .hasMessageContaining(NOT_IN_TIER);
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertNoApprovalLog();
    }

    @Test
    @DisplayName("approveProposal UTCID06")
    void utcid06() {
        loginAs(admin());
        PurchaseProposal p = pendingAt(ApprovalStep.MANAGING_BODY);

        assertThatThrownBy(() -> workflow.approve(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BODY_TIER)
                .hasMessageContaining(NOT_IN_TIER);
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertNoApprovalLog();
    }

    @Test
    @DisplayName("approveProposal UTCID07")
    void utcid07() {
        loginAs(null);
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        assertThatThrownBy(() -> workflow.approve(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(SCHOOL_TIER)
                .hasMessageContaining(NOT_IN_TIER);
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertNoApprovalLog();
    }

    @Test
    @DisplayName("approveProposal UTCID08")
    void utcid08() {
        loginAs(principalOfSchool());
        PurchaseProposal p = standardProposal(VoucherStatus.DRAFT);

        assertThatThrownBy(() -> workflow.approve(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang ở trạng thái \"nháp\", không duyệt được");
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        verify(events, never()).save(any());
    }

    @Test
    @DisplayName("approveProposal UTCID09")
    void utcid09() {
        school = school(SCHOOL_ID, "THPT Nguyễn Thị Minh Khai", null);
        loginAs(principalOfSchool());
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);

        boolean last = workflow.approve(p, RESOURCE, null);

        assertThat(last).isTrue();
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.APPROVED);
        assertThat(p.getApprovalStep()).isNull();
        assertThat(savedEvent().getAction()).isEqualTo(VoucherEvent.Action.APPROVE);
    }

    @Test
    @DisplayName("approveProposal UTCID10")
    void utcid10() {
        loginAs(hcmDeputyDirector());
        PurchaseProposal p = standardProposal(VoucherStatus.APPROVED);

        assertThatThrownBy(() -> workflow.approve(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang ở trạng thái \"đã duyệt\", không duyệt được");
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.APPROVED);
        verify(events, never()).save(any());
    }

    @Test
    @DisplayName("approveProposal UTCID11")
    void utcid11() {
        loginAs(vicePrincipalOfCampus(LY_CHINH_THANG));
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);
        when(campus.touchedCampuses(p)).thenReturn(Set.of(LY_CHINH_THANG));

        boolean last = workflow.approve(p, RESOURCE, null);

        assertThat(last).isFalse();
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertThat(p.getApprovalStep()).isEqualTo(ApprovalStep.MANAGING_BODY);
        assertThat(savedEvent().getAction()).isEqualTo(VoucherEvent.Action.APPROVE);
    }

    @Test
    @DisplayName("approveProposal UTCID12")
    void utcid12() {
        loginAs(vicePrincipalOfCampus(LY_CHINH_THANG));
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);
        when(campus.touchedCampuses(p)).thenReturn(Set.of(BA_HUYEN_THANH_QUAN));

        assertThatThrownBy(() -> workflow.approve(p, RESOURCE, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(SCHOOL_TIER)
                .hasMessageContaining(NOT_IN_TIER);
        assertThat(p.getApprovalStep()).isEqualTo(ApprovalStep.SCHOOL);
        assertNoApprovalLog();
    }
}
