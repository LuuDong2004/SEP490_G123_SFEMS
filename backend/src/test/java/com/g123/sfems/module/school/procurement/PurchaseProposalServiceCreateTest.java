package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.AN_NGHIA;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.BANG_TUONG_TAC;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.CS_1;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.MAY_CHIEU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.school.facility.Campus;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.procurement.PurchaseProposalLine;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Lập đề xuất mua sắm ở trạng thái nháp, {@code PurchaseProposalService.create}. Ngày đề xuất do hệ thống đặt là 23/11/2026
 * nên năm ngân sách hợp lệ là 2026 đến 2031. Số utcid theo sheet createProposal của bộ unit test.
 */
class PurchaseProposalServiceCreateTest extends PurchaseProposalServiceTestBase {

    static final String REASON = "Phòng Vật lý thiếu máy chiếu so với định mức tối thiểu";
    static final BigDecimal PRICE = new BigDecimal("15500000");

    @BeforeEach
    void setUp() {
        when(catalogs.get(MAY_CHIEU)).thenReturn(ProcurementFixtures.catalog(MAY_CHIEU));
        when(catalogs.get(BANG_TUONG_TAC)).thenReturn(ProcurementFixtures.catalog(BANG_TUONG_TAC));
    }

    static PurchaseProposalApi.LineInput line(Long catalogId, Integer qty) {
        return line(catalogId, null, qty);
    }

    static PurchaseProposalApi.LineInput line(Long catalogId, String name, Integer qty) {
        return new PurchaseProposalApi.LineInput(catalogId == null ? null : new IdRef(catalogId),
                PurchaseProposalLine.Kind.NEW, name, null, qty, PRICE, null, null);
    }

    static PurchaseProposalApi.Request request(Integer budgetYear, String reason, PurchaseProposalApi.LineInput... lines) {
        return new PurchaseProposalApi.Request(new IdRef(AN_NGHIA), null, budgetYear, reason, null,
                lines == null ? null : Arrays.asList(lines), null);
    }

    static PurchaseProposalApi.Request request(Integer budgetYear, PurchaseProposalApi.LineInput... lines) {
        return request(budgetYear, REASON, lines);
    }

    PurchaseProposal create(PurchaseProposalApi.Request req) {
        return service.create(req, new IdRef(AN_NGHIA));
    }

