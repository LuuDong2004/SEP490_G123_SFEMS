package com.g123.sfems.shared.security.rowlevel;

/**
 * Cung cấp một giá trị ngữ cảnh cho chính sách, ví dụ {@code {"ctx": "user.schoolId"}}. Thêm khoá mới thì thêm một bean.
 */
public interface RowLevelContextProvider {

    /** Tên khoá dùng trong chính sách. Phải duy nhất, trùng thì ứng dụng không khởi động. */
    String key();

    /**
     * Kiểu của giá trị {@link #resolve} trả về, dùng để kiểm kiểu khi lưu chính sách. Khoá trả tập hợp thì là kiểu phần tử.
     */
    Class<?> type();

    /** Khoá này trả một tập hợp hay một giá trị. */
    default boolean isCollection() {
        return false;
    }

    /**
     * Giá trị cho request hiện tại. Không được truy vấn database vì hàm này chạy ở mọi danh sách, hãy lấy từ
     * {@link RowLevelPrincipal} hoặc cache.
     * Trả {@code null} thì điều kiện thành {@link Tri#UNKNOWN} và dòng bị loại.
     */
    Object resolve(RowLevelPrincipal principal);
}
