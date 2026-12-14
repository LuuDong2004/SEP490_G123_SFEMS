package com.g123.sfems.module.catalog.norm;

/**
 * Một dòng danh mục tối thiểu vừa được sửa, ngừng áp dụng hoặc sắp bị xoá, phát trong transaction của lần ghi.
 * Nơi nghe sẽ cho điều chỉnh của trường trên dòng đó hết hiệu lực.
 *
 * @param always {@code true} khi dòng ngừng / bị xoá: điều chỉnh hết hiệu lực dù nội dung dòng có đổi hay không
 */
public record EquipmentNormChanged(Long normId, String reason, boolean always) {
}
