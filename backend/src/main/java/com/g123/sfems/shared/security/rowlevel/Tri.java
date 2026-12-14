package com.g123.sfems.shared.security.rowlevel;

/**
 * Logic ba giá trị như SQL, để kiểm trong bộ nhớ cho cùng kết quả với câu truy vấn khi có giá trị {@code null}.
 * Dòng chỉ được nhận khi kết quả là {@link #TRUE}, {@link #UNKNOWN} là từ chối.
 * Vì vậy {@code not(assignee.id = 42)} không khớp dòng chưa có người nhận, muốn khớp phải thêm nhánh {@code isNull}.
 */
public enum Tri {

    TRUE,
    FALSE,
    UNKNOWN;

    /** AND: ưu tiên {@code FALSE}, rồi tới {@code UNKNOWN}. */
    public Tri and(Tri other) {
        if (this == FALSE || other == FALSE) {
            return FALSE;
        }
        return this == UNKNOWN || other == UNKNOWN ? UNKNOWN : TRUE;
    }

    /** OR: ưu tiên {@code TRUE}, rồi tới {@code UNKNOWN}. */
    public Tri or(Tri other) {
        if (this == TRUE || other == TRUE) {
            return TRUE;
        }
        return this == UNKNOWN || other == UNKNOWN ? UNKNOWN : FALSE;
    }

    /** Phủ định, {@code UNKNOWN} giữ nguyên. */
    public Tri negate() {
        return switch (this) {
            case TRUE -> FALSE;
            case FALSE -> TRUE;
            case UNKNOWN -> UNKNOWN;
        };
    }

    public boolean isTrue() {
        return this == TRUE;
    }

    public static Tri of(boolean value) {
        return value ? TRUE : FALSE;
    }
}
