package com.g123.sfems.module.report;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.module.report.ReportService.Params;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Kỳ báo cáo: từ ngày không sau đến ngày, ngày trong khoảng 1950–2100. */
class ReportPeriodTest {

    private static Params period(LocalDate from, LocalDate to) {
        return new Params(from, to, null, null, null, null, null, null);
    }

    @Test
    void fromAfterToIsRefused() {
        assertThatThrownBy(() -> ReportService.requirePeriod(period(LocalDate.of(2026, 12, 31), LocalDate.of(2026, 1, 1))))
                .isInstanceOf(FieldValidationException.class).hasMessage("Đến ngày không được trước từ ngày");
    }

    @Test
    void sameDayOrOpenEndsPass() {
        LocalDate day = LocalDate.of(2026, 12, 22);
        assertThatCode(() -> ReportService.requirePeriod(period(day, day))).doesNotThrowAnyException();
        assertThatCode(() -> ReportService.requirePeriod(period(null, day))).doesNotThrowAnyException();
        assertThatCode(() -> ReportService.requirePeriod(period(day, null))).doesNotThrowAnyException();
    }

    @Test
    void dayBefore1950IsRefused() {
        assertThatThrownBy(() -> ReportService.requirePeriod(period(LocalDate.of(1900, 1, 1), null)))
                .isInstanceOf(FieldValidationException.class).hasMessage("Từ ngày không được trước 01/01/1950");
    }
}
