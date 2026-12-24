package com.g123.sfems.domain.catalog.enums;

/**
 * Một giá trị của danh mục cố định, nằm trong code vì nghiệp vụ rẽ nhánh theo từng giá trị.
 * {@link #code()} là mã danh mục, {@link #label()} là nhãn tiếng Việt trên màn hình.
 */
public interface LabeledEnum {

    String code();

    String label();
}
