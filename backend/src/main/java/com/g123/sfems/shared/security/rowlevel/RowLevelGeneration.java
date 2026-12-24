package com.g123.sfems.shared.security.rowlevel;

/**
 * Dấu phiên bản của bộ chính sách phân quyền dòng đang dùng. Cache quyền ghép giá trị này vào header
 * {@code X-Auth-Version}, để frontend biết phải đọc lại quyền khi chính sách thay đổi.
 * Tính trên toàn bộ chính sách, không theo từng tài khoản, vì chính sách hiếm khi sửa.
 */
public interface RowLevelGeneration {

    /** Giá trị chỉ đổi khi bộ chính sách đang bật thay đổi. */
    String generation();
}
