package com.g123.sfems.unit.procurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.facility.Campus;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.procurement.PurchaseProposalLine;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.school.procurement.PurchaseProposalApi;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** createProposal — PurchaseProposalService.create(request, school). */
class CreateProposalTest extends ProposalUnitFixtures {

    private static final IdRef SCHOOL_REF = new IdRef(SCHOOL_ID);

    @BeforeEach
    void setUp() {
        loginAs(equipmentOfficer());
    }

    private static PurchaseProposalApi.LineInput lineInput(Long catalogId, Integer quantity, String name) {
        return new PurchaseProposalApi.LineInput(catalogId == null ? null : new IdRef(catalogId),
                PurchaseProposalLine.Kind.NEW, name, null, quantity, PROJECTOR_PRICE, null, null);
    }

    private static PurchaseProposalApi.Request request(Integer budgetYear, String reason,
            List<PurchaseProposalApi.LineInput> lines) {
        return new PurchaseProposalApi.Request(SCHOOL_REF, PROPOSAL_DATE, budgetYear, reason, null, lines, null);
    }

    private static PurchaseProposalApi.Request oneLine(Integer budgetYear, Long catalogId, Integer quantity) {
        return request(budgetYear, REASON, List.of(lineInput(catalogId, quantity, null)));
    }

    @Test
    @DisplayName("createProposal UTCID01")
    void utcid01() {
        PurchaseProposal p = service.create(oneLine(null, 11L, 5), SCHOOL_REF);

        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getBudgetYear()).isEqualTo(2027);
        assertThat(p.getCode()).isNull();
        assertThat(p.getLines()).hasSize(1);
        PurchaseProposalLine line = p.getLines().get(0);
        assertThat(line.getName()).isEqualTo("Máy chiếu đa năng");
        assertThat(line.getCurrentQuantity()).isEqualTo(3);
        assertThat(line.getRequiredQuantity()).isEqualTo(10);
        verify(repository).persist(p);
    }

    @Test
    @DisplayName("createProposal UTCID02")
    void utcid02() {
        assertThatThrownBy(() -> service.create(oneLine(null, null, 5), SCHOOL_REF))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Dòng 1: chưa chọn thiết bị");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("createProposal UTCID03")
    void utcid03() {
        assertThatThrownBy(() -> service.create(oneLine(null, 11L, 0), SCHOOL_REF))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Dòng 1: số lượng phải lớn hơn 0");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("createProposal UTCID04")
    void utcid04() {
        PurchaseProposal p = service.create(oneLine(null, 11L, 1), SCHOOL_REF);

        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getLines()).hasSize(1);
        assertThat(p.getLines().get(0).getQuantity()).isEqualTo(1);
    }

    @Test
    @DisplayName("createProposal UTCID05")
    void utcid05() {
        assertThatThrownBy(() -> service.create(oneLine(null, 11L, -1), SCHOOL_REF))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Dòng 1: số lượng phải lớn hơn 0");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("createProposal UTCID06")
    void utcid06() {
        assertThatThrownBy(() -> service.create(oneLine(null, 11L, null), SCHOOL_REF))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Dòng 1: số lượng phải lớn hơn 0");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("createProposal UTCID07")
    void utcid07() {
        PurchaseProposalApi.Request req = request(null, REASON,
                List.of(lineInput(11L, 5, null), lineInput(11L, 2, null)));

        // MSG18: Máy chiếu đa năng chọn hai lần
        assertThatThrownBy(() -> service.create(req, SCHOOL_REF))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Máy chiếu đa năng")
                .hasMessageContaining("hai lần");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("createProposal UTCID08")
    void utcid08() {
        PurchaseProposal p = service.create(oneLine(2026, 11L, 5), SCHOOL_REF);

        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getBudgetYear()).isEqualTo(2026);
    }

    @Test
    @DisplayName("createProposal UTCID09")
    void utcid09() {
        assertThatThrownBy(() -> service.create(oneLine(2025, 11L, 5), SCHOOL_REF))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Năm ngân sách phải từ 2026 đến 2031");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("createProposal UTCID10")
    void utcid10() {
        PurchaseProposal p = service.create(oneLine(2031, 11L, 5), SCHOOL_REF);

        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getBudgetYear()).isEqualTo(2031);
    }

    @Test
    @DisplayName("createProposal UTCID11")
    void utcid11() {
        assertThatThrownBy(() -> service.create(oneLine(2032, 11L, 5), SCHOOL_REF))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Năm ngân sách phải từ 2026 đến 2031");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("createProposal UTCID12")
    void utcid12() {
        loginAs(hcmSpecialist());
        PurchaseProposalApi.Request req = new PurchaseProposalApi.Request(null, PROPOSAL_DATE, null, REASON, null,
                List.of(lineInput(11L, 5, null)), null);

        assertThatThrownBy(() -> service.create(req, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Vui lòng chọn trường");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("createProposal UTCID13")
    void utcid13() {
        PurchaseProposalApi.Request req = new PurchaseProposalApi.Request(null, PROPOSAL_DATE, null, REASON, null,
                null, null);

        PurchaseProposal p = service.create(req, null);

        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getSchool()).isSameAs(school);
        assertThat(p.getSchool().getName()).isEqualTo("THPT Nguyễn Thị Minh Khai");
        assertThat(p.getLines()).isEmpty();
    }

    @Test
    @DisplayName("createProposal UTCID14")
    void utcid14() {
        PurchaseProposalApi.Request req = request(2027, "  Bổ sung thiết bị cho 4 phòng học mới  ",
                List.of(lineInput(11L, 5, null), lineInput(12L, 2, null)));

        PurchaseProposal p = service.create(req, SCHOOL_REF);

        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getBudgetYear()).isEqualTo(2027);
        assertThat(p.getReason()).isEqualTo("Bổ sung thiết bị cho 4 phòng học mới");
        assertThat(p.getLines()).hasSize(2);
        assertThat(p.getLines().get(0).getCatalog().getId()).isEqualTo(11L);
        assertThat(p.getLines().get(1).getCatalog().getId()).isEqualTo(12L);
        assertThat(p.getLines().get(1).getQuantity()).isEqualTo(2);
    }

    @Test
    @DisplayName("createProposal UTCID15")
    void utcid15() {
        loginAs(equipmentOfficerOfCampus(LY_CHINH_THANG));
        Campus lyChinhThang = mock(Campus.class);
        when(campus.pinnedCampus()).thenReturn(LY_CHINH_THANG);
        when(entityManager.getReference(Campus.class, LY_CHINH_THANG)).thenReturn(lyChinhThang);

        PurchaseProposal p = service.create(oneLine(null, 11L, 5), SCHOOL_REF);

        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getCampus()).isSameAs(lyChinhThang);
    }

    @Test
    @DisplayName("createProposal UTCID16")
    void utcid16() {
        PurchaseProposalApi.Request req = request(null, REASON, List.of(lineInput(11L, 5, "  Máy chiếu laser 4K  ")));

        PurchaseProposal p = service.create(req, SCHOOL_REF);

        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getLines().get(0).getName()).isEqualTo("Máy chiếu laser 4K");
    }
}
