package com.g123.sfems.domain.catalog.coderule;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Quy tắc sinh mã tự động cho một danh mục, mỗi danh mục đích ({@link #target}) có tối đa một quy tắc.
 * Mã kế tiếp = {@code prefix + (currentNumber + 1) đệm 0 cho đủ numberLength + suffix}.
 * {@code numberLength} chỉ là độ rộng phần số. Bộ đếm không quay về 0.
 */
@Entity
@Table(name = "code_rules")
public class CodeRule extends CatalogEntity {

    @Column(nullable = false, length = 64, unique = true)
    private String target;

    @Column(length = 20)
    private String prefix;

    @Column(length = 20)
    private String suffix;

    @Column(name = "number_length", nullable = false)
    private Integer numberLength = 4;

    @Column(name = "current_number", nullable = false)
    private Long currentNumber = 0L;

    public String getTarget() {
        return target;
    }

    public void setTarget(String target) {
        this.target = target;
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public String getSuffix() {
        return suffix;
    }

    public void setSuffix(String suffix) {
        this.suffix = suffix;
    }

    public Integer getNumberLength() {
        return numberLength;
    }

    public void setNumberLength(Integer numberLength) {
        this.numberLength = numberLength;
    }

    public Long getCurrentNumber() {
        return currentNumber;
    }

    public void setCurrentNumber(Long currentNumber) {
        this.currentNumber = currentNumber;
    }

    /** Mã mà số {@code number} sẽ cho ra theo quy tắc này. */
    public String format(long number) {
        return format(prefix, suffix, numberLength, number);
    }

    public static String format(String prefix, String suffix, Integer numberLength, long number) {
        int width = numberLength == null ? 0 : numberLength;
        String digits = width > 0 ? String.format("%0" + width + "d", number) : Long.toString(number);
        return (prefix == null ? "" : prefix) + digits + (suffix == null ? "" : suffix);
    }
}
