package com.g123.sfems.unit.intake;

import static com.g123.sfems.unit.intake.IntakeActionFixture.ID;
import static com.g123.sfems.unit.intake.IntakeActionFixture.NOT_FOUND;
import static com.g123.sfems.unit.intake.IntakeActionFixture.sheetMessage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Trả lại phiếu ghi tăng, {@code EquipmentIntakeService.returnToDraft}. Số UTCID theo sheet returnIntake. */
class ReturnIntakeTest {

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
    @DisplayName("returnIntake UTCID01")
    void utcid01() {
        EquipmentIntake result = f.service.returnToDraft(ID, "  Bổ sung tệp hoá đơn  ");
        assertThat(result.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(result.getReturnNote()).isEqualTo("Bổ sung tệp hoá đơn");
        assertThat(result.getCode()).isEqualTo("NK-79000786-26-0002");
        assertThat(f.publishedEvents()).anySatisfy(e -> assertThat(e).startsWith("VoucherDecided")
                .contains("RETURNED", "recipientId=" + IntakeActionFixture.NGHIA));
    }

    @Test
    @DisplayName("returnIntake UTCID02")
    void utcid02() {
        assertThatThrownBy(() -> f.service.returnToDraft(ID, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage(sheetMessage("GBR-04 Ghi rõ cần sửa gì trước khi trả lại"));
    }

    @Test
    @DisplayName("returnIntake UTCID03")
    void utcid03() {
        assertThatThrownBy(() -> f.service.returnToDraft(ID, "   "))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage(sheetMessage("GBR-04 Ghi rõ cần sửa gì trước khi trả lại"));
    }

    @Test
    @DisplayName("returnIntake UTCID04")
    void utcid04() {
        intake.setStatus(VoucherStatus.DRAFT);
        intake.setCode(null);
        intake.setApprovalStep(null);
        intake.setSubmittedById(null);
        assertThatThrownBy(() -> f.service.returnToDraft(ID, "Bổ sung tệp hoá đơn"))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(NOT_FOUND);
    }

    @Test
    @DisplayName("returnIntake UTCID05")
    void utcid05() {
        f.leaderNam();
        assertThatThrownBy(() -> f.service.returnToDraft(ID, "Bổ sung tệp hoá đơn"))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(NOT_FOUND);
    }
}
