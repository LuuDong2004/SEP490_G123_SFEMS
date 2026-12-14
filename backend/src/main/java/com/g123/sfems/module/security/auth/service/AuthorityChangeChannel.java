package com.g123.sfems.module.security.auth.service;

import com.g123.sfems.shared.messaging.PostgresEventBus;
import com.g123.sfems.shared.security.AuthoritiesChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Gửi {@link AuthoritiesChanged} tới các node khác qua {@link PostgresEventBus} và nhận sự kiện của chúng.
 * Kênh hỏng thì node khác vẫn đúng lại sau khi bản ghi trong {@link AuthorityCache} hết hạn (tối đa một phút).
 */
@Component
public class AuthorityChangeChannel {

    private static final Logger log = LoggerFactory.getLogger(AuthorityChangeChannel.class);

    /** Nhãn tin của phân hệ này trên kênh dùng chung. */
    static final String KIND = "auth";

    private static final String EVERYONE = "all";
    private static final String ONE_USER = "user";

    private final PostgresEventBus bus;
    private final ApplicationEventPublisher events;

    public AuthorityChangeChannel(PostgresEventBus bus, ApplicationEventPublisher events) {
        this.bus = bus;
        this.events = events;
    }

    /** Báo node khác. Chạy sau {@link AuthorityCache} để node này xoá bộ nhớ đệm trước. */
    @Order(1)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void broadcast(AuthoritiesChanged change) {
        bus.publish(KIND, switch (change) {
            case AuthoritiesChanged.ForUser forUser -> ONE_USER + ":" + forUser.userId();
            case AuthoritiesChanged.ForEveryone ignored -> EVERYONE;
        });
    }

    /** Đổi tin của node khác thành sự kiện cho bộ nhớ đệm. */
    @EventListener
    public void onRemote(PostgresEventBus.RemoteEvent remote) {
        if (!KIND.equals(remote.kind())) {
            return;
        }

        String[] parts = remote.payload().split(":");
        AuthoritiesChanged change = switch (parts[0]) {
            case EVERYONE -> new AuthoritiesChanged.ForEveryone();
            case ONE_USER -> parts.length < 2 ? null : forUser(parts[1]);
            default -> null;
        };

        if (change == null) {
            log.warn("Ignoring unrecognised authority message: {}", remote.payload());
            return;
        }
        events.publishEvent(new Received(change));
    }

    private static AuthoritiesChanged forUser(String id) {
        try {
            return new AuthoritiesChanged.ForUser(Long.parseLong(id));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Thay đổi từ node khác. Tách khỏi {@link AuthoritiesChanged} để lớp này không phát lại tin vừa nhận. */
    public record Received(AuthoritiesChanged change) {
    }
}
