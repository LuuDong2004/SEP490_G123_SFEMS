package com.g123.sfems.unit.intake;

import static com.g123.sfems.unit.intake.IntakeActionFixture.ID;
import static com.g123.sfems.unit.intake.IntakeActionFixture.NOT_FOUND;
import static com.g123.sfems.unit.intake.IntakeActionFixture.TODAY;
import static com.g123.sfems.unit.intake.IntakeActionFixture.sheetMessage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.intake.EquipmentIntakeLine;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Duyệt phiếu ghi tăng, {@code EquipmentIntakeService.approve}. Số UTCID theo sheet approveIntake của bộ unit test. */
class ApproveIntakeTest {

    static final List<String> SERIALS = List.of("X4YK620001", "X4YK620002", "X4YK620003", "X4YK620004", "X4YK620005");

    IntakeActionFixture f;
    EquipmentIntake intake;
    EquipmentIntakeLine line;

    @BeforeEach
    void setUp() {
        f = new IntakeActionFixture();
        f.leaderTu();
        intake = f.intake(VoucherStatus.PENDING);
        intake.setIntakeDate(TODAY.minusDays(2));
        line = intake.getLines().get(0);
        line.setSerialList(SERIALS);
        f.stored(intake);
    }

    private void assertCompleted(EquipmentIntake result) {
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.COMPLETED);
        assertThat(result.getIntakeDate()).isEqualTo(TODAY);
    }

    private VoucherEvent approveEvent() {
        return f.recordedEvents().stream().filter(e -> e.getAction() == VoucherEvent.Action.APPROVE).findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("approveIntake UTCID01")
    void utcid01() {
        EquipmentIntake result = f.service.approve(ID, "Đồng ý ghi tăng");
        assertCompleted(result);
        assertThat(line.getGeneratedCount()).isEqualTo(5);
        verify(f.equipment, times(1)).generateFromIntakeLine(line);
        // Người trình phiếu nhận được thông báo.
        assertThat(f.publishedEvents()).anySatisfy(e -> assertThat(e).startsWith("VoucherApproved")
                .contains("recipientId=" + IntakeActionFixture.NGHIA));
    }

    @Test
    @DisplayName("approveIntake UTCID02")
    void utcid02() {
        EquipmentIntakeLine nacl = f.onlyLine(intake, f.line(intake, f.nacl, 500, 500, null, new BigDecimal("2000")));
        nacl.setExpiryDate(TODAY.plusYears(2));
        EquipmentIntake result = f.service.approve(ID, "Đồng ý ghi tăng");
        assertCompleted(result);
        assertThat(nacl.getRoom()).isSameAs(f.storeroom);
        assertThat(nacl.getRoom().getName()).isEqualTo("Nhà kho");
        assertThat(nacl.getGeneratedCount()).isEqualTo(500);
        verify(f.equipment, times(1)).generateLotFromIntakeLine(nacl);
    }

    @Test
    @DisplayName("approveIntake UTCID03")
    void utcid03() {
        line.setReceivedQuantity(0);
        line.setVarianceReason("Hàng chưa về");
        line.setSerialList(List.of());
        EquipmentIntake result = f.service.approve(ID, "Đồng ý ghi tăng");
        assertCompleted(result);
        assertThat(line.getRoom()).isSameAs(f.equipmentRoom);
        assertThat(line.getGeneratedCount()).isZero();
        verify(f.equipment, never()).generateFromIntakeLine(any());
        verify(f.equipment, never()).generateLotFromIntakeLine(any());
    }

    @Test
    @DisplayName("approveIntake UTCID04")
    void utcid04() {
        EquipmentIntake result = f.service.approve(ID, "   ");
        assertCompleted(result);
        assertThat(approveEvent().getNote()).isNull();
    }

    @Test
    @DisplayName("approveIntake UTCID05")
    void utcid05() {
        EquipmentIntake result = f.service.approve(ID, null);
        assertCompleted(result);
        assertThat(approveEvent().getNote()).isNull();
    }

    @Test
    @DisplayName("approveIntake UTCID06")
    void utcid06() {
        f.leaderNam();
        assertThatThrownBy(() -> f.service.approve(ID, "Đồng ý ghi tăng"))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(NOT_FOUND);
    }

    @Test
    @DisplayName("approveIntake UTCID07")
    void utcid07() {
        intake.setStatus(VoucherStatus.DRAFT);
        intake.setCode(null);
        intake.setApprovalStep(null);
        intake.setSubmittedById(null);
        assertThatThrownBy(() -> f.service.approve(ID, "Đồng ý ghi tăng"))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(NOT_FOUND);
    }

    @Test
    @DisplayName("approveIntake UTCID08")
    void utcid08() {
        intake.setStatus(VoucherStatus.COMPLETED);
        intake.setApprovalStep(null);
        assertThatThrownBy(() -> f.service.approve(ID, "Đồng ý ghi tăng"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage("Phiếu đang ở trạng thái \"hoàn tất\", không duyệt được");
    }

    @Test
    @DisplayName("approveIntake UTCID09")
    void utcid09() {
        f.codesLeft = 4;
        assertThatThrownBy(() -> f.service.approve(ID, "Đồng ý ghi tăng"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage(sheetMessage("MSG37 Dòng 1 (Máy chiếu (hoặc Màn hình hiển thị)): cần 5 mã thiết bị nhưng bộ mã 79.D2.00.TB.xxx.26 chỉ còn 4. Số thứ tự trong mã có bốn chữ số nên mỗi bộ chứa tối đa 9.999 thiết bị một năm. Tách bớt số lượng sang phiếu khác, hoặc khai mã dạy học cho môn của thiết bị để môn đó có bộ đếm riêng."));
    }

    @Test
    @DisplayName("approveIntake UTCID10")
    void utcid10() {
        doReturn(Optional.of("79.D2.00.TB.0001.25")).when(f.equipment)
                .serialHolder(eq(IntakeActionFixture.AN_NGHIA), eq("X4YK620001"), any());
        assertThatThrownBy(() -> f.service.approve(ID, "Đồng ý ghi tăng"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage("Dòng 1 (Máy chiếu (hoặc Màn hình hiển thị)): số serial X4YK620001 đã có ở thiết bị 79.D2.00.TB.0001.25");
    }

    @Test
    @DisplayName("approveIntake UTCID11")
    void utcid11() {
        f.countingDraft("Kiểm kê Phòng thiết bị giáo dục", "Phòng thiết bị giáo dục");
        assertThatThrownBy(() -> f.service.approve(ID, "Đồng ý ghi tăng"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageStartingWith("Đang kiểm kê phòng Phòng thiết bị giáo dục theo phiếu kiểm kê nháp \"Kiểm kê Phòng thiết bị giáo dục\" — số liệu đang khoá.");
    }
}
