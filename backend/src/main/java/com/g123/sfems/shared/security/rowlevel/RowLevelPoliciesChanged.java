package com.g123.sfems.shared.security.rowlevel;

/**
 * Bộ chính sách phân quyền dòng vừa được sửa. Phát trong transaction, cache nhận bằng
 * {@code @TransactionalEventListener(AFTER_COMMIT)} rồi báo các node khác qua {@code PostgresEventBus}.
 * Không kèm dữ liệu vì cache luôn nạp lại toàn bộ.
 */
public sealed interface RowLevelPoliciesChanged {

    record Changed() implements RowLevelPoliciesChanged {
    }
}
