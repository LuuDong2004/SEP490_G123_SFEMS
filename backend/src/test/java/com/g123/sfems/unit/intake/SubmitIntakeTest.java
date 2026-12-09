package com.g123.sfems.unit.intake;

import static com.g123.sfems.unit.intake.IntakeActionFixture.ID;
import static com.g123.sfems.unit.intake.IntakeActionFixture.sheetMessage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.originsource.OriginRule;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.intake.EquipmentIntakeLine;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Sheet submitIntake — EquipmentIntakeService.submit(Long id). */
class SubmitIntakeTest {

    IntakeActionFixture f;
    EquipmentIntake intake;
    EquipmentIntakeLine line;

    @BeforeEach
    void setUp() {
        f = new IntakeActionFixture();
        f.officerNghia();
        intake = f.intake(VoucherStatus.DRAFT);
        line = intake.getLines().get(0);
        f.stored(intake);
    }

    private void assertRefused(String sheetText) {
        assertThatThrownBy(() -> f.service.submit(ID))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage(sheetMessage(sheetText));
    }

    private void noInvoice() {
        intake.setSupplier(null);
        intake.setDocumentNo(null);
        intake.setDocumentDate(null);
    }

    @Test
    @DisplayName("submitIntake UTCID01")
    void utcid01() {
        EquipmentIntake result = f.service.submit(ID);
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertThat(result.getCode()).isEqualTo("NK-79000786-26-0002");
        assertThat(result.getApprovalStep()).isEqualTo(ApprovalStep.SCHOOL);
        // Báo lãnh đạo trường An Nghĩa (Trần Ngọc Tú) — sự kiện chờ duyệt bước trường của trường 786.
        assertThat(f.publishedEvents()).anySatisfy(e -> assertThat(e).startsWith("VoucherAwaiting")
                .contains("code=NK-79000786-26-0002", "step=SCHOOL", "schoolId=786"));
    }

    @Test
    @DisplayName("submitIntake UTCID02")
    void utcid02() {
        intake.setCode("NK-79000786-26-0003");
        intake.setReturnNote("Bổ sung tệp hoá đơn");
        EquipmentIntake result = f.service.submit(ID);
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertThat(result.getCode()).isEqualTo("NK-79000786-26-0003");
        verify(f.numbers, never()).reserve(any(), any(), any());
    }

