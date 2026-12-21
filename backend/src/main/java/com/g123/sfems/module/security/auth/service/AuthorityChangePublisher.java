package com.g123.sfems.module.security.auth.service;

import com.g123.sfems.module.security.auth.api.dto.AuthoritiesResponse;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.security.AuthoritiesChanged;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Đẩy quyền mới qua WebSocket khi quyền đổi, để tab đang để yên cũng nhận được ngay.
 *
 * <p>Header {@code X-Auth-Version} vẫn cần vì nó hoạt động cả khi socket đang nối lại hoặc bị proxy chặn. Hai đường mang
 * cùng dấu phiên bản nên tới trước hay sau đều như nhau. Tin gửi nguyên bộ quyền để giao diện không phải gọi API đọc lại.
 */
@Component
public class AuthorityChangePublisher {

    private static final Logger log = LoggerFactory.getLogger(AuthorityChangePublisher.class);

    /**
     * Kênh giao diện đăng ký nghe, chưa gồm tiền tố {@code /user}. Kênh này chỉ cần đã đăng nhập, không cần mã quyền
     * (xem {@code StompAuthChannelInterceptor}).
     */
    public static final String DESTINATION = "/queue/auth";

    private final SimpMessagingTemplate messaging;
    private final SimpUserRegistry users;
    private final AuthorizationService authorizationService;

    // Để tin đẩy có cả các resource bị giới hạn dòng, giống GET /auth/permissions.
    private final RowLevelSecurity rowLevel;

    /** Số người được đẩy liên tiếp trước mỗi lần nghỉ {@link #PUSH_PAUSE_MS}. */
    private static final int PUSH_BATCH = 100;
    private static final long PUSH_PAUSE_MS = 50;

    /** Chỉ một luồng nền, để các lượt đẩy cho mọi người không chạy chồng lên nhau. */
    private final ExecutorService pushExecutor = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("authority-push").daemon().factory());
    private final AtomicBoolean everyoneDirty = new AtomicBoolean();
    private final AtomicBoolean everyoneRunning = new AtomicBoolean();

    public AuthorityChangePublisher(SimpMessagingTemplate messaging,
                                    SimpUserRegistry users,
                                    AuthorizationService authorizationService,
                                    RowLevelSecurity rowLevel) {
        this.messaging = messaging;
        this.users = users;
        this.authorizationService = authorizationService;
        this.rowLevel = rowLevel;
    }

    /**
     * Quyền đổi trên node này. Chạy sau cùng: {@link AuthorityCache} xoá bộ nhớ đệm (0), {@link AuthorityChangeChannel}
     * báo node khác (1), rồi mới đẩy. Đẩy trước khi xoá là gửi quyền cũ.
     */
    @Order(2)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLocalChange(AuthoritiesChanged change) {
        push(change);
    }

    /** Quyền đổi ở node khác. Mỗi node chỉ đẩy cho các kết nối của chính nó. */
    @Order(2)
    @EventListener
    public void onRemoteChange(AuthorityChangeChannel.Received received) {
        push(received.change());
    }

    private void push(AuthoritiesChanged change) {
        switch (change) {
            case AuthoritiesChanged.ForUser forUser -> send(String.valueOf(forUser.userId()));
            case AuthoritiesChanged.ForEveryone ignored -> {
                // Báo mọi tài khoản đang kết nối, không dò xem ai giữ vai vừa sửa.
                // Chạy ở luồng nền: bộ nhớ đệm vừa bị xoá nên mỗi người là một lần đọc CSDL. Làm ngay trong luồng này
                // sẽ giữ chân người bấm Lưu, hoặc chặn các tin khác trên PostgresEventBus.
                requestPushToEveryone();
            }
        }
    }

    /**
     * Xếp một lượt đẩy cho mọi người vào luồng nền. Nhiều thay đổi liên tiếp gộp thành một lượt, vì lượt sau cùng luôn đọc
     * quyền mới nhất.
     */
    private void requestPushToEveryone() {
        everyoneDirty.set(true);
        if (everyoneRunning.compareAndSet(false, true)) {
            pushExecutor.execute(this::drainEveryone);
        }
    }

    private void drainEveryone() {
        try {
            while (everyoneDirty.getAndSet(false)) {
                List<SimpUser> connected = List.copyOf(users.getUsers());
                log.debug("Pushing authority change to {} connected account(s)", connected.size());
                int sent = 0;
                for (SimpUser user : connected) {
                    try {
                        send(user.getName());
                    } catch (RuntimeException e) {
                        // Lỗi ở một người không được dừng cả lượt. Người đó vẫn nhận quyền mới qua X-Auth-Version.
                        log.warn("Could not push authorities to {}", user.getName(), e);
                    }
                    // Nghỉ ngắn sau mỗi lô để lượt đẩy không chiếm hết kết nối CSDL.
                    if (++sent % PUSH_BATCH == 0) {
                        Thread.sleep(PUSH_PAUSE_MS);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            everyoneRunning.set(false);
            // Có thay đổi tới đúng lúc vòng lặp vừa thoát thì chạy thêm một lượt.
            if (everyoneDirty.get() && everyoneRunning.compareAndSet(false, true)) {
                pushExecutor.execute(this::drainEveryone);
            }
        }
    }

    @PreDestroy
    void shutdown() {
        pushExecutor.shutdownNow();
    }

    /** Gửi quyền hiện tại cho một tài khoản. Người không kết nối ở node này thì broker tự bỏ tin. */
    private void send(String name) {
        long userId;
        try {
            userId = Long.parseLong(name);
        } catch (NumberFormatException e) {
            // Tên principal luôn là id tài khoản, tên khác thì bỏ qua.
            return;
        }

        authorizationService.entryOf(userId)
                .filter(AuthorityCache.Entry::canSignIn)
                .ifPresent(entry -> messaging.convertAndSendToUser(
                        name,
                        DESTINATION,
                        // Phải giống hệt phản hồi của /auth/permissions.
                        AuthoritiesResponse.from(entry, rowLevel.scopedResourcesFor(userId))));
    }
}
