package com.g123.sfems.shared.security.rowlevel;

/**
 * Phạm vi của vai trò chưa có chính sách {@code SCOPE}, mỗi resource khai ở {@link RowLevelPolicySet#defaultScope()}.
 */
public enum DefaultScope {

    /**
     * Không giới hạn. Dùng khi đưa một resource đang chạy vào phân quyền dòng mà không làm ai mất dữ liệu. Quên khai chính
     * sách thì vai trò đó thấy tất cả, nên bảng kiểm tra tô đỏ các ô này.
     */
    FULL,

    /**
     * Không thấy dòng nào. Nên dùng cho resource mới, vì quên khai chính sách chỉ làm màn hình trống chứ không lộ dữ liệu.
     */
    NONE
}
