package com.g123.sfems.module.catalog.base.dto;

import jakarta.validation.constraints.PositiveOrZero;

/**
 * Năm trường chung của mọi payload tạo / sửa danh mục. Record không kế thừa được nên dùng interface để
 * {@code CatalogService} xử lý chung.
 */
public interface CatalogInput {

    String code();

    String name();

    @PositiveOrZero(message = "Thứ tự không được âm") Integer sortOrder();

    Boolean active();

    String note();
}
