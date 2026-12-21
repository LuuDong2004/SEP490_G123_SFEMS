package com.g123.sfems.domain.security.user;

import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.School;

/**
 * Loại tài khoản: Quản trị, Sở, Trường. Cũng là loại của vai, tài khoản chỉ mang vai cùng loại.
 * Cố định từ lúc tạo. Lưu ở {@code users.user_type}, là cột phân loại của kế thừa {@link User}.
 */
public enum UserType {
    /** Quản trị hệ thống, không gắn đơn vị. */
    SYSTEM("Quản trị hệ thống"),
    /** Lãnh đạo, chuyên viên Sở GD&ĐT. */
    SO("Sở GD&ĐT"),
    /** Lãnh đạo trường, cán bộ thiết bị. */
    SCHOOL("Trường học");

    private final String label;

    UserType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Loại suy từ đơn vị công tác: có trường là SCHOOL, có cơ quan quản lý là SO, không có gì là SYSTEM. */
    public static UserType of(School school, DepartmentOfEducation managingBody) {
        if (school != null) {
            return SCHOOL;
        }
        if (managingBody != null) {
            return SO;
        }
        return SYSTEM;
    }
}
