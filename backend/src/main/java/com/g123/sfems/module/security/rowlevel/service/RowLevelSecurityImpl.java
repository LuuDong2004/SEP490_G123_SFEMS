package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.domain.security.rowlevel.PolicyKind;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.DefaultScope;
import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.RowLevelPolicySet;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.shared.security.rowlevel.RowLevelViolationException;
import com.g123.sfems.shared.security.rowlevel.Tri;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/**
 * Nơi ghép các chính sách: OR các {@code SCOPE}, AND các {@code FILTER}, vai không có chính sách thì dùng mặc định. Kết quả
 * là {@link Specification} cho SQL hoặc {@link Tri} cho đối tượng đã nạp.
 */
@Service
public class RowLevelSecurityImpl implements RowLevelSecurity {

    private static final Logger log = LoggerFactory.getLogger(RowLevelSecurityImpl.class);

    /** Cờ bỏ qua phạm vi dòng, chỉ bật trong {@link #asSystem} và luôn được trả lại trong {@code finally}. */
    private static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final RowLevelRegistry registry;
    private final RowLevelPolicyCache cache;
    private final RowLevelPrincipalResolver principals;
    private final PredicateCompiler predicates;
    private final EntityEvaluator evaluator;
    private final ObjectProvider<MeterRegistry> meters;

    public RowLevelSecurityImpl(RowLevelRegistry registry,
                                RowLevelPolicyCache cache,
                                RowLevelPrincipalResolver principals,
                                PredicateCompiler predicates,
                                EntityEvaluator evaluator,
                                ObjectProvider<MeterRegistry> meters) {
        this.registry = registry;
        this.cache = cache;
        this.principals = principals;
        this.predicates = predicates;
        this.evaluator = evaluator;
        this.meters = meters;
    }

    @Override
    public <T> Specification<T> scope(Class<T> entityClass, Action action) {
        Optional<RowLevelRegistry.Managed> managed = registry.byEntity(entityClass);
        if (managed.isEmpty() || BYPASS.get()) {
            return unrestricted();
        }

        Optional<RowLevelPrincipal> principal = principals.current();
        if (principal.isEmpty()) {
            // Không có người gọi (khởi động, việc theo lịch, lúc đăng nhập) thì không giới hạn.
            return unrestricted();
        }

        EffectiveScope effective = effectiveScope(managed.get(), action);
        return specification(effective, principal.get());
    }

    @Override
    public <T> Specification<T> byId(Class<T> entityClass, Action action, Object id) {
        Specification<T> scope = scope(entityClass, action);
        return scope.and((root, query, cb) -> cb.equal(root.get("id"), id));
    }

    @Override
    public <T> Specification<T> byIds(Class<T> entityClass, Action action, Collection<?> ids) {
        Specification<T> scope = scope(entityClass, action);
        if (ids.isEmpty()) {
            return scope.and((root, query, cb) -> cb.disjunction());
        }
        return scope.and((root, query, cb) -> root.get("id").in(ids));
    }

    @Override
    public void checkWritable(Object entity) {
        Optional<RowLevelRegistry.Managed> managed = registry.byEntity(entity.getClass());
        if (managed.isEmpty() || BYPASS.get()) {
            return;
        }
        Optional<RowLevelPrincipal> principal = principals.current();
        if (principal.isEmpty()) {
            return;
        }

        EffectiveScope effective = effectiveScope(managed.get(), Action.WRITE);
        if (evaluate(effective, entity, principal.get(), Clause.CHECK).isTrue()) {
            return;
        }
        throw violation(effective, entity, principal.get());
    }

    @Override
    public Map<String, Boolean> capabilities(Object entity) {
        Optional<RowLevelRegistry.Managed> managed = registry.byEntity(entity.getClass());
        if (managed.isEmpty()) {
            return Map.of();
        }
        Optional<RowLevelPrincipal> principal = principals.current();
        if (principal.isEmpty()) {
            return Map.of();
        }

        // Liên kết chưa nạp mà vẫn tính thì mỗi dòng tốn thêm một câu SQL, nên bỏ cờ và ghi cảnh báo.
        if (!isFullyLoaded(managed.get(), entity)) {
            log.warn("Not reporting row flags for {}: a policy association was not fetched",
                    managed.get().resource());
            return Map.of();
        }

        RowLevelPrincipal caller = principal.get();
        Map<String, Boolean> flags = new LinkedHashMap<>();
        EffectiveScope write = effectiveScope(managed.get(), Action.WRITE);
        // Xét cả điều kiện đọc và điều kiện sau khi ghi, để không hiện nút Sửa mà bấm lưu luôn bị 422.
        flags.put("write", evaluate(write, entity, caller, Clause.USING).isTrue()
                && evaluate(write, entity, caller, Clause.CHECK).isTrue());
        flags.put("delete", evaluate(effectiveScope(managed.get(), Action.DELETE), entity, caller).isTrue());
        return Map.copyOf(flags);
    }

