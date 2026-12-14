package com.g123.sfems.shared.messaging;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.UUID;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Gửi tin ngắn giữa các node bằng {@code LISTEN}/{@code NOTIFY} của PostgreSQL. Node đang tắt sẽ mất tin và không có
 * gửi lại, nên chỉ coi tin là dấu hiệu cần đọc lại dữ liệu.
 *
 * <p>{@code LISTEN} gắn với một session nên phải giữ riêng một kết nối ngoài pool cho mỗi node, nhớ tính thêm khi đặt
 * {@code maximumPoolSize}.
 *
 * <p>Tin nhận được phát lại bằng {@link RemoteEvent} trong ứng dụng, để lớp vừa gửi vừa nhận tin không tạo vòng phụ thuộc
 * bean.
 */
@Component
public class PostgresEventBus implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(PostgresEventBus.class);

    /** Viết thường vì PostgreSQL tự đổi tên kênh về chữ thường. */
    static final String CHANNEL = "dth_events";

    /** Thời gian chờ mỗi lần poll trước khi kiểm lại {@code running}. */
    private static final int POLL_TIMEOUT_MS = 5_000;

    private static final long RECONNECT_DELAY_MS = 5_000;

    /** Phân biệt tin của node này với node khác, vì PostgreSQL gửi tin cho cả node phát. */
    private final String nodeId = UUID.randomUUID().toString().substring(0, 8);

    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher events;
    private final String url;
    private final String username;
    private final String password;

    private volatile boolean running;
    private volatile Connection connection;
    private Thread listener;

    public PostgresEventBus(
            JdbcTemplate jdbcTemplate,
            ApplicationEventPublisher events,
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        this.jdbcTemplate = jdbcTemplate;
        this.events = events;
        this.url = url;
        this.username = username;
        this.password = password;
    }

    /**
     * Gửi tin tới các node khác. Trong transaction thì tin chỉ đi sau khi commit.
     *
     * @param kind    loại tin, ví dụ {@code auth}, không được chứa dấu hai chấm
     * @param payload nội dung ngắn, PostgreSQL giới hạn 8000 byte mỗi tin
     */
    public void publish(String kind, String payload) {
        try {
            jdbcTemplate.queryForObject(
                    "select pg_notify(?, ?)", String.class, CHANNEL, "%s:%s:%s".formatted(nodeId, kind, payload));
        } catch (RuntimeException e) {
            // Node này đã tự áp thay đổi rồi, gửi lỗi thì các node khác chỉ cập nhật chậm hơn nên không làm hỏng yêu cầu.
            log.warn("Could not publish {} event — other nodes will not hear about it", kind, e);
        }
    }

    @Override
    public void start() {
        running = true;
        listener = Thread.ofPlatform()
                .name("postgres-event-bus")
                .daemon()
                .start(this::listen);
    }

    @Override
    public void stop() {
        running = false;
        Connection open = connection;
        if (open != null) {
            // Đóng kết nối mới dừng được poll, interrupt không có tác dụng vì thread đang chờ đọc socket.
            try {
                open.close();
            } catch (Exception e) {
                log.debug("Closing the notification connection failed", e);
            }
        }
        if (listener != null) {
            listener.interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void listen() {
        while (running) {
            try (Connection conn = DriverManager.getConnection(url, username, password)) {
                connection = conn;
                try (Statement statement = conn.createStatement()) {
                    statement.execute("LISTEN " + CHANNEL);
                }
                log.info("Listening on {} as node {}", CHANNEL, nodeId);

                PGConnection pg = conn.unwrap(PGConnection.class);
                while (running) {
                    PGNotification[] notifications = pg.getNotifications(POLL_TIMEOUT_MS);
                    if (notifications != null) {
                        for (PGNotification notification : notifications) {
                            receive(notification.getParameter());
                        }
                    }
                }
            } catch (Exception e) {
                if (running) {
                    log.warn("Event bus connection dropped; retrying in {}ms", RECONNECT_DELAY_MS, e);
                    sleep();
                }
            } finally {
                connection = null;
            }
        }
        log.info("Event bus stopped");
    }

    private void receive(String message) {
        // Ba phần: node, loại, nội dung. Nội dung có thể chứa dấu hai chấm nên giới hạn số phần khi tách.
        String[] parts = message.split(":", 3);
        if (parts.length < 3 || nodeId.equals(parts[0])) {
            // Tin do chính node này gửi, hoặc tin sai dạng.
            return;
        }
        log.debug("Received {} event from node {}", parts[1], parts[0]);
        events.publishEvent(new RemoteEvent(parts[1], parts[2]));
    }

    /** Tin đến từ node khác. Dùng kiểu riêng để nơi nhận không gửi lại tin này, tránh hai node báo nhau mãi. */
    public record RemoteEvent(String kind, String payload) {
    }

    private static void sleep() {
        try {
            Thread.sleep(RECONNECT_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
