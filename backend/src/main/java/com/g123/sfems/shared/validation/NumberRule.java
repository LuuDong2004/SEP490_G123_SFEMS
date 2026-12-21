package com.g123.sfems.shared.validation;

import java.math.BigDecimal;
import java.time.Year;

/** Các kiểu ô số: khoảng giá trị và số chữ số thập phân. Frontend dùng chung nguồn như {@link FieldRule}. */
public enum NumberRule {

    /** Tiền (đồng), không âm. Cho hai số lẻ vì giá trị chia theo lô có thể lẻ. */
    MONEY("0", "100000000000", 2),
    /** Đơn giá trên phiếu ghi tăng, số nguyên, tối đa 10 tỷ. */
    UNIT_PRICE("0", "10000000000", 0),
    /** Số lượng thiết bị, số nguyên từ 1. */
    QUANTITY("1", "10000", 0),
    /** Số lượng được bằng 0, ví dụ số thực nhận, số thực tế khi kiểm kê. */
    QUANTITY_OR_ZERO("0", "10000", 0),
    /** Số lượng vật tư, hoá chất, tối đa 3 chữ số thập phân. */
    DECIMAL_QUANTITY("0", "1000000", 3),
    PERCENT("0", "100", 2),
    /** Diện tích (m²) của phòng, khu vực. */
    AREA("0", "1000000", 2),
    /** Số đếm: sĩ số, số lớp, thứ tự. */
    COUNT("0", "99999", 0),
    /** Số tháng bảo hành, tối đa 50 năm. */
    WARRANTY_MONTHS("0", "600", 0),
    /** Năm sản xuất, đưa vào sử dụng, ngân sách. Tối đa là năm nay + 1. */
    YEAR("1950", null, 0);

    private final BigDecimal min;
    private final BigDecimal max;
    private final int scale;

    NumberRule(String min, String max, int scale) {
        this.min = new BigDecimal(min);
        this.max = max == null ? null : new BigDecimal(max);
        this.scale = scale;
    }

    public BigDecimal min() {
        return min;
    }

    /** {@code null} với {@link #YEAR}, khi đó dùng {@link #ceiling()}. */
    public BigDecimal max() {
        return max;
    }

    public BigDecimal ceiling() {
        return max != null ? max : BigDecimal.valueOf(Year.now(DateRule.VIETNAM).getValue() + 1L);
    }

    public int scale() {
        return scale;
    }

    public String violation(BigDecimal value) {
        if (value == null) {
            return null;
        }
        BigDecimal top = ceiling();
        if (value.compareTo(min) < 0 || value.compareTo(top) > 0) {
            // Viết năm liền (2027), không ngăn hàng nghìn như số tiền.
            return this == YEAR ? "phải từ " + min.toPlainString() + " đến " + top.toPlainString()
                    : "phải từ " + Formats.number(min) + " đến " + Formats.number(top);
        }
        if (value.stripTrailingZeros().scale() > scale) {
            return scale == 0 ? "phải là số nguyên" : "tối đa " + scale + " chữ số thập phân";
        }
        return null;
    }
}
