package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.AuthoritiesChanged;
import com.g123.sfems.shared.security.rowlevel.RowLevelPoliciesChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Khi chính sách phạm vi dòng đổi thì phát {@link AuthoritiesChanged.ForEveryone} để bộ nhớ đệm quyền tính lại dấu phiên
 * bản và đẩy quyền mới cho các tab đang mở.
 *
 * <p>Phải chạy sau {@link RowLevelPolicyCache} (0) và {@link RowLevelPolicyChannel} (1). Chạy trước thì dấu phiên bản được
 * tính từ bộ chính sách cũ.
 */
@Component
public class RowLevelAuthoritySync {

    private final ApplicationEventPublisher events;

    public RowLevelAuthoritySync(ApplicationEventPublisher events) {
        this.events = events;
    }

    @Order(2)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPoliciesChanged(RowLevelPoliciesChanged change) {
        // Sự kiện này phát ngoài giao dịch, bên nhận có fallbackExecution nên vẫn chạy.
        events.publishEvent(new AuthoritiesChanged.ForEveryone());
    }
}
