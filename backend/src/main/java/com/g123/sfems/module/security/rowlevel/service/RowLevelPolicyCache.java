package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.domain.security.rowlevel.PolicyKind;
import com.g123.sfems.domain.security.rowlevel.RowLevelPolicy;
import com.g123.sfems.domain.security.rowlevel.RowLevelPolicyAudit;
import com.g123.sfems.module.security.rowlevel.repo.RowLevelPolicyAuditRepository;
import com.g123.sfems.module.security.rowlevel.repo.RowLevelPolicyRepository;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.RowLevelGeneration;
import com.g123.sfems.shared.security.rowlevel.RowLevelPoliciesChanged;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Giữ mọi chính sách trong CSDL ở dạng đã biên dịch. Có thay đổi thì nạp lại cả bảng rồi thay một lần {@link Snapshot}, nên
 * không có lúc nào nửa luật cũ nửa luật mới.
 *
 * <p>Chính sách không biên dịch được, ví dụ sau khi đổi cấu trúc bảng, bị tắt chứ không chặn khởi động. {@code SCOPE} hỏng
 * chỉ làm phạm vi hẹp lại nếu mặc định là {@code NONE}. {@code FILTER} hỏng làm mất một lệnh cấm và lộ dữ liệu, nên chặn
 * luôn cả cặp (resource, thao tác) cho tới khi sửa.
 */
@Component
public class RowLevelPolicyCache implements RowLevelGeneration {

    private static final Logger log = LoggerFactory.getLogger(RowLevelPolicyCache.class);

    /** Hạn phòng hờ khi có chỗ quên phát sự kiện, giống {@code AuthorityCache}. */
    static final long TTL_SECONDS = 60;

    private static final Duration TTL = Duration.ofSeconds(TTL_SECONDS);

    private final RowLevelPolicyRepository repository;
    private final RowLevelPolicyAuditRepository auditRepository;
    private final RowLevelRegistry registry;
    private final PolicyCompiler compiler;
    private final ScopeTreeCodec codec;
    private final TransactionTemplate quarantineTransaction;

    private volatile Snapshot snapshot;

