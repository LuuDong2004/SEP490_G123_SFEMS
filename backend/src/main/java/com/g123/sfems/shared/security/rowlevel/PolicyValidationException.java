package com.g123.sfems.shared.security.rowlevel;

/**
 * Chính sách không hợp lệ: sai trường, sai phép so, sai kiểu giá trị, khoá ngữ cảnh không tồn tại.
 * Lúc lưu thì trả 422. Lúc nạp cache thì chỉ bỏ riêng chính sách đó, không làm hỏng việc khởi động.
 *
 * @param node vị trí lỗi trong cây điều kiện, ví dụ {@code any[1].field}, để màn quản trị tô đỏ
 */
public class PolicyValidationException extends RuntimeException {

    private final String node;

    public PolicyValidationException(String node, String message) {
        super(node == null || node.isBlank() ? message : "%s: %s".formatted(node, message));
        this.node = node;
    }

    public String node() {
        return node;
    }
}
