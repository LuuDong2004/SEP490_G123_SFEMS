package com.g123.sfems.shared.data;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.Repository;

/**
 * Repository cho entity có phân quyền dòng. Không kế thừa {@code JpaRepository} để không có sẵn {@code findById},
 * {@code findAll()}… không lọc phạm vi mà gọi nhầm. Mọi hàm đọc của {@link JpaSpecificationExecutor} đều nhận
 * {@code Specification}.
 * Cần đọc không lọc phạm vi thì khai một hàm riêng ở repository con.
 */
@NoRepositoryBean
public interface SecuredRepository<T, ID> extends Repository<T, ID>, JpaSpecificationExecutor<T> {

    /** Lưu bản ghi mới hoặc đã sửa. */
    <S extends T> S persist(S entity);

    /** Xoá bản ghi đã đọc qua phạm vi dòng. */
    void remove(T entity);

    /**
     * Đẩy các lệnh ghi đang chờ xuống database. Khi tạo mới phải gọi trước khi kiểm phân quyền dòng, vì id và thời điểm
     * tạo chỉ có sau bước này.
     */
    void flush();
}
