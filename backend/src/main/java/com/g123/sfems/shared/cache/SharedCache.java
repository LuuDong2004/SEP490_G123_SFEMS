package com.g123.sfems.shared.cache;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

/**
 * Cache Redis dùng chung giữa các node, lớp thứ hai sau cache trong từng node. Database vẫn là nguồn dữ liệu chính.
 * Redis chưa khai hoặc lỗi thì mọi hàm trả "không có" để nơi gọi đọc lại từ database. Gọi lỗi một lần thì bỏ qua Redis
 * {@value #BACKOFF_SECONDS} giây, để các yêu cầu sau không phải chờ hết {@code app.cache.redis.timeout}.
 * Giá trị lưu dạng JSON nên không lưu entity JPA hay đối tượng có vòng.
 */
@Component
public class SharedCache {

    private static final Logger log = LoggerFactory.getLogger(SharedCache.class);

    public static final String PREFIX = "qltb:";
    static final long BACKOFF_SECONDS = 30;

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();
    private final AtomicLong errors = new AtomicLong();
    private volatile long downUntil;

    public SharedCache(ObjectProvider<StringRedisTemplate> redis, ObjectMapper json) {
        this.redis = redis.getIfAvailable();
        this.json = json;
    }

    /** Redis đã khai và không trong thời gian bỏ qua sau lỗi. */
    public boolean available() {
        return redis != null && System.currentTimeMillis() >= downUntil;
    }

    public boolean configured() {
        return redis != null;
    }

    public JavaType type(Class<?> type) {
        return json.getTypeFactory().constructType(type);
    }

    public JavaType mapType(Class<?> key, Class<?> value) {
        return json.getTypeFactory().constructMapType(LinkedHashMap.class, key, value);
    }

    public <T> Optional<T> get(String key, JavaType type) {
        String raw = getRaw(key);
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(json.readValue(raw, type));
        } catch (JacksonException e) {
            // Cấu trúc dữ liệu đổi giữa hai bản phát hành thì coi như không có, lần tính sau ghi đè.
            log.debug("Bỏ giá trị cache không đọc được {}: {}", key, e.getMessage());
            return Optional.empty();
        }
    }

    public void put(String key, Object value, Duration ttl) {
        if (!available()) {
            return;
        }
        String raw;
        try {
            raw = json.writeValueAsString(value);
        } catch (JacksonException e) {
            log.warn("Không ghi được {} vào cache dùng chung: {}", key, e.getMessage());
            return;
        }
        putRaw(key, raw, ttl);
    }

    /** Đọc chuỗi thô, dùng cho giá trị nhỏ đọc nhiều như cờ phiên. */
    public String getRaw(String key) {
        if (!available()) {
            return null;
        }
        try {
            String value = redis.opsForValue().get(PREFIX + key);
            (value == null ? misses : hits).incrementAndGet();
            return value;
        } catch (RuntimeException e) {
            failed(e);
            return null;
        }
    }

    public void putRaw(String key, String value, Duration ttl) {
        if (!available()) {
            return;
        }
        try {
            redis.opsForValue().set(PREFIX + key, value, ttl);
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    /** Chỉ ghi khi khoá chưa có, để giá trị cũ ghi sau không đè lên giá trị mới. */
    public void putRawIfAbsent(String key, String value, Duration ttl) {
        if (!available()) {
            return;
        }
        try {
            redis.opsForValue().setIfAbsent(PREFIX + key, value, ttl);
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    /**
     * Bộ đếm chung cho mọi node, hết hạn sau {@code ttl} tính từ lần đếm đầu, dùng cho giới hạn tần suất.
     * Trả {@code null} khi không dùng được Redis, nơi gọi tự đếm trong bộ nhớ.
     */
    public Long increment(String key, Duration ttl) {
        if (!available()) {
            return null;
        }
        try {
            Long value = redis.opsForValue().increment(PREFIX + key);
            if (value != null && value == 1) {
                redis.expire(PREFIX + key, ttl);
            }
            return value;
        } catch (RuntimeException e) {
            failed(e);
            return null;
        }
    }

    /**
     * Chạy sau khi transaction hiện tại commit, hoặc ngay nếu không có transaction. Ghi Redis trước commit mà transaction
     * rollback thì cache sẽ sai với database.
     */
    public void afterCommit(Runnable work) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            work.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                work.run();
            }
        });
    }

    /** Số liệu cho màn Giám sát hệ thống: trúng / trượt / lỗi của node này và bộ nhớ của Redis. */
    public Stats stats() {
        Long used = null;
        Long max = null;
        Long keys = null;
        boolean up = false;
        if (available()) {
            try {
                Properties memory = redis.execute((RedisCallback<Properties>) c -> c.serverCommands().info("memory"));
                used = number(memory, "used_memory");
                max = number(memory, "maxmemory");
                keys = redis.execute((RedisCallback<Long>) c -> c.serverCommands().dbSize());
                up = true;
            } catch (RuntimeException e) {
                failed(e);
            }
        }
        long h = hits.get();
        long m = misses.get();
        Double hitRate = h + m == 0 ? null : (double) h / (h + m);
        return new Stats(configured(), up, h, m, errors.get(), hitRate, used, max, keys);
    }

    /** {@code maxMemory} bằng 0 là Redis không đặt giới hạn. */
    public record Stats(boolean configured, boolean up, long hits, long misses, long errors, Double hitRate,
                        Long usedMemory, Long maxMemory, Long keys) {
    }

    private static Long number(Properties properties, String name) {
        String value = properties == null ? null : properties.getProperty(name);
        try {
            return value == null ? null : Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void failed(RuntimeException e) {
        errors.incrementAndGet();
        boolean wasUp = System.currentTimeMillis() >= downUntil;
        downUntil = System.currentTimeMillis() + BACKOFF_SECONDS * 1000;
        if (wasUp) {
            log.warn("Redis không trả lời ({}) — đọc thẳng CSDL trong {} giây", e.getMessage(), BACKOFF_SECONDS);
        }
    }
}
