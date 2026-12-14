package com.g123.sfems.module.school.voucher;

import java.util.List;

/** Các sự kiện phát ra khi duyệt phiếu kiểm kê có chênh lệch cần lập phiếu khác để xử lý. */
public final class InventoryFindings {

    private InventoryFindings() {
    }

    /** Thiết bị thừa, cần lập phiếu ghi tăng nháp. */
    public record Surplus(Long schoolId, List<Item> items, Long sourceId, String sourceCode, String note) {
    }

    public record Item(Long catalogId, String name, int quantity, Long roomId) {
    }
}
