package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.MAY_CHIEU;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.SO_HCM;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.catalog;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.line;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.plan;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.proposal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Huỷ đề xuất mua sắm, {@code PurchaseProposalService.cancel}. Số utcid theo sheet cancelProposal của bộ unit test. */
class PurchaseProposalServiceCancelTest extends PurchaseProposalServiceTestBase {

    PurchaseProposal draft;

    @BeforeEach
    void setUp() {
        draft = proposal(1L, school, VoucherStatus.DRAFT, line(11L, catalog(MAY_CHIEU), 5, null));
        doReturn(draft).when(service).writable(1L);
    }

    @Test
    @DisplayName("UTCID01 - N: đề xuất nháp chưa vào kế hoạch → huỷ được")
    void utcid01() {
        assertThat(service.cancel(1L, "Đã được tài trợ máy chiếu")).isSameAs(draft);
        verify(workflow).cancel(draft, PurchaseProposalService.RESOURCE, "Đã được tài trợ máy chiếu");
        verify(repository).persist(draft);
    }

    @Test
    @DisplayName("UTCID02 - A: đề xuất đang nằm trong kế hoạch → không huỷ được")
    void utcid02() {
        draft.setStatus(VoucherStatus.APPROVED);
        draft.setPlan(plan(1L, SO_HCM, ProcurementPlan.Status.DRAFT));
        assertThatThrownBy(() -> service.cancel(1L, "Không còn nhu cầu"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Đề xuất đang nằm trong kế hoạch \"Kế hoạch mua sắm thiết bị năm 2027\""
                        + " — Sở phải rút nó khỏi kế hoạch trước");
        verify(workflow, never()).cancel(any(), anyString(), any());
    }

    @Test
    @DisplayName("UTCID03 - A: đề xuất đã trình (Chờ duyệt) → không huỷ được")
    void utcid03() {
        draft.setStatus(VoucherStatus.PENDING);
        doThrow(new FieldValidationException("status", "Phiếu đang ở trạng thái \"chờ duyệt\", không huỷ được"))
                .when(workflow).cancel(draft, PurchaseProposalService.RESOURCE, "Không còn nhu cầu");
        assertThatThrownBy(() -> service.cancel(1L, "Không còn nhu cầu")).hasMessageContaining("không huỷ được");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("UTCID04 - B: lý do huỷ null vẫn huỷ được (lý do không bắt buộc)")
    void utcid04() {
        service.cancel(1L, null);
        verify(workflow).cancel(draft, PurchaseProposalService.RESOURCE, null);
    }
}
