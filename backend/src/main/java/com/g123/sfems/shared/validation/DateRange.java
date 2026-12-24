package com.g123.sfems.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Ngày {@code to} không được trước ngày {@code from} trong cùng một payload, lỗi gắn vào ô {@code to}.
 * Thiếu một trong hai ngày thì không kiểm, service phải tự so với giá trị đã lưu.
 */
@Documented
@Constraint(validatedBy = DateRangeValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(DateRange.List.class)
public @interface DateRange {

    /** Tên thành phần của ngày đầu. */
    String from();

    /** Tên thành phần của ngày cuối. */
    String to();

    /** Câu lỗi đầy đủ, ví dụ "Ngày kết thúc không được trước ngày bắt đầu". */
    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    @Documented
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @interface List {
        DateRange[] value();
    }
}
