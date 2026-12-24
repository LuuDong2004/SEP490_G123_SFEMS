package com.g123.sfems.shared.exception;

import java.util.Map;

/**
 * Vi phạm một quy tắc nghiệp vụ gắn với một ô mà annotation không kiểm được. Trả 422 với
 * {@code errors: {field: message}}, cùng dạng với lỗi {@code @Valid}, nên form hiện ngay dưới ô sai.
 */
public class FieldValidationException extends RuntimeException {

    private final String field;

    public FieldValidationException(String field, String message) {
        super(message);
        this.field = field;
    }

    public Map<String, Object> errors() {
        return Map.of(field, getMessage());
    }
}
