package com.g123.sfems.shared.security;

/**
 * Quyền của một người vừa thay đổi. {@code UserService} và {@code RoleService} phát, module {@code auth} nhận để xoá
 * cache quyền. Dùng event vì cache quyền cần {@code UserService}, gọi trực tiếp ngược lại sẽ thành vòng phụ thuộc.
 * Nơi nhận phải dùng {@code @TransactionalEventListener(AFTER_COMMIT)}, vì xoá cache trước commit thì request khác sẽ
 * nạp lại dữ liệu cũ.
 */
public sealed interface AuthoritiesChanged {

    /** Vai trò hoặc trạng thái của một tài khoản thay đổi, hoặc tài khoản bị xoá. */
    record ForUser(long userId) implements AuthoritiesChanged {
    }

    /**
     * Một vai trò thay đổi nên xoá cache quyền của mọi người. Không lọc theo người giữ vai trò đó vì sửa vai trò hiếm khi
     * xảy ra.
     */
    record ForEveryone() implements AuthoritiesChanged {
    }
}