    void expectError(PurchaseProposalApi.Request req, String message) {
        assertThatThrownBy(() -> service.create(req, req.school()))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("UTCID01 - N: đề xuất hợp lệ, năm ngân sách trống → 2027, trạng thái Nháp")
    void utcid01() {
        PurchaseProposal p = create(request(null, line(MAY_CHIEU, 5)));
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(p.getProposalDate()).isEqualTo(ProcurementFixtures.HOM_NAY);
        assertThat(p.getBudgetYear()).isEqualTo(2027);
        assertThat(p.getCode()).isNull();
        assertThat(p.getLines()).hasSize(1);
        PurchaseProposalLine l = p.getLines().get(0);
        assertThat(l.getName()).isEqualTo("Máy chiếu đa năng");
        assertThat(l.getCurrentQuantity()).isEqualTo(3);
        assertThat(l.getRequiredQuantity()).isEqualTo(10);
        verify(repository).persist(p);
    }

    @Test
    @DisplayName("UTCID02 - A: dòng chưa chọn thiết bị (MSG19)")
    void utcid02() {
        expectError(request(null, line(null, 5)), "Dòng 1: chưa chọn thiết bị");
    }

    @Test
    @DisplayName("UTCID03 - B: số lượng = 0 (MSG19)")
    void utcid03() {
        expectError(request(null, line(MAY_CHIEU, 0)), "Dòng 1: số lượng phải lớn hơn 0");
    }

    @Test
    @DisplayName("UTCID04 - B: số lượng = 1 (nhỏ nhất hợp lệ)")
    void utcid04() {
        assertThat(create(request(null, line(MAY_CHIEU, 1))).getLines().get(0).getQuantity()).isEqualTo(1);
    }

    @Test
    @DisplayName("UTCID05 - A: số lượng âm (MSG19)")
    void utcid05() {
        expectError(request(null, line(MAY_CHIEU, -1)), "Dòng 1: số lượng phải lớn hơn 0");
    }

    @Test
    @DisplayName("UTCID06 - A: số lượng null (MSG19)")
    void utcid06() {
        expectError(request(null, line(MAY_CHIEU, null)), "Dòng 1: số lượng phải lớn hơn 0");
    }

    @Test
    @DisplayName("UTCID07 - A: một thiết bị chọn hai lần (MSG18)")
    void utcid07() {
        expectError(request(null, line(MAY_CHIEU, 5), line(MAY_CHIEU, 2)),
                "Thiết bị Máy chiếu đa năng xuất hiện hai lần");
    }

    @Test
    @DisplayName("UTCID08 - B: năm ngân sách = 2026 (bằng năm đề xuất)")
    void utcid08() {
        assertThat(create(request(2026, line(MAY_CHIEU, 5))).getBudgetYear()).isEqualTo(2026);
    }

    @Test
    @DisplayName("UTCID09 - B: năm ngân sách = 2025 (trước năm đề xuất)")
    void utcid09() {
        expectError(request(2025, line(MAY_CHIEU, 5)), "Năm ngân sách phải từ 2026 đến 2031");
    }

    @Test
    @DisplayName("UTCID10 - B: năm ngân sách = 2031 (năm đề xuất + 5)")
    void utcid10() {
        assertThat(create(request(2031, line(MAY_CHIEU, 5))).getBudgetYear()).isEqualTo(2031);
    }

    @Test
    @DisplayName("UTCID11 - B: năm ngân sách = 2032 (quá 5 năm)")
    void utcid11() {
        expectError(request(2032, line(MAY_CHIEU, 5)), "Năm ngân sách phải từ 2026 đến 2031");
    }

    @Test
    @DisplayName("UTCID12 - A: không truyền trường, tài khoản Sở không thuộc trường nào")
    void utcid12() {
        when(principals.current()).thenReturn(Optional.of(ProcurementFixtures.chuyenVienSo()));
        PurchaseProposalApi.Request req = request(null, line(MAY_CHIEU, 5));
        assertThatThrownBy(() -> service.create(req, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Vui lòng chọn trường");
        verify(repository, never()).persist(any());
    }

    @Test
    @DisplayName("UTCID13 - N: không truyền trường → lấy trường của tài khoản; chưa có dòng vẫn lưu nháp")
    void utcid13() {
        when(principals.current()).thenReturn(Optional.of(ProcurementFixtures.canBoThietBi()));
        PurchaseProposal p = service.create(request(null, (PurchaseProposalApi.LineInput[]) null), null);
        assertThat(p.getSchool()).isSameAs(school);
        assertThat(p.getLines()).isEmpty();
        assertThat(p.getStatus()).isEqualTo(VoucherStatus.DRAFT);
    }

    @Test
    @DisplayName("UTCID14 - N: hai thiết bị khác nhau, lý do có khoảng trắng được trim")
    void utcid14() {
        PurchaseProposal p = create(request(2027, "  Bổ sung thiết bị cho 4 phòng học mới  ",
                line(MAY_CHIEU, 5), line(BANG_TUONG_TAC, 2)));
        assertThat(p.getReason()).isEqualTo("Bổ sung thiết bị cho 4 phòng học mới");
        assertThat(p.getLines()).extracting(PurchaseProposalLine::getLineNo).containsExactly(1, 2);
    }

    @Test
    @DisplayName("UTCID15 - N: tài khoản chỉ quản lý cơ sở 1 → đề xuất thuộc cơ sở đó")
    void utcid15() {
        Campus coSo1 = mock(Campus.class);
        when(campus.pinnedCampus()).thenReturn(CS_1);
        when(entityManager.getReference(Campus.class, CS_1)).thenReturn(coSo1);
        assertThat(create(request(null, line(MAY_CHIEU, 5))).getCampus()).isSameAs(coSo1);
    }

    @Test
    @DisplayName("UTCID16 - N: tên thiết bị tự nhập được giữ (đã trim), không lấy tên danh mục")
    void utcid16() {
        PurchaseProposal p = create(request(null, line(MAY_CHIEU, "  Máy chiếu laser 4K  ", 5)));
        assertThat(p.getLines().get(0).getName()).isEqualTo("Máy chiếu laser 4K");
        assertThat(p.getCampus()).isNull();
    }

    @Test
    @DisplayName("Gửi ngày đề xuất 01/01/1951 → bị bỏ qua, ngày đề xuất là ngày hệ thống 23/11/2026")
    void clientProposalDateIsIgnored() {
        PurchaseProposalApi.Request req = new PurchaseProposalApi.Request(new IdRef(AN_NGHIA), LocalDate.of(1951, 1, 1),
                null, REASON, null, Arrays.asList(line(MAY_CHIEU, 5)), null);
        PurchaseProposal p = create(req);
        assertThat(p.getProposalDate()).isEqualTo(ProcurementFixtures.HOM_NAY);
        assertThat(p.getBudgetYear()).isEqualTo(2027);
    }

    @Test
    @DisplayName("Đổi sang thiết bị đã ngừng dùng trong danh mục → báo số dòng, không lưu")
    void inactiveCatalogIsRejected() {
        EquipmentCatalog stopped = ProcurementFixtures.catalog(BANG_TUONG_TAC);
        stopped.setActive(false);
        when(catalogs.get(BANG_TUONG_TAC)).thenReturn(stopped);
        expectError(request(2027, line(MAY_CHIEU, 5), line(BANG_TUONG_TAC, 1)),
                "Dòng 2: thiết bị \"" + stopped.getName() + "\" đã ngừng dùng trong danh mục");
    }

    @Test
    @DisplayName("Số lượng 10.001 → báo số dòng, tối đa 10.000")
    void quantityOverMax() {
        expectError(request(2027, line(MAY_CHIEU, 10_001)), "Dòng 1: số lượng tối đa 10.000");
    }

    @Test
    @DisplayName("Số lượng 0 → MSG19 nêu số dòng")
    void quantityZero() {
        expectError(request(2027, line(MAY_CHIEU, 0)), "Dòng 1: số lượng phải lớn hơn 0");
    }
}
