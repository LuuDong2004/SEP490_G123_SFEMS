package com.g123.sfems.domain.catalog.standard;

/** Vòng đời của một bộ tiêu chuẩn. Bộ đang áp dụng bị khoá, muốn đổi thì lập bộ mới ở trạng thái nháp rồi áp dụng. */
public enum StandardStatus {
    /** Đang soạn: thêm, sửa, xoá thiết bị được, chưa tính vào đủ / thiếu. */
    DRAFT,
    /** Đang áp dụng: khoá thiết bị, mỗi cấp học đúng một bộ. */
    ACTIVE,
    /** Hết hiệu lực: đã có bộ mới thay, chỉ xem. */
    RETIRED
}