    @Override
    public boolean canRead(Object entity) {
        Optional<RowLevelRegistry.Managed> managed = registry.byEntity(entity.getClass());
        if (managed.isEmpty() || BYPASS.get()) {
            return true;
        }
        Optional<RowLevelPrincipal> principal = principals.current();
        if (principal.isEmpty()) {
            return true;
        }
        return evaluate(effectiveScope(managed.get(), Action.READ), entity, principal.get()).isTrue();
    }

    @Override
    public List<String> fetchHints(Class<?> entityClass) {
        return registry.byEntity(entityClass)
                .map(managed -> managed.fields().values().stream()
                        .filter(field -> field.kind() == FieldDescriptor.Kind.REFERENCE)
                        .map(FieldDescriptor::attribute)
                        .distinct()
                        .toList())
                .orElseGet(List::of);
    }

    @Override
    public List<String> scopedResourcesForCurrentUser() {
        return scopedResources(principals.current());
    }

    @Override
    public List<String> scopedResourcesFor(long userId) {
        return scopedResources(principals.forUser(userId));
    }

    private List<String> scopedResources(Optional<RowLevelPrincipal> principal) {
        if (principal.isEmpty()) {
            return List.of();
        }

        List<String> scoped = new ArrayList<>();
        for (RowLevelRegistry.Managed managed : registry.all()) {
            EffectiveScope effective = effectiveScope(managed, Action.READ);
            if (isNarrowed(effective, principal.get())) {
                scoped.add(managed.resource());
            }
        }
        return List.copyOf(scoped);
    }

    @Override
    public <R> R asSystem(String taskName, Supplier<R> work) {
        boolean previous = BYPASS.get();
        // Ghi ở mức INFO để môi trường thật cũng để lại dấu vết.
        log.info("Row-level filtering bypassed for {}", taskName);
        meters.ifAvailable(registry -> registry.counter("rowlevel.bypass", "task", taskName).increment());
        BYPASS.set(Boolean.TRUE);
        try {
            return work.get();
        } finally {
            // Lớp ngoài cùng thì remove() để luồng trong pool không giữ giá trị cũ. Lồng trong asSystem khác thì trả lại TRUE.
            if (previous) {
                BYPASS.set(Boolean.TRUE);
            } else {
                BYPASS.remove();
            }
        }
    }

    @Override
    public void asSystem(String taskName, Runnable work) {
        asSystem(taskName, () -> {
            work.run();
            return null;
        });
    }

    /** Gom mọi chính sách của một resource và thao tác, cả trong CSDL lẫn trong mã nguồn. */
    EffectiveScope effectiveScope(RowLevelRegistry.Managed managed, Action action) {
        List<EffectiveScope.Contribution> scopes = new ArrayList<>();
        List<EffectiveScope.Contribution> filters = new ArrayList<>();

        for (RowLevelPolicyCache.CompiledPolicy policy : cache.policiesFor(managed.resource(), action)) {
            EffectiveScope.Contribution contribution = new EffectiveScope.Contribution(
                    "runtime#" + policy.policyId(),
                    policy.roleId() == null ? null : String.valueOf(policy.roleId()),
                    policy.name(),
                    policy.plan(),
                    policy.checkPlan(),
                    null);
            (policy.kind() == PolicyKind.FILTER ? filters : scopes).add(contribution);
        }

        RowLevelPolicySet<Object> policySet = managed.typedPolicySet();
        String source = "code:" + policySet.getClass().getSimpleName();

        for (RowLevelPolicySet.DesignTimeScope<Object> declared : policySet.scopes()) {
            if (declared.action() == action) {
                scopes.add(new EffectiveScope.Contribution(
                        source, declared.roleCode(), declared.name(), null, null,
                        new EffectiveScope.DesignTime(declared.using(), declared.check())));
            }
        }
        for (RowLevelPolicySet.DesignTimeFilter<Object> declared : policySet.filters()) {
            if (declared.action() == action) {
                filters.add(new EffectiveScope.Contribution(
                        source, null, declared.name(), null, null,
                        new EffectiveScope.DesignTime(declared.using(), declared.check())));
            }
        }

        return new EffectiveScope(
                managed.resource(),
                policySet.defaultScope(),
                scopes,
                filters,
                cache.isBlocked(managed.resource(), action));
    }

