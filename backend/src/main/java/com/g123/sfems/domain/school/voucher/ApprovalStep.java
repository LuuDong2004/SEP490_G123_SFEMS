package com.g123.sfems.domain.school.voucher;

/**
 * Một bước duyệt, nói bước thuộc cấp nào chứ không nói người nào.
 * Người duyệt phải có quyền {@code <loại phiếu>:approve} và thuộc đúng cấp: {@link #SCHOOL} là tài khoản của trường
 * lập phiếu, {@link #MANAGING_BODY} là tài khoản của Sở quản lý trường.
 */
public enum ApprovalStep {
    SCHOOL,
    MANAGING_BODY;

    /**
     * Cấp cao hơn trong hai cấp, {@code null} là chưa tới cấp nào.
     * So theo thứ tự khai báo ở trên, {@code VoucherWorkflow.nextStep} cũng dựa vào thứ tự này.
     */
    public static ApprovalStep furthest(ApprovalStep a, ApprovalStep b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
