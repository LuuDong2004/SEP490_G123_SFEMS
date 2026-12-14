package com.g123.sfems.shared.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Đánh dấu endpoint chạy truy vấn nặng (báo cáo, trang chủ, tổng hợp toàn ngành). {@link RequestThrottle} giới hạn số
 * truy vấn nặng chạy cùng lúc của mỗi người.
 * Đường dẫn xuất tệp ({@code /export}, {@code .xlsx}) tự được tính là nặng, không cần gắn.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface HeavyQuery {
}