    /** Các {@code SCOPE} thuộc vai mà người gọi đang giữ. Chính sách trong CSDL so theo id vai, trong mã nguồn so theo mã vai. */
    List<EffectiveScope.Contribution> applicableScopes(EffectiveScope effective, RowLevelPrincipal principal) {
        List<EffectiveScope.Contribution> applicable = new ArrayList<>();
        for (EffectiveScope.Contribution scope : effective.scopes()) {
            if (scope.role() == null) {
                continue;
            }
            boolean holds = scope.isRuntime()
                    ? principal.roleIds().contains(Long.valueOf(scope.role()))
                    : principal.roleCodes().contains(scope.role());
            if (holds) {
                applicable.add(scope);
            }
        }
        return applicable;
    }

    @SuppressWarnings("unchecked")
    private <T> Specification<T> specification(EffectiveScope effective, RowLevelPrincipal principal) {
        if (effective.blocked()) {
            // Có FILTER hỏng: từ chối hết cho tới khi sửa, vì mất một lệnh cấm là lộ dữ liệu.
            return (root, query, cb) -> cb.disjunction();
        }

        List<EffectiveScope.Contribution> applicable = applicableScopes(effective, principal);

        Specification<T> visible = applicable.isEmpty()
                ? defaultSpecification(effective.defaultScope())
                : (root, query, cb) -> cb.or(applicable.stream()
                        .map(scope -> toPredicate(scope, root, query, cb, principal))
                        .toArray(Predicate[]::new));

        for (EffectiveScope.Contribution filter : effective.filters()) {
            Specification<T> and = (root, query, cb) -> toPredicate(filter, root, query, cb, principal);
            visible = visible.and(and);
        }
        return visible;
    }

    @SuppressWarnings("unchecked")
    private Predicate toPredicate(
            EffectiveScope.Contribution contribution,
            Root<?> root,
            CriteriaQuery<?> query,
            CriteriaBuilder cb,
            RowLevelPrincipal principal) {

        if (contribution.isRuntime()) {
            return predicates.toPredicate(contribution.plan(), root, query, cb, principal);
        }
        Predicate predicate = contribution.designTime().using()
                .toPredicate((Root<Object>) root, query, cb);
        // Specification được phép trả null với nghĩa không giới hạn.
        return predicate == null ? cb.conjunction() : predicate;
    }

    /**
     * Nửa điều kiện đang xét. {@code USING}: được chạm vào dòng ở trạng thái hiện tại không.
     * {@code CHECK}: được để lại dòng ở trạng thái sau khi lưu không.
     */
    enum Clause {
        USING,
        CHECK
    }

    Tri evaluate(EffectiveScope effective, Object entity, RowLevelPrincipal principal) {
        return evaluate(effective, entity, principal, Clause.USING);
    }

    Tri evaluate(EffectiveScope effective, Object entity, RowLevelPrincipal principal, Clause clause) {
        if (effective.blocked()) {
            return Tri.FALSE;
        }

        List<EffectiveScope.Contribution> applicable = applicableScopes(effective, principal);

        Tri visible = applicable.isEmpty()
                ? defaultTri(effective.defaultScope())
                : applicable.stream()
                        .map(scope -> evaluate(scope, entity, principal, clause))
                        .reduce(Tri.FALSE, Tri::or);

        for (EffectiveScope.Contribution filter : effective.filters()) {
            visible = visible.and(evaluate(filter, entity, principal, clause));
        }
        return visible;
    }

    private Tri evaluate(
            EffectiveScope.Contribution contribution,
            Object entity,
            RowLevelPrincipal principal,
            Clause clause) {

        if (!contribution.isRuntime()) {
            // Chính sách trong mã nguồn chỉ có một hàm kiểm trong bộ nhớ, dùng cho cả hai nửa.
            return contribution.designTime().check().test(entity, principal);
        }
        ScopePlan plan = clause == Clause.CHECK ? contribution.checkPlan() : contribution.plan();
        return evaluator.evaluate(plan, entity, principal);
    }

