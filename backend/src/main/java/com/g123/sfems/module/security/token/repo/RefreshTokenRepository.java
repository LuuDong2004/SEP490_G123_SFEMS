package com.g123.sfems.module.security.token.repo;

import com.g123.sfems.domain.security.token.RefreshToken;
import com.g123.sfems.domain.security.user.User;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập refresh token của các phiên đăng nhập. */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** Tìm token theo bản băm. Token gốc không lưu ở đâu cả. */
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /** Như trên nhưng khoá dòng, để hai lần làm mới cùng lúc bằng một token thì lần sau thấy token đã dùng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshToken t where t.tokenHash = :tokenHash")
    Optional<RefreshToken> lockByTokenHash(@Param("tokenHash") String tokenHash);

    /** Phiên còn token dùng được không. Dùng khi Redis không có câu trả lời. */
    boolean existsBySessionIdAndRevokedAtIsNullAndExpiresAtAfter(String sessionId, Instant now);

    /** Token chưa thu hồi của một phiên. */
    List<RefreshToken> findBySessionIdAndRevokedAtIsNull(String sessionId);

    List<RefreshToken> findByUserAndRevokedAtIsNull(User user);

    /** Token còn dùng được của một tài khoản, mỗi token là một phiên đang mở. */
    @Query("select t from RefreshToken t where t.user.id = :userId and t.revokedAt is null and t.expiresAt > :now"
            + " order by t.createdAt desc")
    List<RefreshToken> findOpen(@Param("userId") Long userId, @Param("now") Instant now);

    /** Xoá token đã hết hạn hoặc đã thu hồi. Token thu hồi bị xoá rồi thì không còn phát hiện được việc dùng lại nó. */
    @Modifying
    @Query("delete from RefreshToken t where t.expiresAt < :before or t.revokedAt is not null")
    int deleteSpent(@Param("before") Instant before);
}
