package com.g123.sfems.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Kiểm ô văn bản theo {@link FieldRule}: độ dài và ký tự cho phép. Câu lỗi ghép từ nhãn ô và lỗi của kiểu, ví dụ
 * "Tên thiết bị tối đa 255 ký tự". Bắt buộc nhập thì dùng thêm {@code @NotBlank}.
 */
@Documented
@Constraint(validatedBy = TextValidator.class)
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER, ElementType.METHOD,
        ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Text {

    FieldRule value();

    /** Nhãn ô như trên màn hình, đứng đầu câu báo lỗi. */
    String label();

    /** Độ dài tối đa riêng khi cột trong database ngắn hơn mức của kiểu, 0 là theo kiểu. */
    int max() default 0;

    /** Độ dài tối thiểu khi có nhập (rỗng vẫn hợp lệ), 0 là không đặt. */
    int min() default 0;

    String message() default "";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
