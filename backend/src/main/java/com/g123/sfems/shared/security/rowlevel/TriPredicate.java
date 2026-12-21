package com.g123.sfems.shared.security.rowlevel;

/**
 * Điều kiện của chính sách khai trong code, kiểm trên entity đã nạp. Phải viết tay và giữ khớp với {@code Specification}
 * đi kèm, nên mỗi chính sách loại này cần một test so kết quả hai bên.
 */
@FunctionalInterface
public interface TriPredicate<T> {

    Tri test(T entity, RowLevelPrincipal principal);
}
