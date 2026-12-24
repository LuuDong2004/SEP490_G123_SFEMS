package com.g123.sfems.module.catalog.base;

import org.springframework.data.jpa.domain.Specification;

/**
 * Phạm vi cơ sở của một loại dữ liệu trường, áp sau phạm vi dòng. Tài khoản bị giới hạn trong một cơ sở
 * ({@code user_schools.campus_id}) chỉ thấy và sửa dòng của cơ sở đó, dòng không rõ cơ sở tính vào cơ sở chính.
 * {@code CampusScope} dựng rule cho từng loại, {@link CatalogService} gọi ở mọi đường đọc / ghi.
 */
public interface CampusRule<T> {

    /** Dòng thuộc cơ sở của người gọi. Người gọi không bị giới hạn thì không lọc gì. */
    Specification<T> pinned();

    /** Dòng có cơ sở thực là {@code campusId}, dùng cho bộ lọc {@code campus=} của danh sách. */
    Specification<T> inCampus(long campusId);

    /** Từ chối (422) bản ghi ngoài cơ sở của người gọi. Gọi trước khi sửa / xoá và sau khi gán giá trị mới. */
    void requireWritable(T item);
}