    public RowLevelPolicyCache(RowLevelPolicyRepository repository,
                               RowLevelPolicyAuditRepository auditRepository,
                               RowLevelRegistry registry,
                               PolicyCompiler compiler,
                               ScopeTreeCodec codec,
                               PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.auditRepository = auditRepository;
        this.registry = registry;
        this.compiler = compiler;
        this.codec = codec;

        // Giao dịch riêng: lúc nạp thường là sau commit, giao dịch bên ngoài đã xong. Tắt chính sách và ghi nhật ký
        // phải cùng thành công hoặc cùng không.
        this.quarantineTransaction = new TransactionTemplate(transactionManager);
        this.quarantineTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Bộ chính sách hiện tại, nạp lần đầu khi cần. */
    public Snapshot snapshot() {
        Snapshot current = snapshot;
        if (current == null || current.isExpired()) {
            current = reloadIfStale();
        }
        return current;
    }

    /**
     * Kiểm lại trong khoá trước khi nạp. Thiếu bước này thì lúc hết hạn, mỗi yêu cầu đang chờ tự nạp lại cả bảng và giữ hết kết
     * nối CSDL.
     */
    private synchronized Snapshot reloadIfStale() {
        Snapshot current = snapshot;
        if (current == null || current.isExpired()) {
            reload();
        }
        return snapshot;
    }

    /** Các chính sách đang bật của một resource và thao tác. */
    public List<CompiledPolicy> policiesFor(String resource, Action action) {
        return snapshot().byResourceAction().getOrDefault(new Key(resource, action), List.of());
    }

    /** Cặp này có bị chặn hẳn vì một {@code FILTER} hỏng không. */
    public boolean isBlocked(String resource, Action action) {
        return snapshot().blocked().contains(new Key(resource, action));
    }

    @Override
    public String generation() {
        return snapshot().generation();
    }

    /** Các chính sách bị tự tắt vì hỏng, cho {@code RowLevelHealthIndicator}. */
    public List<Quarantined> quarantined() {
        return snapshot().quarantined();
    }

    /** Nạp ngay khi khởi động để phát hiện chính sách hỏng trước yêu cầu đầu tiên. */
    @EventListener(ApplicationReadyEvent.class)
    public void loadAtStartup() {
        try {
            reload();
        } catch (RuntimeException e) {
            // Không chặn khởi động, lần đọc đầu tiên sẽ thử lại.
            log.error("Could not load row-level policies at startup", e);
        }
    }

    /**
     * Chính sách đổi trên node này. Nạp sau commit để không đọc lại dữ liệu cũ, và chạy trước khi báo node khác.
     * {@code fallbackExecution} để sự kiện phát ngoài giao dịch không bị bỏ qua.
     */
    @Order(0)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLocalChange(RowLevelPoliciesChanged change) {
        reload();
    }

    /** Chính sách đổi ở node khác. Giao dịch đã commit ở bên đó nên dùng listener thường. */
    @Order(0)
    @EventListener
    public void onRemoteChange(RowLevelPolicyChannel.Received received) {
        reload();
    }

    /** Nạp lại từ CSDL. */
    public synchronized void reload() {
        List<RowLevelPolicy> rows = repository.findAll();

        Map<Key, List<CompiledPolicy>> compiled = new LinkedHashMap<>();
        Set<Key> blocked = new LinkedHashSet<>();
        List<Quarantined> quarantined = new ArrayList<>();
        Set<String> unmanaged = new TreeSet<>();
        Set<String> stamp = new TreeSet<>();

        for (RowLevelPolicy policy : rows) {
            if (!policy.isEnabled()) {
                // Người quản trị tự tắt thì không có lý do và chỉ đơn giản là không áp dụng. Chính sách bị tự tắt vì hỏng có
                // ghi lý do, phải tiếp tục báo sau mỗi lần khởi động.
                if (policy.getInvalidReason() != null) {
                    quarantined.add(new Quarantined(
                            policy.getId(), policy.getKind(), policy.getResource(),
                            policy.getAction(), policy.getInvalidReason()));
                    if (policy.getKind() == PolicyKind.FILTER) {
                        blockedKey(policy).ifPresent(blocked::add);
                    }
                }
                continue;
            }

            // Resource node này không biết thì chỉ bỏ qua, không coi là hỏng. Khi đang cập nhật phiên bản, node cũ chưa biết
            // resource mới. Nếu nó ghi enabled = false thì chính sách bị tắt trên mọi node.
            Optional<RowLevelRegistry.Managed> managed = registry.byResource(policy.getResource());
            if (managed.isEmpty()) {
                unmanaged.add(policy.getResource());
                continue;
            }

            Key key;
            ScopePlan plan;
            ScopePlan checkPlan;
            try {
                key = keyOf(policy);
                Action action = Action.from(policy.getAction());
                plan = compiler.compile(managed.get(), action, codec.parse(policy.getScope()));
                // check_scope null thì dùng lại điều kiện đọc, nhưng vẫn phải qua compileCheck để bắt cột chỉ có sau khi lưu.
                checkPlan = compiler.compileCheck(
                        managed.get(), action, codec.parse(policy.effectiveCheckScope()));
            } catch (RuntimeException e) {
                quarantine(policy, e.getMessage());
                quarantined.add(new Quarantined(
                        policy.getId(), policy.getKind(), policy.getResource(),
                        policy.getAction(), e.getMessage()));

                if (policy.getKind() == PolicyKind.FILTER) {
                    // Lệnh cấm không còn áp dụng là lộ dữ liệu, nên chặn luôn cả cặp.
                    blockedKey(policy).ifPresent(blocked::add);
                }
                continue;
            }

            compiled.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new CompiledPolicy(
                    policy.getId(),
                    policy.getKind(),
                    policy.getRole() == null ? null : policy.getRole().getId(),
                    policy.getName(),
                    plan,
                    checkPlan));

            // Dấu phiên bản tính trên các chính sách đang áp dụng, nên tắt hay sửa một chính sách đều làm đổi dấu.
            stamp.add("%d:%s:%s:%s:%s:%s".formatted(
                    policy.getId(), policy.getKind(), policy.getResource(),
                    policy.getAction(), policy.getScope(), policy.effectiveCheckScope()));
        }

        Map<Key, List<CompiledPolicy>> immutable = new LinkedHashMap<>();
        compiled.forEach((key, value) -> immutable.put(key, List.copyOf(value)));

        // String.hashCode cho cùng kết quả trên mọi JVM nên các node khớp nhau.
        String generation = Integer.toHexString(String.join("|", stamp).hashCode());

        snapshot = new Snapshot(
                Map.copyOf(immutable),
                Set.copyOf(blocked),
                List.copyOf(quarantined),
                generation,
                System.nanoTime());

        if (!quarantined.isEmpty()) {
            log.error("{} row-level policies are quarantined and not in force: {}",
                    quarantined.size(), quarantined);
        }
        if (!unmanaged.isEmpty()) {
            // Chỉ cảnh báo, không báo DOWN, vì khi đang cập nhật phiên bản node cũ nào cũng gặp. Gặp lúc bình thường nghĩa là
            // resource đã bị gỡ mà chính sách còn lại trong CSDL.
            log.warn("Ignoring policies for resources this node does not manage: {}", unmanaged);
        }
    }

