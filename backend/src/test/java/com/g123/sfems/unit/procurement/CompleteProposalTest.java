package com.g123.sfems.unit.procurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Đề xuất mua sắm không hoàn tất bằng tay, {@code PurchaseProposalService.complete}. Số UTCID theo bộ unit test. */
class CompleteProposalTest extends ProposalUnitFixtures {

    private static final String MESSAGE =
            "Đề xuất hoàn tất khi kế hoạch mua sắm chứa nó được duyệt, không hoàn tất bằng tay";

    private PurchaseProposal p;

    @BeforeEach
    void setUp() {
        loginAs(equipmentOfficer());
        p = standardProposal(VoucherStatus.APPROVED);
        serviceFinds(p);
    }

    @Test
    @DisplayName("completeProposal UTCID01")
    void utcid01() {
        assertThatThrownBy(() -> service.complete(1L, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(MESSAGE);
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.APPROVED);
        verify(events, never()).save(any());
    }

    @Test
    @DisplayName("completeProposal UTCID02")
    void utcid02() {
        assertThatThrownBy(() -> service.complete(1L, "Đã nhận đủ 5 máy chiếu"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(MESSAGE);
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.APPROVED);
        verify(events, never()).save(any());
    }
}
