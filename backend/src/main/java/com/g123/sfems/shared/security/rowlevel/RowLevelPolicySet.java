package com.g123.sfems.shared.security.rowlevel;

import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;

/**
 * Khai báo phân quyền dòng của một feature, mỗi {@link RowLevelResource} có đúng một bean.
 *
 * <p>Có hai loại chính sách. Loại khai ở đây là code, không sửa hay tắt được từ màn quản trị, viết được mọi điều kiện của
 * {@code Specification}. Loại lưu ở {@code row_level_policy} là dữ liệu dạng {@link ScopeTree}, quản trị viên sửa được.
 *
 * @param <T> entity áp dụng
 */
public interface RowLevelPolicySet<T> {

    /** Tên resource, phải trùng giá trị của {@link RowLevelResource}. */
    String resource();

    /** Entity mà chính sách áp dụng. */
    Class<T> entityClass();

    /** Phạm vi của vai trò chưa có chính sách {@code SCOPE}, xem {@link DefaultScope}. */
    DefaultScope defaultScope();

    /** Các trường được dùng trong chính sách lưu ở database. Trường khác bị từ chối khi lưu. */
    List<FieldDescriptor> fields();

    /**
     * Các trường không dùng được trong chính sách {@code write}, vì chỉ có giá trị sau khi lưu. Ví dụ
     * {@code createdAt >= today} sẽ từ chối mọi bản ghi mới.
     */
    default Set<String> notCheckSafe() {
        return Set.of();
    }

    /** Bộ lọc khai trong code, áp cho mọi vai trò. Màn quản trị chỉ hiện để xem. */
    default List<DesignTimeFilter<T>> filters() {
        return List.of();
    }

    /** Phạm vi khai trong code, không tắt được từ màn quản trị. */
    default List<DesignTimeScope<T>> scopes() {
        return List.of();
    }

    /**
     * Một phạm vi khai trong code, gắn với một vai trò. Vai trò đó được tính là đã có phạm vi.
     *
     * @param roleCode mã vai trò
     * @param using    điều kiện của câu truy vấn
     * @param check    cùng điều kiện đó kiểm trong bộ nhớ, xem {@link TriPredicate}
     */
    record DesignTimeScope<T>(
            String roleCode,
            Action action,
            String name,
            Specification<T> using,
            TriPredicate<T> check) {
    }

    /** Một bộ lọc khai trong code, áp cho mọi vai trò kể cả vai trò tạo sau này. */
    record DesignTimeFilter<T>(
            Action action,
            String name,
            Specification<T> using,
            TriPredicate<T> check) {
    }
}
