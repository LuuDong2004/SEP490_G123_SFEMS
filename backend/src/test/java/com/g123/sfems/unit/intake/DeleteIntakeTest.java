package com.g123.sfems.unit.intake;

import static com.g123.sfems.unit.intake.IntakeActionFixture.ID;
import static com.g123.sfems.unit.intake.IntakeActionFixture.NOT_FOUND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Xoá phiếu ghi tăng nháp, {@code EquipmentIntakeService.delete}. Số UTCID theo sheet deleteIntake của bộ unit test.
 */
class DeleteIntakeTest {

    static final String SUBMITTED_BEFORE =
            "Phiếu đã từng được trình, không xoá được — nó đã có số và nhật ký duyệt. Hãy huỷ phiếu";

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
    @DisplayName("deleteIntake UTCID01")
    void utcid01() {
        EquipmentIntake result = f.service.delete(ID);
        verify(f.repository).remove(intake);
        assertThat(result).isSameAs(intake);
        assertThat(result.getLines()).hasSize(1);
    }

    @Test
    @DisplayName("deleteIntake UTCID02")
    void utcid02() {
        intake.setCode("NK-79000786-26-0002");
        intake.setReturnNote("Bổ sung tệp hoá đơn");
        f.hasEvents = true;
        assertThatThrownBy(() -> f.service.delete(ID))
                .isInstanceOf(FieldValidationException.class).hasMessage(SUBMITTED_BEFORE);
    }

    @Test
    @DisplayName("deleteIntake UTCID03")
    void utcid03() {
        intake.setStatus(VoucherStatus.PENDING);
        intake.setCode("NK-79000786-26-0002");
        intake.setApprovalStep(ApprovalStep.SCHOOL);
        f.hasEvents = true;
        assertThatThrownBy(() -> f.service.delete(ID))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage("Chỉ xoá được phiếu nháp hoặc phiếu đã huỷ");
    }

    @Test
    @DisplayName("deleteIntake UTCID04")
    void utcid04() {
        intake.setStatus(VoucherStatus.CANCELLED);
        f.hasEvents = true;
        assertThatThrownBy(() -> f.service.delete(ID))
                .isInstanceOf(FieldValidationException.class).hasMessage(SUBMITTED_BEFORE);
    }

    @Test
    @DisplayName("deleteIntake UTCID05")
    void utcid05() {
        intake.setSchool(f.anLac);
        assertThatThrownBy(() -> f.service.delete(ID))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(NOT_FOUND);
    }
}
