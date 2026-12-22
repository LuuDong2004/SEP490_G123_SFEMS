package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.BANG_TUONG_TAC;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.MAY_CHIEU;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.AN_NGHIA;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.catalog;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.line;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.proposal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Trình đề xuất mua sắm, {@code PurchaseProposalService.submit}. Số utcid theo sheet submitProposal của bộ unit test.
 */
class PurchaseProposalServiceSubmitTest extends PurchaseProposalServiceTestBase {

    EquipmentCatalog projector = catalog(MAY_CHIEU);
    EquipmentCatalog board = catalog(BANG_TUONG_TAC);
    PurchaseProposal draft;

    @BeforeEach
    void setUp() {
        draft = proposal(1L, school, VoucherStatus.DRAFT,
                line(11L, projector, 5, new BigDecimal("15500000")),
                line(12L, board, 2, new BigDecimal("42000000")));
        draft.setReason("Phòng Vật lý thiếu máy chiếu so với định mức tối thiểu");
        doReturn(draft).when(service).writable(1L);
    }

    void expectError(String message) {
        assertThatThrownBy(() -> service.submit(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(workflow, never()).submit(any(), any());
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("UTCID01 - N: đề xuất 2 dòng, có lý do → chuyển sang luồng duyệt")
    void utcid01() {
        when(workflow.submit(draft, PurchaseProposalService.RESOURCE)).thenReturn(false);
        assertThat(service.submit(1L)).isSameAs(draft);
        verify(workflow).submit(draft, PurchaseProposalService.RESOURCE);
        verify(repository).persist(draft);
    }

    @Test
    @DisplayName("UTCID02 - A: chưa có dòng nào (MSG20)")
    void utcid02() {
        draft.replaceLines(List.of());
        expectError("Đề xuất chưa có dòng nào");
    }

    @Test
    @DisplayName("UTCID03 - A: chưa nhập lý do đề xuất (MSG21)")
    void utcid03() {
        draft.setReason(null);
        expectError("Vui lòng nhập lý do đề xuất trước khi trình");
    }

    @Test
    @DisplayName("UTCID04 - B: đúng 1 dòng (số dòng nhỏ nhất)")
    void utcid04() {
        draft.replaceLines(List.of(line(11L, projector, 1, null)));
        service.submit(1L);
        verify(workflow).submit(draft, PurchaseProposalService.RESOURCE);
    }

    @Test
    @DisplayName("UTCID05 - A: hai dòng cùng thiết bị (MSG18)")
    void utcid05() {
        draft.replaceLines(List.of(line(11L, projector, 5, null), line(12L, projector, 1, null)));
        expectError("Thiết bị Máy chiếu đa năng xuất hiện hai lần");
    }

    @Test
    @DisplayName("UTCID06 - B: năm ngân sách 2032 (quá 5 năm)")
    void utcid06() {
        draft.setBudgetYear(2032);
        expectError("Năm ngân sách phải từ 2026 đến 2031");
    }

    @Test
    @DisplayName("UTCID07 - N: dòng không có giá tham khảo vẫn trình được")
    void utcid07() {
        draft.replaceLines(List.of(line(11L, projector, 5, null)));
        service.submit(1L);
        verify(workflow).submit(draft, PurchaseProposalService.RESOURCE);
    }

    @Test
    @DisplayName("UTCID08 - A: năm ngân sách 2025 (trước năm đề xuất)")
    void utcid08() {
        draft.setBudgetYear(2025);
        expectError("Năm ngân sách phải từ 2026 đến 2031");
    }

    @Test
    @DisplayName("Kiểm tra bổ sung khi trình chặn lại (ProposalSubmitGuard)")
    void guardStopsSubmit() {
        ProposalSubmitGuard guard = mock(ProposalSubmitGuard.class);
        doThrow(new FieldValidationException("schoolYear", "Năm học 2026-2027 chưa chốt")).when(guard)
                .beforeSubmit(anyLong(), anyLong());
        service.setSubmitGuards(List.of(guard));
        expectError("Năm học 2026-2027 chưa chốt");
        verify(guard).beforeSubmit(1L, AN_NGHIA);
    }

    @Test
    @DisplayName("UTCID09 - A: đề xuất đang Chờ duyệt → không trình lại được")
    void utcid09() {
        draft.setStatus(VoucherStatus.PENDING);
        when(workflow.submit(draft, PurchaseProposalService.RESOURCE))
                .thenThrow(new FieldValidationException("status", "Phiếu đang ở trạng thái \"chờ duyệt\", không trình được"));
        assertThatThrownBy(() -> service.submit(1L)).hasMessageContaining("không trình được");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("UTCID10 - B: năm ngân sách 2031 (năm đề xuất + 5)")
    void utcid10() {
        draft.setBudgetYear(2031);
        service.submit(1L);
        verify(workflow).submit(draft, PurchaseProposalService.RESOURCE);
        verify(repository).persist(draft);
    }

    @Test
    @DisplayName("Vòng duyệt báo đã duyệt ngay khi trình thì vẫn lưu đề xuất")
    void submitApprovedAtOnce() {
        when(workflow.submit(draft, PurchaseProposalService.RESOURCE)).thenReturn(true);
        service.submit(1L);
        verify(repository).persist(draft);
    }

    @Test
    @DisplayName("UTCID11 - A: chưa nhập năm ngân sách")
    void utcid11() {
        draft.setBudgetYear(null);
        expectError("Vui lòng nhập năm ngân sách trước khi trình");
    }

    @Test
    @DisplayName("UTCID12 - A: trường chưa được gán Sở quản lý")
    void utcid12() {
        draft.setSchool(ProcurementFixtures.school(AN_NGHIA, null));
        expectError("Trường chưa được gán Sở quản lý, đề xuất không trình lên Sở được");
    }
}
