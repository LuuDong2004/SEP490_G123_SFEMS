package com.g123.sfems.domain.school.voucher;

/**
 * Vòng đời chung của mọi loại phiếu.
 * <pre>
 * DRAFT ──trình──► PENDING ──duyệt đủ các bước──► APPROVED ──thực hiện──► COMPLETED
 * PENDING ──trả lại──► DRAFT
 * PENDING ──từ chối──► REJECTED
 * DRAFT ──huỷ──► CANCELLED
 * </pre>
 * Phiếu ghi tăng duyệt xong là xong ngay nên đi thẳng từ {@code PENDING} sang {@code COMPLETED}.
 */
public enum VoucherStatus {
    DRAFT,
    PENDING,
    APPROVED,
    COMPLETED,
    REJECTED,
    CANCELLED;

    /** Trạng thái cuối, phiếu không đổi được nữa. */
    public boolean isFinal() {
        return this == COMPLETED || this == REJECTED || this == CANCELLED;
    }
}
