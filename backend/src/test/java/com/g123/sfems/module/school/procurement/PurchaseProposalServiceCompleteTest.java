package com.g123.sfems.module.school.procurement;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.g123.sfems.shared.exception.FieldValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Sheet "completeProposal" — PurchaseProposalService.complete(Long id, String note): đề xuất chỉ hoàn tất khi kế
 * hoạch chứa nó được duyệt (NC-06), không hoàn tất bằng tay.
 */
class PurchaseProposalServiceCompleteTest extends PurchaseProposalServiceTestBase {

    static final String MESSAGE = "Đề xuất hoàn tất khi kế hoạch mua sắm chứa nó được duyệt, không hoàn tất bằng tay";

    @Test
    @DisplayName("UTCID01 - A: hoàn tất bằng tay, không ghi chú → bị chặn")
    void utcid01() {
        assertThatThrownBy(() -> service.complete(1L, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage(MESSAGE);
        verify(workflow, never()).complete(any(), anyString(), any());
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("UTCID02 - A: hoàn tất bằng tay, có ghi chú → vẫn bị chặn")
    void utcid02() {
        assertThatThrownBy(() -> service.complete(1L, "Đã nhận đủ 5 máy chiếu"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage(MESSAGE);
        verify(workflow, never()).complete(any(), anyString(), any());
    }
}
