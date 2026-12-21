package com.g123.sfems.shared.exception;

/** Yêu cầu đúng dạng nhưng xung đột với dữ liệu hiện có, ví dụ mã đã tồn tại. Trả 409, frontend hiện nguyên câu báo. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
