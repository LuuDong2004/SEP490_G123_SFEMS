package com.g123.sfems.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Bật các tác vụ định kỳ. Tác vụ mới phải bọc trong {@code JobLock.runExclusive}, nếu không thì mỗi node chạy một lần.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
