package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.RowLevelViolationException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.data.jpa.domain.Specification;

/**
 * Cửa duy nhất để các phân hệ khác dùng phạm vi dòng.
 * Các hàm đọc trả về {@link Specification} để ghép vào câu truy vấn sẵn có, không phát sinh câu SQL nào.
 */
public interface RowLevelSecurity {

    /**
     * Điều kiện phạm vi cho một entity và thao tác, ghép bằng {@code and} với bộ lọc của người dùng nên bộ lọc không mở rộng
     * được phạm vi. Không giới hạn khi chưa đăng nhập, entity không chịu phạm vi dòng hoặc đang ở trong {@link #asSystem}.
     */
    <T> Specification<T> scope(Class<T> entityClass, Action action);

    /** {@link #scope} và {@code id = ?}, cho xem, sửa, xoá một dòng. */
    <T> Specification<T> byId(Class<T> entityClass, Action action, Object id);

    /** {@link #scope} và {@code id IN (?)}. Id ngoài phạm vi thì không có trong kết quả, không báo lỗi. */
    <T> Specification<T> byIds(Class<T> entityClass, Action action, Collection<?> ids);

    /**
     * Kiểm trạng thái sắp lưu có còn trong phạm vi ghi của người gọi không. Thiếu bước này thì người dùng có thể đẩy một dòng
     * sang trường khác ngoài phạm vi của mình. Tính trên đối tượng đã nạp, không tốn câu SQL.
     *
     * @throws RowLevelViolationException trả 422, nêu tên cột
     */
    void checkWritable(Object entity);

    /**
     * Cờ {@code _can} của một dòng: có được sửa, xoá không. Quyền sửa xét cả điều kiện đọc lẫn điều kiện sau khi ghi, để không
     * hiện nút Sửa mà bấm lưu luôn bị 422.
     * Trả rỗng khi entity không chịu phạm vi dòng hoặc liên kết cần dùng chưa được nạp.
     */
    Map<String, Boolean> capabilities(Object entity);

    /** Người gọi có được xem dòng này không, dùng để che dữ liệu lồng trong phản hồi. */
    boolean canRead(Object entity);

    /** Các liên kết phải nạp sẵn trước khi tính cờ {@code _can}. */
    List<String> fetchHints(Class<?> entityClass);

    /** Các resource mà người gọi chỉ thấy một phần dòng, để màn danh sách trống nói rõ lý do. */
    List<String> scopedResourcesForCurrentUser();

    /** Như trên cho một tài khoản cụ thể, vì kênh đẩy quyền chạy khi không có yêu cầu nào. */
    List<String> scopedResourcesFor(long userId);

    /**
     * Chạy một việc không giới hạn dòng trong khi đang có người đăng nhập. Mỗi lần dùng đều ghi log {@code INFO} kèm tên việc và
     * đếm số lần. Việc chạy theo lịch không cần hàm này vì không có người gọi thì đã không giới hạn.
     */
    <R> R asSystem(String taskName, Supplier<R> work);

    void asSystem(String taskName, Runnable work);
}
