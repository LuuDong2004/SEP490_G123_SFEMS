package com.g123.sfems.domain.security.user;

/**
 * Chức vụ của tài khoản Sở hoặc trường, suy từ vai mỗi lần lưu ({@code *_LEADER} là {@link #LEADER}).
 * Chỉ để lọc và hiển thị, quyền vẫn theo vai.
 */
public enum UserPosition {
    /** Lãnh đạo Sở, hiệu trưởng. */
    LEADER,
    /** Chuyên viên Sở, cán bộ trường. */
    STAFF;

    static UserPosition fromRoles(Iterable<String> roleCodes) {
        for (String code : roleCodes) {
            if (code.endsWith("_LEADER")) {
                return LEADER;
            }
        }
        return STAFF;
    }
}
