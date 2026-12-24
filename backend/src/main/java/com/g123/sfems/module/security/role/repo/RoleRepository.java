package com.g123.sfems.module.security.role.repo;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.user.UserType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

/** Truy cập vai trò. */
public interface RoleRepository extends JpaRepository<Role, Long>, JpaSpecificationExecutor<Role> {

    /** Kiểm trùng mã trước khi lưu để báo lỗi đúng ô. Chỉ mục duy nhất ở CSDL vẫn là lớp chặn cuối. */
    Optional<Role> findByCodeIgnoreCase(String code);

    /** Kiểm trùng tên vai trong cùng loại tài khoản. {@code selfId} là vai đang sửa, {@code -1} khi tạo mới. */
    boolean existsByRoleTypeAndNameIgnoreCaseAndIdNot(UserType roleType, String name, Long selfId);

    /**
     * Số tài khoản đang mang vai, để báo rõ khi xoá. Khoá ngoại của {@code user_roles} vẫn chặn, nhưng lỗi của nó chỉ ra câu
     * chung chung.
     */
    @Query(value = "SELECT count(*) FROM user_roles WHERE role_id = :roleId", nativeQuery = true)
    long countHolders(Long roleId);
}
