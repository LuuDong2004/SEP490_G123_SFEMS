package com.g123.sfems.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.g123.sfems.shared.cache.SharedCache;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.json.JsonMapper;

/**
 * Redis giả trong bộ nhớ cho test (máy dev và CI không có Redis): đủ GET / SET có hạn / SETNX / INCR / EXPIRE mà
 * {@link SharedCache} dùng. Nhiều {@link SharedCache} dựng từ cùng một bản là nhiều node dùng chung một Redis.
 * {@link #down(boolean)} giả Redis sập: mọi lệnh ném lỗi kết nối.
 */
public final class FakeRedis {

    private final Map<String, String> values = new ConcurrentHashMap<>();
    private final Map<String, Long> expiresAt = new ConcurrentHashMap<>();
    private volatile boolean down;
    private final StringRedisTemplate template;

    @SuppressWarnings("unchecked")
    public FakeRedis() {
        template = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(ops);

        when(ops.get(anyString())).thenAnswer(guard(inv -> read(inv.getArgument(0))));
        doAnswer(guard(inv -> {
            write(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2));
            return null;
        })).when(ops).set(anyString(), anyString(), any(Duration.class));
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenAnswer(guard(inv -> {
            synchronized (this) {
                if (read(inv.getArgument(0)) != null) {
                    return false;
                }
                write(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2));
                return true;
            }
        }));
        when(ops.increment(anyString())).thenAnswer(guard(inv -> {
            synchronized (this) {
                String key = inv.getArgument(0);
                String old = read(key);
                long next = (old == null ? 0 : Long.parseLong(old)) + 1;
                values.put(key, Long.toString(next));
                return next;
            }
        }));
        when(template.expire(anyString(), any(Duration.class))).thenAnswer(guard(inv -> {
            String key = inv.getArgument(0);
            Duration ttl = inv.getArgument(1);
            expiresAt.put(key, System.currentTimeMillis() + ttl.toMillis());
            return values.containsKey(key);
        }));
    }

    public StringRedisTemplate template() {
        return template;
    }

    /** Một node ứng dụng nối vào Redis này. */
    @SuppressWarnings("unchecked")
    public SharedCache node() {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(template);
        return new SharedCache(provider, JsonMapper.builder().build());
    }

    /** Node không khai Redis. */
    @SuppressWarnings("unchecked")
    public static SharedCache none() {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return new SharedCache(provider, JsonMapper.builder().build());
    }

    public void down(boolean down) {
        this.down = down;
    }

    /** Giá trị thô theo khoá đầy đủ (gồm tiền tố). */
    public String raw(String fullKey) {
        return read(fullKey);
    }

    private String read(String key) {
        Long until = expiresAt.get(key);
        if (until != null && until <= System.currentTimeMillis()) {
            values.remove(key);
            expiresAt.remove(key);
        }
        return values.get(key);
    }

    private void write(String key, String value, Duration ttl) {
        values.put(key, value);
        expiresAt.put(key, System.currentTimeMillis() + ttl.toMillis());
    }

    private Answer<Object> guard(Answer<Object> answer) {
        return inv -> {
            if (down) {
                throw new RedisConnectionFailureException("Redis giả đang tắt");
            }
            return answer.answer(inv);
        };
    }
}
