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

/** Huỷ đề xuất mua sắm, {@code PurchaseProposalService.cancel}. Số UTCID theo bộ unit test. */
class CancelProposalTest extends ProposalUnitFixtures {

    @BeforeEach
    void setUp() {
        loginAs(equipmentOfficer());
    }

    @Test
    @DisplayName("cancelProposal UTCID01")
    void utcid01() {
        PurchaseProposal p = standardProposal(VoucherStatus.DRAFT);
        serviceFinds(p);

        PurchaseProposal result = service.cancel(1L, "Đã được tài trợ máy chiếu");

        assertThat(result.getStatus()).isEqualTo(VoucherStatus.CANCELLED);
        assertThat(result.getCancelReason()).isEqualTo("Đã được tài trợ máy chiếu");
        VoucherEvent event = savedEvent();
        assertThat(event.getAction()).isEqualTo(VoucherEvent.Action.CANCEL);
        assertThat(event.getNote()).isEqualTo("Đã được tài trợ máy chiếu");
    }

    @Test
    @DisplayName("cancelProposal UTCID02")
    void utcid02() {
        PurchaseProposal p = standardProposal(VoucherStatus.APPROVED);
        p.setPlan(plan("Kế hoạch mua sắm thiết bị năm 2027"));
        serviceFinds(p);

        assertThatThrownBy(() -> service.cancel(1L, "Không còn nhu cầu"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Đề xuất đang nằm trong kế hoạch \"Kế hoạch mua sắm thiết bị năm 2027\" "
                        + "— Sở phải rút nó khỏi kế hoạch trước");
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.APPROVED);
        verify(events, never()).save(any());
    }

    @Test
    @DisplayName("cancelProposal UTCID03")
    void utcid03() {
        PurchaseProposal p = pendingAt(ApprovalStep.SCHOOL);
        serviceFinds(p);

        assertThatThrownBy(() -> service.cancel(1L, "Không còn nhu cầu"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đang ở trạng thái \"chờ duyệt\", không huỷ được");
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.PENDING);
        verify(events, never()).save(any());
    }

    @Test
    @DisplayName("cancelProposal UTCID04")
    void utcid04() {
        PurchaseProposal p = standardProposal(VoucherStatus.DRAFT);
        serviceFinds(p);

        PurchaseProposal result = service.cancel(1L, null);

        assertThat(result.getStatus()).isEqualTo(VoucherStatus.CANCELLED);
        assertThat(result.getCancelReason()).isNull();
        VoucherEvent event = savedEvent();
        assertThat(event.getAction()).isEqualTo(VoucherEvent.Action.CANCEL);
    }
}
