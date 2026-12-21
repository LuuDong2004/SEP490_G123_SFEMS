package com.g123.sfems.shared.validation;

import jakarta.validation.ConstraintValidatorContext;

final class Violations {

    private Violations() {
    }

    /**
     * Thay câu báo lỗi mặc định bằng {@code message}. Phải escape vì nhãn ô có thể chứa ký tự đặc biệt của mẫu Bean
     * Validation ({, }, $, \).
     */
    static void replace(ConstraintValidatorContext context, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(escape(message)).addConstraintViolation();
    }

    static void replace(ConstraintValidatorContext context, String message, String property) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(escape(message))
                .addPropertyNode(property).addConstraintViolation();
    }

    private static String escape(String message) {
        return message.replace("\\", "\\\\").replace("{", "\\{").replace("}", "\\}").replace("$", "\\$");
    }
}
