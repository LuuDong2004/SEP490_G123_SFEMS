package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.messaging.PostgresEventBus;
import com.g123.sfems.shared.security.rowlevel.RowLevelPoliciesChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Gửi {@link RowLevelPoliciesChanged} tới các node khác và nhận sự kiện của chúng, cùng cách với {@code AuthorityChangeChannel}.
 * Kênh hỏng thì node khác vẫn đúng lại sau khi {@link RowLevelPolicyCache} hết hạn (tối đa một phút).
 */
@Component
public class RowLevelPolicyChannel {

    /** Nhãn tin của phân hệ này trên kênh dùng chung. */
    static final String KIND = "rls";

    private static final String CHANGED = "changed";

    private final PostgresEventBus bus;
    private final ApplicationEventPublisher events;

    public RowLevelPolicyChannel(PostgresEventBus bus, ApplicationEventPublisher events) {
        this.bus = bus;
        this.events = events;
    }

    /** Báo node khác. Chạy sau bộ nhớ đệm để node này áp dụng trước. */
    @Order(1)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void broadcast(RowLevelPoliciesChanged change) {
        bus.publish(KIND, CHANGED);
    }

    /** Đổi tin của node khác thành sự kiện cho bộ nhớ đệm. */
    @EventListener
    public void onRemote(PostgresEventBus.RemoteEvent remote) {
        if (!KIND.equals(remote.kind())) {
            return;
        }
        events.publishEvent(new Received());
    }

    /** Thay đổi từ node khác. Tách khỏi {@link RowLevelPoliciesChanged} để hai node không báo qua lại mãi. */
    public record Received() {
    }
}
