package com.g123.sfems.module.security.role.repo;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.user.UserType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

/** Truy cập vai trò. */
public interface RoleRepository extends JpaRepository<Role, Long>, JpaSpecificationExecutor<Role> {

    /**
     * Used to reject a duplicate code before the unique index does.
     *
     * <p>The index is still what guarantees uniqueness — this only turns the
     * common case into a message naming the field, rather than a 409 about a
     * constraint the person filling in the form has never heard of.
     */
    Optional<Role> findByCodeIgnoreCase(String code);

    /** Chống trùng tên vai trong một loại tài khoản; {@code selfId} = vai đang sửa ({@code -1} khi tạo). */
    boolean existsByRoleTypeAndNameIgnoreCaseAndIdNot(UserType roleType, String name, Long selfId);

    /**
     * Số tài khoản đang mang vai. Khoá ngoại {@code RESTRICT} của {@code user_roles} vẫn là lớp chặn cuối, nhưng lỗi của nó
     * chỉ ra câu chung "vi phạm ràng buộc" (D-002) — đếm trước để báo rõ vai đang gán cho bao nhiêu tài khoản. Đọc bảng nối
     * vai – tài khoản, không đọc bảng của lát người dùng.
     */
    @Query(value = "SELECT count(*) FROM user_roles WHERE role_id = :roleId", nativeQuery = true)
    long countHolders(Long roleId);
}
