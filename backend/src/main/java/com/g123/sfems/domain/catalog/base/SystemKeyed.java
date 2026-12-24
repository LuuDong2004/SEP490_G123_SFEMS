package com.g123.sfems.domain.catalog.base;

/**
 * Danh mục có khoá hệ thống: mã chữ cố định mà nghiệp vụ dựa vào (loại CSVC {@code KHO}, hình thức mua sắm
 * {@code TAP_TRUNG}…), tách khỏi mã hiển thị LPH001… do quy tắc sinh mã cấp.
 * Chỉ các mục có sẵn từ đầu có khoá, mục thêm sau thì {@code null}. Không API nào ghi được cột này.
 */
public interface SystemKeyed {

    String getSystemKey();
}
