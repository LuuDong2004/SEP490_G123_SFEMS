package com.g123.sfems.module.catalog.standard;

/**
 * Một dòng phụ lục khác bộ trước. {@code kind}: {@code ADDED}, {@code CHANGED} ({@code fields} là các phần đổi) hoặc
 * {@code REMOVED}. {@code before} / {@code after} là phần số lượng.
 * {@code normId} là dòng của bộ này, riêng {@code REMOVED} là dòng của bộ trước.
 */
public record StandardChange(
        String kind,
        Long subjectId,
        String subjectName,
        Long normId,
        String name,
        String topic,
        String fields,
        String before,
        String after) {
}
