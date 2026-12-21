package com.g123.sfems.module.security.user.repo;

import com.g123.sfems.domain.security.user.User;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập tài khoản người dùng. */
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByUsernameIgnoreCase(String username);

    Optional<User> findByEmailIgnoreCase(String email);

    /** Tìm theo tên đăng nhập hoặc email (cả hai đều duy nhất nên không ra hai tài khoản). */
    @Query("select u from User u where lower(u.username) = lower(:identifier) "
            + "or lower(u.email) = lower(:identifier)")
    Optional<User> findByUsernameOrEmail(@Param("identifier") String identifier);

    /** Số tài khoản đang hoạt động giữ vai này. Dùng để chặn khoá hoặc bỏ vai của quản trị viên cuối cùng. */
    @Query("select count(u) from User u join u.roles r "
            + "where r.code = :roleCode and u.status = com.g123.sfems.domain.security.user.UserStatus.ACTIVE")
    long countActiveWithRole(@Param("roleCode") String roleCode);

    /** Số quản trị cấp cao đang hoạt động. Phải còn ít nhất một. */
    @Query("select count(u) from SystemUser u where u.superAdmin = true"
            + " and u.status = com.g123.sfems.domain.security.user.UserStatus.ACTIVE")
    long countActiveSuperAdmins();

    /** Khoá dòng tài khoản khi đếm số lần sai mật khẩu, để nhiều lần thử song song không vượt được ngưỡng khoá. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockById(@Param("id") Long id);

    // Ba truy vấn hẹp cho bộ nhớ đệm quyền (AuthorityCache), không nạp cả thực thể.
    // Đơn vị nằm ở bảng con: trường ở SchoolUser, cơ quan quản lý ở SoUser.
    @Query("select u.status,"
            + " (select su.school.id from SchoolUser su where su.id = u.id),"
            + " (select so.managingBody.id from SoUser so where so.id = u.id),"
            + " u.passwordChangedAt, u.mfaEmail,"
            + " (select su.campus.id from SchoolUser su where su.id = u.id),"
            + " (select su.school.status from SchoolUser su where su.id = u.id)"
            + " from User u where u.id = :id")
    List<Object[]> authorityHeader(@Param("id") Long id);

    @Query("select r.id, r.code from User u join u.roles r where u.id = :id")
    List<Object[]> authorityRoles(@Param("id") Long id);

    @Query("select distinct p.code from User u join u.roles r join r.permissions p where u.id = :id")
    List<String> authorityPermissionCodes(@Param("id") Long id);
}
