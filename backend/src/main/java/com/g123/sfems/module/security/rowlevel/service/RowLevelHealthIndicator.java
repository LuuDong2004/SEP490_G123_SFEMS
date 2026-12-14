package com.g123.sfems.module.security.rowlevel.service;

import java.util.List;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Báo {@code DOWN} khi có chính sách bị tự tắt vì hỏng. Hệ thống vẫn chạy nhưng người vận hành phải biết có một lớp bảo vệ
 * không còn áp dụng.
 */
@Component("rowLevelSecurity")
public class RowLevelHealthIndicator implements HealthIndicator {

    private final RowLevelPolicyCache cache;

    public RowLevelHealthIndicator(RowLevelPolicyCache cache) {
        this.cache = cache;
    }

    @Override
    public Health health() {
        List<RowLevelPolicyCache.Quarantined> quarantined = cache.quarantined();
        if (quarantined.isEmpty()) {
            return Health.up().withDetail("generation", cache.generation()).build();
        }
        return Health.down()
                .withDetail("generation", cache.generation())
                .withDetail("quarantined", quarantined.stream()
                        .map(policy -> "#%d %s %s:%s — %s".formatted(
                                policy.policyId(), policy.kind(), policy.resource(),
                                policy.action(), policy.reason()))
                        .toList())
                .build();
    }
}
