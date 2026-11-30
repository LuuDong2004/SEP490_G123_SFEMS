package com.g123.sfems.module.school.voucher;

import com.g123.sfems.shared.exception.FieldValidationException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Ngày của phiếu kiểm kê (đề xuất, kế hoạch mua sắm, ghi tăng do hệ thống đặt ngày): không sau hôm nay (đã có {@code @DateValue}) và
 * không lùi quá xa. Lùi vài chục năm (01/01/1951) là gõ nhầm, trước đây vẫn lưu được (tester báo 29/11/2026).
 */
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

    /** Ngày lùi tối đa một năm so với hôm nay. */
    public static void requireRecent(String field, String label, LocalDate value) {
        LocalDate earliest = today().minusYears(1);
        if (value != null && value.isBefore(earliest)) {
            throw new FieldValidationException(field,
                    "%s không được trước %s — chỉ ghi lùi tối đa một năm so với hôm nay".formatted(label, format(earliest)));
        }
    }
}
