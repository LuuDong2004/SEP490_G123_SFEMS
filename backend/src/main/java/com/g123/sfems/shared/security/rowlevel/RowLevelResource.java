package com.g123.sfems.shared.security.rowlevel;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Đánh dấu entity được phân quyền dòng và khai tên resource của nó. Tên phải trùng với {@code routes.tsx}, mã quyền và
 * đường dẫn API.
 * Mỗi resource cần đúng một bean {@link RowLevelPolicySet}. Thiếu một trong hai thì {@code RowLevelMetadataValidator}
 * không cho ứng dụng khởi động.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface RowLevelResource {

    /** Tên resource. */
    String value();
}