    /** Lỗi từ chối, nêu cột và giá trị gây ra. */
    private RowLevelViolationException violation(
            EffectiveScope effective, Object entity, RowLevelPrincipal principal) {

        Optional<ScopePlan.Leaf> blamed = blame(effective, entity, principal);
        if (blamed.isEmpty()) {
            return new RowLevelViolationException(null, null);
        }

        // Báo kèm giá trị vừa chọn để người dùng biết thay đổi nào bị từ chối.
        FieldDescriptor field = blamed.get().field();
        Object rejected = org.springframework.beans.PropertyAccessorFactory
                .forBeanPropertyAccess(entity)
                .getPropertyValue(field.attribute());

        return new RowLevelViolationException(field.attribute(), describe(rejected));
    }

    /** Điều kiện gây ra từ chối. Xét {@code SCOPE} của vai người gọi trước, vì đó là cột họ tự sửa được. */
    private Optional<ScopePlan.Leaf> blame(
            EffectiveScope effective, Object entity, RowLevelPrincipal principal) {

        for (EffectiveScope.Contribution scope : applicableScopes(effective, principal)) {
            if (scope.isRuntime()) {
                Optional<ScopePlan.Leaf> failure =
                        evaluator.firstFailure(scope.checkPlan(), entity, principal);
                if (failure.isPresent()) {
                    return failure;
                }
            }
        }
        for (EffectiveScope.Contribution filter : effective.filters()) {
            if (filter.isRuntime()
                    && !evaluate(filter, entity, principal, Clause.CHECK).isTrue()) {
                Optional<ScopePlan.Leaf> failure =
                        evaluator.firstFailure(filter.checkPlan(), entity, principal);
                if (failure.isPresent()) {
                    return failure;
                }
            }
        }
        return Optional.empty();
    }

    /** Giá trị ở dạng người dùng nhận ra được trên form. */
    private static String describe(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Enum<?> constant) {
            return constant.name();
        }
        // Liên kết thì hiện id, đúng giá trị ô chọn trên form đã gửi.
        Object id = org.springframework.beans.PropertyAccessorFactory
                .forBeanPropertyAccess(value)
                .isReadableProperty("id")
                ? org.springframework.beans.PropertyAccessorFactory
                        .forBeanPropertyAccess(value).getPropertyValue("id")
                : null;
        return String.valueOf(id != null ? id : value);
    }

    /** Người gọi có thật sự bị giới hạn không. Chính sách {@code {"all": []}} không giới hạn gì nên không tính. */
    private boolean isNarrowed(EffectiveScope effective, RowLevelPrincipal principal) {
        if (effective.blocked()) {
            return true;
        }
        if (!effective.filters().isEmpty()) {
            return true;
        }

        List<EffectiveScope.Contribution> applicable = applicableScopes(effective, principal);
        if (applicable.isEmpty()) {
            return effective.defaultScope() == DefaultScope.NONE;
        }
        return applicable.stream().allMatch(scope -> !scope.isRuntime() || !scope.plan().isUnrestricted());
    }

    /** Mọi liên kết mà chính sách cần đọc đã được nạp chưa. */
    private boolean isFullyLoaded(RowLevelRegistry.Managed managed, Object entity) {
        for (String association : fetchHints(managed.entityClass())) {
            Object value = org.springframework.beans.PropertyAccessorFactory
                    .forBeanPropertyAccess(entity)
                    .getPropertyValue(association);
            if (value != null && !Hibernate.isInitialized(value)) {
                return false;
            }
        }
        return true;
    }

    private static <T> Specification<T> defaultSpecification(DefaultScope defaultScope) {
        return defaultScope == DefaultScope.FULL
                ? (root, query, cb) -> cb.conjunction()
                : (root, query, cb) -> cb.disjunction();
    }

    private static Tri defaultTri(DefaultScope defaultScope) {
        return defaultScope == DefaultScope.FULL ? Tri.TRUE : Tri.FALSE;
    }

    private static <T> Specification<T> unrestricted() {
        return (root, query, cb) -> cb.conjunction();
    }
}
