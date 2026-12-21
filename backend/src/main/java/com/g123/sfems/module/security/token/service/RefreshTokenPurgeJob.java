package com.g123.sfems.module.security.token.service;

import com.g123.sfems.shared.scheduling.JobLock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Xoá refresh token đã hết hạn mỗi đêm. Tách khỏi service để lệnh xoá có giao dịch riêng, nằm trong khoá. */
@Component
public class RefreshTokenPurgeJob {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenPurgeJob.class);

    private final RefreshTokenService tokens;
    private final JobLock lock;

    public RefreshTokenPurgeJob(RefreshTokenService tokens, JobLock lock) {
        this.tokens = tokens;
        this.lock = lock;
    }

    @Scheduled(cron = "${app.refresh-token.purge-cron:0 0 3 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void purge() {
        lock.runExclusive("refresh-token-purge", Duration.ofHours(1), Duration.ofMinutes(10),
                () -> log.info("Đã xoá {} refresh token hết hạn", tokens.purgeExpired(Instant.now())));
    }
}
