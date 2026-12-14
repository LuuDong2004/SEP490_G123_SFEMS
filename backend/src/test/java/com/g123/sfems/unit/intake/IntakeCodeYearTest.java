package com.g123.sfems.unit.intake;

import static com.g123.sfems.unit.intake.IntakeActionFixture.ID;
import static com.g123.sfems.unit.intake.IntakeActionFixture.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.school.equipment.EquipmentCodeService.CodeParts;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Mã thiết bị mang năm của ngày duyệt. Phiếu lập năm trước, trình hoặc duyệt năm nay thì phải kiểm bộ mã của năm nay.
 */
class IntakeCodeYearTest {

    private static final String LAST_YEAR = yearOf(TODAY.minusYears(1));
    private static final String THIS_YEAR = yearOf(TODAY);

    IntakeActionFixture f;
    /** Năm có bộ mã đã cấp hết. */
    String exhausted;

    @BeforeEach
    void setUp() {
        f = new IntakeActionFixture();
        when(f.codes.parts(any(), any(), any(), any(), any())).thenAnswer(inv ->
                Optional.of(new CodeParts("79", "D2", "00", "TB", yearOf(inv.getArgument(3)))));
        when(f.codes.remaining(any(), any())).thenAnswer(inv ->
                ((CodeParts) inv.getArgument(1)).year().equals(exhausted) ? 0 : 9999);
    }

    @Test
    void approvalChecksTheYearOfApproval() {
        lastYears(VoucherStatus.PENDING);
        f.leaderTu();
        exhausted = THIS_YEAR;
        assertThatThrownBy(() -> f.service.approve(ID, null)).isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("bộ mã 79.D2.00.TB.xxx." + THIS_YEAR + " chỉ còn 0");
    }

    @Test
    void lastYearsFullCounterDoesNotBlockApproval() {
        lastYears(VoucherStatus.PENDING);
        f.leaderTu();
        exhausted = LAST_YEAR;
        EquipmentIntake done = f.service.approve(ID, null);
        assertThat(done.getStatus()).isEqualTo(VoucherStatus.COMPLETED);
        assertThat(done.getIntakeDate()).isEqualTo(TODAY);
    }

    @Test
    void submissionWithoutApprovalStepChecksTheSameYear() {
        lastYears(VoucherStatus.DRAFT);
        f.officerNghia();
        f.chain = List.of();
        exhausted = THIS_YEAR;
        assertThatThrownBy(() -> f.service.submit(ID)).isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("bộ mã 79.D2.00.TB.xxx." + THIS_YEAR + " chỉ còn 0");
    }

    private void lastYears(VoucherStatus status) {
        EquipmentIntake intake = f.intake(status);
        intake.setIntakeDate(TODAY.minusYears(1));
        f.stored(intake);
    }

    private static String yearOf(LocalDate date) {
        return "%02d".formatted(date.getYear() % 100);
    }
}
