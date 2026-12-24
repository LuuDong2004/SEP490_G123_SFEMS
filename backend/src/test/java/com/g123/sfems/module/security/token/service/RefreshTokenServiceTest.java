package com.g123.sfems.module.security.token.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.token.RefreshToken;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.token.repo.RefreshTokenRepository;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

/** Đóng phiên đúng chủ, dọn token hết hạn và dọn dấu phiên trong bộ nhớ khi không có Redis. */
@SpringBootTest
@Transactional
class RefreshTokenServiceTest {

    @Autowired
    RefreshTokenService service;

    @Autowired
    RefreshTokenRepository repository;

    @Autowired
    RefreshTokenPurgeJob purgeJob;

    @Autowired
    EntityManager entityManager;

    @Autowired
    JdbcTemplate jdbc;

    private final Instant now = Instant.now();
    private User owner;
    private User other;
    private Map<String, Instant> localOpen;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        List<User> users = entityManager.createQuery("select u from User u order by u.id", User.class)
                .setMaxResults(2).getResultList();
        owner = users.get(0);
        other = users.get(1);
        localOpen = (Map<String, Instant>) ReflectionTestUtils.getField(
                AopTestUtils.<RefreshTokenService>getTargetObject(service), "localOpen");
    }

    @Test
    void revokingSomeoneElsesSessionDoesNothing() {
        String session = token(owner, now.plus(Duration.ofDays(1)), null).getSessionId();
        localOpen.put(session, now.plusSeconds(30));

        assertThat(service.revokeSession(other.getId(), session, now)).isFalse();
        assertThat(localOpen).containsKey(session);

        assertThat(service.revokeSession(owner.getId(), session, now)).isTrue();
        assertThat(localOpen).doesNotContainKey(session);
    }

    /** Token đã dùng nhưng chưa hết hạn phải còn, vì cần nó để nhận ra token bị dùng lại. */
    @Test
    void purgeKeepsRevokedTokensUntilTheyExpire() {
        RefreshToken used = token(owner, now.plus(Duration.ofDays(1)), now.minus(Duration.ofHours(2)));
        RefreshToken open = token(owner, now.plus(Duration.ofDays(1)), null);
        RefreshToken expired = token(owner, now.minusSeconds(5), null);
        RefreshToken expiredUsed = token(owner, now.minusSeconds(5), now.minus(Duration.ofHours(2)));
        entityManager.flush();

        service.purgeExpired(now);
        entityManager.clear();

        assertThat(repository.existsById(used.getId())).isTrue();
        assertThat(repository.existsById(open.getId())).isTrue();
        assertThat(repository.existsById(expired.getId())).isFalse();
        assertThat(repository.existsById(expiredUsed.getId())).isFalse();
    }

    @Test
    void nightlyJobPurgesExpiredTokens() {
        RefreshToken expired = token(owner, now.minusSeconds(5), null);
        // Lượt thật vừa chạy thì khoá còn giữ. Test nằm trong giao dịch nên dòng khoá được hoàn lại.
        jdbc.update("DELETE FROM scheduled_job_locks WHERE name = 'refresh-token-purge'");

        purgeJob.purge();
        entityManager.clear();

        assertThat(repository.existsById(expired.getId())).isFalse();
    }

    @Test
    void expiredLocalMarksAreForgotten() {
        localOpen.put("test-cu", now.minusSeconds(1));
        localOpen.put("test-con-han", now.plusSeconds(20));
        try {
            AopTestUtils.<RefreshTokenService>getTargetObject(service).forgetLocalMarks(now);
            assertThat(localOpen).doesNotContainKey("test-cu").containsKey("test-con-han");
        } finally {
            localOpen.remove("test-cu");
            localOpen.remove("test-con-han");
        }
    }

    private RefreshToken token(User user, Instant expiresAt, Instant revokedAt) {
        RefreshToken token = new RefreshToken(user, UUID.randomUUID().toString().replace("-", "").repeat(2), expiresAt,
                UUID.randomUUID().toString(), now.minus(Duration.ofDays(1)), null, null);
        if (revokedAt != null) {
            token.revoke(revokedAt);
        }
        return repository.saveAndFlush(token);
    }
}