    @Test
    @DisplayName("submitIntake UTCID03")
    void utcid03() {
        f.chain = List.of();
        EquipmentIntake result = f.service.submit(ID);
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.COMPLETED);
        assertThat(line.getGeneratedCount()).isEqualTo(5);
        verify(f.equipment, times(1)).generateFromIntakeLine(line);
    }

    @Test
    @DisplayName("submitIntake UTCID04")
    void utcid04() {
        intake.setOriginSource(f.origin(OriginRule.KIEM_KE_THUA));
        intake.setSource("inventory_sessions", 77L, "KK-79000786-26-0001");
        noInvoice();
        intake.setFundingSource(null);
        line.setUnitPrice(null);
        f.sourceHead = new ArrayList<>(List.<Object[]>of(new Object[] {IntakeActionFixture.AN_NGHIA, "COMPLETED"}));
        f.sourceRows = new ArrayList<>(List.<Object[]>of(new Object[] {1L, 5L}));
        EquipmentIntake result = f.service.submit(ID);
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.PENDING);
        assertThat(line.getFundingSource()).isEqualTo(FundingSource.UNDETERMINED);
        assertThat(line.getFundingSource().label()).isEqualTo("Chưa xác định nguồn");
    }

    @Test
    @DisplayName("submitIntake UTCID05")
    void utcid05() {
        intake.replaceLines(new ArrayList<>());
        assertRefused("MSG33 Phiếu chưa có dòng nào để ghi tăng");
    }

    @Test
    @DisplayName("submitIntake UTCID06")
    void utcid06() {
        intake.setStatus(VoucherStatus.PENDING);
        intake.setCode("NK-79000786-26-0003");
        intake.setApprovalStep(ApprovalStep.SCHOOL);
        assertRefused("Phiếu đang ở trạng thái \"chờ duyệt\", không trình được");
    }

    @Test
    @DisplayName("submitIntake UTCID07")
    void utcid07() {
        intake.setOriginSource(f.origin(OriginRule.MUA_SAM));
        assertRefused("Nguồn Kế hoạch mua sắm: chọn kế hoạch mua sắm. Hàng tự mua ngoài kế hoạch thì chọn nguồn Trường tự mua sắm");
    }

    @Test
    @DisplayName("submitIntake UTCID08")
    void utcid08() {
        intake.setOriginSource(f.origin(OriginRule.KHAC));
        intake.setOriginNote(null);
        noInvoice();
        assertRefused("MSG34 Nguồn hình thành \"Khác\": ghi rõ là nguồn gì");
    }

    @Test
    @DisplayName("submitIntake UTCID09")
    void utcid09() {
        intake.setSupplier(null);
        assertRefused("MSG51 Hàng mua sắm: nhập nhà cung cấp");
    }

    @Test
    @DisplayName("submitIntake UTCID10")
    void utcid10() {
        intake.setDocumentNo(null);
        assertRefused("MSG51 Hàng mua sắm: nhập số hoá đơn");
    }

    @Test
    @DisplayName("submitIntake UTCID11")
    void utcid11() {
        line.setUnitPrice(null);
        assertRefused("MSG35 Dòng 1 (Máy chiếu (hoặc Màn hình hiển thị)): hàng mua sắm phải có đơn giá lớn hơn 0");
    }

    @Test
    @DisplayName("submitIntake UTCID12")
    void utcid12() {
        line.setUnitPrice(BigDecimal.ZERO);
        assertRefused("MSG35 Dòng 1 (Máy chiếu (hoặc Màn hình hiển thị)): hàng mua sắm phải có đơn giá lớn hơn 0");
    }

    @Test
    @DisplayName("submitIntake UTCID13")
    void utcid13() {
        intake.setFundingSource(null);
        assertRefused("MSG35 Dòng 1 (Máy chiếu (hoặc Màn hình hiển thị)): chọn nguồn kinh phí. Với nguồn hình thành \"Trường tự mua sắm\" chọn được: Ngân sách, Học phí, Nguồn thu sự nghiệp, Quỹ phát triển sự nghiệp, Tài trợ, Nguồn khác");
    }

    @Test
    @DisplayName("submitIntake UTCID14")
    void utcid14() {
        f.attachments = 0;
        assertRefused("MSG51 Đính kèm ít nhất một tệp — hoá đơn hoặc biên bản giao nhận — rồi trình");
    }

    @Test
    @DisplayName("submitIntake UTCID15")
    void utcid15() {
        f.anNghia.setShortCode(null);
        when(f.codes.parts(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
        assertRefused("MSG36 Dòng 1 (Máy chiếu (hoặc Màn hình hiển thị)): chưa sinh được mã thiết bị — trường chưa có mã EMIS hoặc môn của nhóm thiết bị chưa có mã dạy học");
    }

    @Test
    @DisplayName("submitIntake UTCID16")
    void utcid16() {
        f.codesLeft = 4;
        assertRefused("MSG37 Dòng 1 (Máy chiếu (hoặc Màn hình hiển thị)): cần 5 mã thiết bị nhưng bộ mã 79.D2.00.TB.xxx.26 chỉ còn 4. Số thứ tự trong mã có bốn chữ số nên mỗi bộ chứa tối đa 9.999 thiết bị một năm. Tách bớt số lượng sang phiếu khác, hoặc khai mã dạy học của môn cho nhóm thiết bị để nhóm có bộ đếm riêng.");
    }

    @Test
    @DisplayName("submitIntake UTCID17")
    void utcid17() {
        f.countingDraft("Kiểm kê toàn địa bàn năm học 2026-2027", null);
        // Câu báo còn dặn tiếp cách gỡ khoá; bảng test chỉ ghi phần đầu.
        assertThatThrownBy(() -> f.service.submit(ID))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageStartingWith("Đang kiểm kê cả trường theo phiếu kiểm kê nháp \"Kiểm kê toàn địa bàn năm học 2026-2027\" — số liệu đang khoá.");
    }

    @Test
    @DisplayName("submitIntake UTCID18")
    void utcid18() {
        intake.setOriginSource(f.origin(OriginRule.KIEM_KE_THUA));
        noInvoice();
        intake.setFundingSource(null);
        line.setUnitPrice(null);
        assertRefused("Nguồn Kiểm kê thừa: chọn biên bản kiểm kê đã duyệt có thiết bị thừa. Thiết bị có nguồn khác thì chọn đúng nguồn hình thành của nó");
    }

    @Test
    @DisplayName("submitIntake UTCID19")
    void utcid19() {
        f.onlyLine(intake, f.line(intake, f.nacl, 500, 500, f.equipmentRoom, new BigDecimal("2000")));
        // Không đòi hạn sử dụng của hoá chất nữa (30/11/2026).
        assertThat(f.service.submit(ID).getStatus()).isEqualTo(VoucherStatus.PENDING);
    }
}
