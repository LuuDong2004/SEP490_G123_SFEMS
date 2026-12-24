package com.g123.sfems.unit.intake;

import static com.g123.sfems.unit.intake.IntakeActionFixture.ID;
import static com.g123.sfems.unit.intake.IntakeActionFixture.NOT_FOUND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Từ chối phiếu ghi tăng, {@code EquipmentIntakeService.reject}. Số UTCID theo sheet rejectIntake của bộ unit test. */
class RejectIntakeTest {

    IntakeActionFixture f;
    EquipmentIntake intake;

    @BeforeEach
    void setUp() {
        f = new IntakeActionFixture();
        f.leaderTu();
        intake = f.intake(VoucherStatus.PENDING);
        f.stored(intake);
    }

    @Test
    @DisplayName("rejectIntake UTCID01")
    void utcid01() {
        EquipmentIntake result = f.service.reject(ID, "Hàng không đúng hợp đồng");
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.REJECTED);
        verify(f.equipment, never()).generateFromIntakeLine(any());
        verify(f.equipment, never()).generateLotFromIntakeLine(any());
        assertThat(f.publishedEvents()).anySatisfy(e -> assertThat(e).startsWith("VoucherDecided")
                .contains("REJECTED", "recipientId=" + IntakeActionFixture.NGHIA));
    }

    @Test
    @DisplayName("rejectIntake UTCID02")
    void utcid02() {
        assertThatThrownBy(() -> f.service.reject(ID, null))
                .isInstanceOf(FieldValidationException.class).hasMessage("Ghi lý do từ chối");
    }

    @Test
    @DisplayName("rejectIntake UTCID03")
    void utcid03() {
        assertThatThrownBy(() -> f.service.reject(ID, "   "))
                .isInstanceOf(FieldValidationException.class).hasMessage("Ghi lý do từ chối");
    }

    @Test
    @DisplayName("rejectIntake UTCID04")
    void utcid04() {
        intake.setStatus(VoucherStatus.COMPLETED);
        intake.setApprovalStep(null);
        assertThatThrownBy(() -> f.service.reject(ID, "Hàng không đúng hợp đồng"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage("Phiếu đang ở trạng thái \"hoàn tất\", không từ chối được");
    }

    @Test
    @DisplayName("rejectIntake UTCID05")
    void utcid05() {
        f.leaderNam();
        assertThatThrownBy(() -> f.service.reject(ID, "Hàng không đúng hợp đồng"))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(NOT_FOUND);
    }
}
