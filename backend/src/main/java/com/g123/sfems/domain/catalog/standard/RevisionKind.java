package com.g123.sfems.domain.catalog.standard;

/**
 * Loại một lần sửa danh mục tối thiểu.
 * {@link #AMENDMENT}: theo thông tư sửa đổi, bổ sung. Dòng thêm, sửa lấy văn bản đó làm căn cứ.
 * {@link #CORRECTION}: đính chính dữ liệu sai so với văn bản. Bắt buộc ghi lý do, dòng sửa giữ căn cứ cũ.
 */
public enum RevisionKind {
    AMENDMENT,
    CORRECTION
}