    private Key keyOf(RowLevelPolicy policy) {
        return new Key(policy.getResource(), Action.from(policy.getAction()));
    }

    private Optional<Key> blockedKey(RowLevelPolicy policy) {
        try {
            return Optional.of(keyOf(policy));
        } catch (IllegalArgumentException e) {
            // Thao tác ghi trong dòng không đọc được nên không biết chặn cặp nào. Chính sách vẫn bị tắt và vẫn được báo.
            return Optional.empty();
        }
    }

    /** Tắt chính sách không biên dịch được và ghi lý do vào CSDL để hiện trên màn quản trị. */
    private void quarantine(RowLevelPolicy policy, String reason) {
        String trimmed = reason == null ? "Does not compile" : reason.substring(0, Math.min(reason.length(), 500));
        try {
            quarantineTransaction.executeWithoutResult(status -> {
                RowLevelPolicy row = repository.findById(policy.getId()).orElse(null);
                if (row == null || !row.isEnabled()) {
                    return;
                }
                row.setEnabled(false);
                row.setInvalidReason(trimmed);
                repository.save(row);
                auditRepository.save(new RowLevelPolicyAudit(
                        row.getId(), RowLevelPolicyAudit.Operation.QUARANTINE,
                        null, null, null, "system"));
            });
        } catch (RuntimeException e) {
            // Không ghi được thì chỉ log, vì chính sách hỏng đã bị loại khỏi bộ đang dùng.
            log.error("Could not record the quarantine of policy {}", policy.getId(), e);
        }
    }

    /** Cặp (resource, thao tác) để tra chính sách. */
    public record Key(String resource, Action action) {
    }

    /**
     * Một chính sách đã biên dịch.
     *
     * @param plan      điều kiện đọc: được chạm tới dòng nào
     * @param checkPlan điều kiện dòng phải thoả sau khi ghi, bằng {@code plan} nếu không khai riêng
     */
    public record CompiledPolicy(
            Long policyId,
            PolicyKind kind,
            Long roleId,
            String name,
            ScopePlan plan,
            ScopePlan checkPlan) {
    }

    /** Chính sách bị tự tắt và lý do. */
    public record Quarantined(
            Long policyId,
            PolicyKind kind,
            String resource,
            String action,
            String reason) {
    }

    /** Cả bộ chính sách tại một thời điểm. Không sửa, chỉ thay cả bản. */
    public record Snapshot(
            Map<Key, List<CompiledPolicy>> byResourceAction,
            Set<Key> blocked,
            List<Quarantined> quarantined,
            String generation,
            long loadedAt) {

        boolean isExpired() {
            return System.nanoTime() - loadedAt > TTL.toNanos();
        }
    }
}
