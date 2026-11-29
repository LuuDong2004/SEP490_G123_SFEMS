package com.g123.sfems.module.school.voucher;

import com.g123.sfems.shared.exception.FieldValidationException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Ngày lập của phiếu (đề xuất, kế hoạch mua sắm, phiếu kiểm kê): không sau hôm nay (đã có {@code @DateValue}) và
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

    /** Ngày lập lùi tối đa một năm so với hôm nay. */
    public static void requireRecent(String field, String label, LocalDate value) {
        LocalDate earliest = today().minusYears(1);
        if (value != null && value.isBefore(earliest)) {
            throw new FieldValidationException(field,
                    "%s không được trước %s — chỉ ghi lùi tối đa một năm so với hôm nay".formatted(label, format(earliest)));
        }
    }

    /**
     * Ngày lập trong khoảng [{@code from}, {@code to}] và không sau hôm nay. {@code why} nói vì sao có khoảng đó
     * (VD "kế hoạch năm học 2026-2027 lập trong năm học đó hoặc năm học liền trước").
     */
    public static void requireWithin(String field, String label, LocalDate value, LocalDate from, LocalDate to,
            String why) {
        if (value == null) {
            return;
        }
        LocalDate until = to.isAfter(today()) ? today() : to;
        if (until.isBefore(from)) {
            throw new FieldValidationException(field, "Chưa lập được: %s sớm nhất là %s — %s".formatted(
                    label.toLowerCase(java.util.Locale.ROOT), format(from), why));
        }
        if (value.isBefore(from) || value.isAfter(until)) {
            throw new FieldValidationException(field, "%s phải từ %s đến %s — %s".formatted(label, format(from),
                    format(until), why));
        }
    }
}
