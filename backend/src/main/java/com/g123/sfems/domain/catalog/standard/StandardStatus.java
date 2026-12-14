package com.g123.sfems.domain.catalog.standard;

/** Vòng đời của một bộ tiêu chuẩn. Bộ nháp và bộ đang áp dụng sửa được, bộ hết hiệu lực chỉ xem. */
public enum StandardStatus {
    /** Đang soạn: thêm, sửa, xoá thiết bị được, chưa tính vào đủ / thiếu. */
    DRAFT,
    /** Đang áp dụng: vẫn sửa trực tiếp được, mỗi cấp học đúng một bộ. */
    ACTIVE,
    /** Hết hiệu lực: đã có bộ mới thay, chỉ xem. */
    RETIRED
}
