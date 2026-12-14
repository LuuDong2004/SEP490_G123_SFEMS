package com.g123.sfems.shared.scheduling;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Khoá cho tác vụ hẹn giờ khi chạy nhiều node: mỗi lượt chỉ một node chạy, dùng bảng {@code scheduled_job_locks}.
 * Node nào cập nhật được {@code locked_until} thì chạy. Mốc giờ lấy theo database nên không phụ thuộc đồng hồ từng node.
 * Chạy xong vẫn giữ khoá tới hết {@code atLeast} để node bị trễ không chạy lại. Node chết giữa chừng thì khoá tự hết sau
 * {@code atMost}.
 */
@Component
public class JobLock {

    private static final Logger log = LoggerFactory.getLogger(JobLock.class);

    private final JdbcTemplate jdbc;
    private final String node = ManagementFactory.getRuntimeMXBean().getName();

    public JobLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Chạy {@code work} nếu lượt này chưa node nào nhận. Phải gọi ngoài transaction để khoá commit ngay.
     *
     * @return {@code true} nếu node này đã chạy
     */
    public boolean runExclusive(String name, Duration atMost, Duration atLeast, Runnable work) {
        jdbc.update("INSERT INTO scheduled_job_locks (name, locked_until) VALUES (?, now()) ON CONFLICT (name) DO NOTHING",
                name);
        int taken = jdbc.update("""
                UPDATE scheduled_job_locks
                SET locked_until = now() + ? * INTERVAL '1 second', locked_at = now(), locked_by = ?
                WHERE name = ? AND locked_until <= now()""", atMost.toSeconds(), node, name);
        if (taken == 0) {
            log.debug("Bỏ lượt {}: node khác đang chạy hoặc vừa chạy", name);
            return false;
        }
        try {
            work.run();
        } finally {
            jdbc.update("""
                    UPDATE scheduled_job_locks
                    SET locked_until = GREATEST(now(), locked_at + ? * INTERVAL '1 second')
                    WHERE name = ? AND locked_by = ?""", atLeast.toSeconds(), name, node);
        }
        return true;
    }
}
