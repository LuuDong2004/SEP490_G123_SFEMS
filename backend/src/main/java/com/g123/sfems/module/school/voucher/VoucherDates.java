package com.g123.sfems.module.school.voucher;

import com.g123.sfems.shared.exception.FieldValidationException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Các hàm ngày dùng chung cho phiếu. */
public final class VoucherDates {

    public static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private VoucherDates() {
    }

    public static LocalDate today() {
        return LocalDate.now(VIETNAM);
    }

    public static String format(LocalDate value) {
        return value.format(DATE);
    }

    /** Ngày không được lùi quá một năm so với hôm nay. */
    public static void requireRecent(String field, String label, LocalDate value) {
        LocalDate earliest = today().minusYears(1);
        if (value != null && value.isBefore(earliest)) {
            throw new FieldValidationException(field,
                    "%s không được trước %s — chỉ ghi lùi tối đa một năm so với hôm nay".formatted(label, format(earliest)));
        }
    }
}
