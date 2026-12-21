package com.g123.sfems.module.security.auth.service;

import com.g123.sfems.shared.data.rls.RowSecurityDataSource;
import com.g123.sfems.module.security.user.service.UserService;
import com.g123.sfems.shared.security.AuthoritiesChanged;
import com.g123.sfems.shared.security.rowlevel.RowLevelGeneration;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bộ nhớ đệm quyền của từng tài khoản, để mỗi yêu cầu và mỗi tin WebSocket không phải đọc CSDL.
 *
 * <p>Một bản ghi bị xoá khi:
 * <ul>
 *   <li>có sự kiện đổi quyền trên node này, sau khi giao dịch commit</li>
 *   <li>node khác báo đổi quyền qua {@link AuthorityChangeChannel}</li>
 *   <li>quá {@value #TTL_SECONDS} giây, phòng khi có chỗ quên phát sự kiện</li>
 * </ul>
 */
@Component
public class AuthorityCache {

    /** Hạn phòng hờ, bình thường bản ghi bị xoá bằng sự kiện trước đó. */
    static final long TTL_SECONDS = 60;

    private static final Duration TTL = Duration.ofSeconds(TTL_SECONDS);

    /** Hạn của từng bản ghi được rút ngắn ngẫu nhiên trong khoảng này, xem {@code Entry.jitter}. */
    static final long JITTER_SECONDS = 20;

    /** Giới hạn bộ nhớ. Vượt ngưỡng thì xoá sạch rồi nạp lại dần. */
    private static final int MAX_ENTRIES = 50_000;

    private final ConcurrentHashMap<Long, Entry> entries = new ConcurrentHashMap<>();

    /** Các lần nạp đang chạy theo tài khoản, để nhiều yêu cầu cùng lúc chờ chung một lần nạp. */
    private final ConcurrentHashMap<Long, CompletableFuture<Entry>> loading = new ConcurrentHashMap<>();

    /** Tăng mỗi lần xoá, để bản nạp dở trước lúc xoá không bị lưu lại. */
    private final AtomicLong generation = new AtomicLong();

    private final UserService userService;

    /**
     * Dấu phiên bản của bộ chính sách phạm vi dòng, gộp vào dấu của quyền. Nhờ vậy đổi chính sách cũng báo tới giao diện
     * qua header {@code X-Auth-Version}. Dùng interface ở {@code shared/} để hai phân hệ không phụ thuộc vòng.
     */
    private final RowLevelGeneration policies;

    public AuthorityCache(UserService userService, RowLevelGeneration policies) {
        this.userService = userService;
        this.policies = policies;
    }

    /** Quyền của một tài khoản, rỗng nếu không có tài khoản. Kèm {@code canSignIn} để nơi gọi từ chối tài khoản bị khoá. */
    public Optional<Entry> get(long userId) {
        Entry cached = entries.get(userId);
        if (cached != null && !cached.isExpired()) {
            return Optional.of(cached);
        }

        // Một trang mở ra gọi vài yêu cầu song song, gộp lại để mỗi tài khoản chỉ nạp một lần.
        CompletableFuture<Entry> mine = new CompletableFuture<>();
        CompletableFuture<Entry> running = loading.putIfAbsent(userId, mine);
        if (running != null) {
            return Optional.ofNullable(await(running));
        }
        try {
            // Đọc trước khi nạp. Nếu có lần xoá xảy ra giữa chừng thì bản vừa nạp có thể đã cũ, chỉ trả về chứ không lưu.
            long generationAtStart = generation.get();
            Entry loaded = load(userId);
            if (loaded == null) {
                entries.remove(userId);
            } else if (generation.get() == generationAtStart) {
                if (entries.size() >= MAX_ENTRIES) {
                    entries.clear();
                }
                entries.put(userId, loaded);
            }
            mine.complete(loaded);
            return Optional.ofNullable(loaded);
        } catch (RuntimeException | Error e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            loading.remove(userId, mine);
        }
    }

    private static Entry await(CompletableFuture<Entry> running) {
        try {
            return running.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw e;
        }
    }

    /**
     * Dấu phiên bản quyền của tài khoản, gửi kèm mọi phản hồi qua header {@code X-Auth-Version}.
     * Tính từ chính các mã quyền nên mọi node ra cùng giá trị, không cần bộ đếm dùng chung.
     */
    public String versionFor(long userId) {
        return get(userId).map(Entry::version).orElse("none");
    }

    public void evict(long userId) {
        generation.incrementAndGet();
        entries.remove(userId);
    }

    public void evictAll() {
        generation.incrementAndGet();
        entries.clear();
    }

    /**
     * Đổi quyền trên node này. Chạy trước {@link AuthorityChangeChannel} để node này xoá xong mới báo node khác.
     * {@code fallbackExecution} để sự kiện phát ngoài giao dịch không bị bỏ qua.
     */
    @Order(0)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLocalChange(AuthoritiesChanged change) {
        apply(change);
    }

    /** Đổi quyền từ node khác. Giao dịch đã commit ở bên đó nên dùng {@link EventListener} thường. */
    @Order(0)
    @EventListener
    public void onRemoteChange(AuthorityChangeChannel.Received received) {
        apply(received.change());
    }

    private void apply(AuthoritiesChanged change) {
        switch (change) {
            case AuthoritiesChanged.ForUser forUser -> evict(forUser.userId());
            case AuthoritiesChanged.ForEveryone ignored -> evictAll();
        }
    }

    private Entry load(long userId) {
        // Không gắn phạm vi trường cho kết nối của lần nạp này: dò phạm vi lại cần chính các quyền đang nạp,
        // luồng sẽ tự chờ nó mãi.
        return RowSecurityDataSource.unscoped(() -> userService.authorityFacts(userId)
                .map(facts -> Entry.of(facts, policies.generation()))
                .orElse(null));
    }

    /**
     * Quyền đã lưu của một tài khoản.
     *
     * @param canSignIn         tài khoản được gửi yêu cầu hay không
     * @param authorities       danh sách {@code @PreAuthorize} đọc: mã quyền và vai có tiền tố {@code ROLE_}
     * @param roles             mã vai trả cho giao diện
     * @param permissions       mã quyền trả cho giao diện, đã sắp xếp
     * @param roleIds           id các vai, chính sách phạm vi dòng tra theo id này
     * @param schoolId          trường của tài khoản, hoặc null. Đầu vào của phạm vi dòng nên đổi trường phải xoá bản ghi này
     * @param managingBodyId    cơ quan quản lý của tài khoản, hoặc null. Đầu vào của phạm vi dòng cho tài khoản Sở
     * @param campusId          cơ sở của tài khoản trường, null là cả trường. Đổi cũng phải xoá bản ghi này
     * @param version           xem {@link #versionFor(long)}
     * @param passwordChangedAt lần đổi mật khẩu gần nhất
     * @param secondFactor      đã bật xác thực qua email, {@code AdminPortalGuard} đọc ở mỗi yêu cầu của tài khoản SYSTEM
     * @param loadedAt          thời điểm nạp, để tính hạn
     */
    public record Entry(
            boolean canSignIn,
            Collection<GrantedAuthority> authorities,
            List<String> roles,
            List<String> permissions,
            Set<Long> roleIds,
            Long schoolId,
            Long managingBodyId,
            Long campusId,
            String version,
            Instant passwordChangedAt,
            boolean secondFactor,
            long loadedAt) {

        static Entry of(UserService.AuthorityFacts user, String policyGeneration) {
            // Sắp xếp để dấu phiên bản không phụ thuộc thứ tự dòng CSDL trả về.
            List<String> codes = List.copyOf(new TreeSet<>(user.permissionCodes()));
            List<String> roleCodes = List.copyOf(new TreeSet<>(user.roleCodes()));

            Collection<GrantedAuthority> granted = new ArrayList<>(codes.size() + roleCodes.size());
            for (String permission : codes) {
                granted.add(new SimpleGrantedAuthority(permission));
            }
            for (String role : roleCodes) {
                granted.add(new SimpleGrantedAuthority("ROLE_" + role));
            }

            Set<Long> roleIds = new TreeSet<>(user.roleIds());

            // String.hashCode cho cùng kết quả trên mọi JVM nên các node khớp nhau.
            // Gộp cả phiên bản chính sách phạm vi dòng và cơ sở, vì đổi chúng cũng làm đổi thứ giao diện được hiện.
            String stamp = Integer.toHexString(
                    (String.join(",", codes) + "|" + policyGeneration
                            + (user.campusId() == null ? "" : "|c" + user.campusId())).hashCode());

            return new Entry(
                    user.canSignIn(),
                    List.copyOf(granted),
                    roleCodes,
                    codes,
                    Set.copyOf(roleIds),
                    user.schoolId(),
                    user.managingBodyId(),
                    user.campusId(),
                    stamp,
                    user.passwordChangedAt(),
                    user.secondFactor(),
                    System.nanoTime() + jitter());
        }

        boolean isExpired() {
            return System.nanoTime() - loadedAt > TTL.toNanos();
        }

        /**
         * Lùi mốc nạp ngẫu nhiên tới {@value #JITTER_SECONDS} giây. Sau một lần xoá sạch mọi tài khoản nạp lại cùng lúc,
         * không rải ra thì chúng cùng hết hạn mỗi phút một đợt.
         */
        private static long jitter() {
            return -ThreadLocalRandom.current().nextLong(Duration.ofSeconds(JITTER_SECONDS).toNanos());
        }
    }
}
