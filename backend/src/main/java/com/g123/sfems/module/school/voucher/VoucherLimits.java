package com.g123.sfems.module.school.voucher;

/** Số dòng tối đa của một lần gửi, để một yêu cầu quá lớn không giữ kết nối CSDL lâu. */
public final class VoucherLimits {

    public static final int MAX_LINES = 1000;
    public static final String TOO_MANY_LINES = "Một phiếu tối đa 1.000 dòng";
    /** Riêng kết quả kiểm đếm, vì phiếu kiểm kê cả trường có rất nhiều dòng. */
    public static final int MAX_COUNT_LINES = 20000;
    public static final String TOO_MANY_COUNT_LINES = "Một lần ghi tối đa 20.000 dòng kiểm đếm";

    private VoucherLimits() {
    }
}
