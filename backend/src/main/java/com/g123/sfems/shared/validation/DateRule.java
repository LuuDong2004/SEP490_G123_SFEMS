package com.g123.sfems.shared.validation;

import java.time.LocalDate;
import java.time.ZoneId;

/** Khoảng ngày hợp lệ, hôm nay tính theo giờ Việt Nam. */
public enum DateRule {

    /** Việc đã xảy ra: ngày nhập, ngày hoá đơn, ngày sinh… không sau hôm nay. */
    PAST_OR_TODAY,
    /** Ngày bất kỳ từ 1950 tới 2100: hạn trả, hạn bảo hành, kế hoạch. */
    ANY;

    static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    static final LocalDate FLOOR = LocalDate.of(1950, 1, 1);
    static final LocalDate CEILING = LocalDate.of(2100, 12, 31);

    public String violation(LocalDate value) {
        if (value == null) {
            return null;
        }
        if (value.isBefore(FLOOR)) {
            return "không được trước " + Formats.date(FLOOR);
        }
        if (this == PAST_OR_TODAY && value.isAfter(LocalDate.now(VIETNAM))) {
            return "không được sau hôm nay";
        }
        if (value.isAfter(CEILING)) {
            return "không được sau " + Formats.date(CEILING);
        }
        return null;
    }
}
