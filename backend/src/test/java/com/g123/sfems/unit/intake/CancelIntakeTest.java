package com.g123.sfems.unit.intake;

import static com.g123.sfems.unit.intake.IntakeActionFixture.ID;
import static com.g123.sfems.unit.intake.IntakeActionFixture.NOT_FOUND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Huỷ phiếu ghi tăng, {@code EquipmentIntakeService.cancel}. Số UTCID theo sheet cancelIntake của bộ unit test. */
class CancelIntakeTest {

    IntakeActionFixture f;
    EquipmentIntake intake;

    @BeforeEach
    void setUp() {
        f = new IntakeActionFixture();
        f.officerNghia();
        intake = f.intake(VoucherStatus.DRAFT);
        f.stored(intake);
    }

    @Test
    @DisplayName("cancelIntake UTCID01")
    void utcid01() {
        EquipmentIntake result = f.service.cancel(ID, "  Lập nhầm nguồn  ");
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.CANCELLED);
        assertThat(result.getCancelReason()).isEqualTo("Lập nhầm nguồn");
        assertThat(f.recordedEvents()).anySatisfy(e -> {
            assertThat(e.getAction()).isEqualTo(VoucherEvent.Action.CANCEL);
            assertThat(e.getFromStatus()).isEqualTo(VoucherStatus.DRAFT);
            assertThat(e.getToStatus()).isEqualTo(VoucherStatus.CANCELLED);
        });
    }

    @Test
    @DisplayName("cancelIntake UTCID02")
    void utcid02() {
        EquipmentIntake result = f.service.cancel(ID, null);
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.CANCELLED);
        assertThat(result.getCancelReason()).isNull();
    }

    @Test
    @DisplayName("cancelIntake UTCID03")
    void utcid03() {
        intake.setCode("NK-79000786-26-0002");
        intake.setReturnNote("Bổ sung tệp hoá đơn");
        f.hasEvents = true;
        EquipmentIntake result = f.service.cancel(ID, "  Lập nhầm nguồn  ");
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.CANCELLED);
        assertThat(result.getCode()).isEqualTo("NK-79000786-26-0002");
    }

    @Test
    @DisplayName("cancelIntake UTCID04")
    void utcid04() {
        intake.setStatus(VoucherStatus.PENDING);
        intake.setCode("NK-79000786-26-0002");
        intake.setApprovalStep(ApprovalStep.SCHOOL);
        assertThatThrownBy(() -> f.service.cancel(ID, "Lập nhầm nguồn"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage("Phiếu đang ở trạng thái \"chờ duyệt\", không huỷ được");
    }

    @Test
    @DisplayName("cancelIntake UTCID05")
    void utcid05() {
        intake.setStatus(VoucherStatus.COMPLETED);
        intake.setCode("NK-79000786-26-0002");
        assertThatThrownBy(() -> f.service.cancel(ID, "Lập nhầm nguồn"))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage("Phiếu đang ở trạng thái \"hoàn tất\", không huỷ được");
    }

    @Test
    @DisplayName("cancelIntake UTCID06")
    void utcid06() {
        intake.setSchool(f.anLac);
        assertThatThrownBy(() -> f.service.cancel(ID, "Lập nhầm nguồn"))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(NOT_FOUND);
    }
}
