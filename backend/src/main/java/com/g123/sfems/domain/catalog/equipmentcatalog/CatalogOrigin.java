package com.g123.sfems.domain.catalog.equipmentcatalog;

/** Nguồn gốc của thiết bị ngoài danh mục của Sở, bắt buộc khi thiết bị thuộc riêng một trường. */
public enum CatalogOrigin {
    /** Giáo viên, học sinh tự làm. */
    SELF_MADE,
    /** Được tặng, tài trợ. */
    DONATED,
    /** Mua sắm nhưng không có trong danh mục của Sở. */
    OUTSIDE_PURCHASE
}
