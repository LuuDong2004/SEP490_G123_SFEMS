package com.g123.sfems.shared.data.rls;

/**
 * Trả phạm vi trường của yêu cầu đang chạy cho {@link RowSecurityDataSource}.
 * Được gọi ở mỗi lần mượn kết nối nên phải đọc từ cache, không truy vấn database mỗi lần.
 */
public interface DbRowScopeSource {

    DbRowScope current();
}
