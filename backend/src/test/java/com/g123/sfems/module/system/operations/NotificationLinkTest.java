package com.g123.sfems.module.system.operations;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Thông báo đã lưu trong CSDL phải trỏ tới màn đang có, cảnh báo vận hành phải mang loại {@code SYSTEM_ALERT}. */
@SpringBootTest
class NotificationLinkTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void everyStoredLinkOpensAnExistingScreen() {
        List<String> links = jdbc.queryForList("SELECT DISTINCT link FROM notifications WHERE link IS NOT NULL", String.class);
        assertThat(links).allSatisfy(link -> assertThat(CapacityAlertJobTest.SCREEN.matcher(link).find())
                .as("thông báo trỏ %s", link).isTrue());
    }

    @Test
    void operationsWarningsAreSystemAlerts() {
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notifications WHERE type = 'ADMIN_MESSAGE'
                  AND title IN ('Cảnh báo vận hành', 'Sao lưu dữ liệu thất bại')""", Long.class)).isZero();
    }
}
