package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.module.security.role.service.RoleService;
import com.g123.sfems.module.security.rowlevel.api.dto.CoverageResponse;
import com.g123.sfems.module.security.rowlevel.api.dto.ExplainResponse;
import com.g123.sfems.module.security.rowlevel.api.dto.PolicyMetadataResponse;
import com.g123.sfems.module.security.rowlevel.api.dto.SimulateRequest;
import com.g123.sfems.module.security.rowlevel.api.dto.SimulateResponse;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.DefaultScope;
import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.Op;
import com.g123.sfems.shared.security.rowlevel.PolicyValidationException;
import com.g123.sfems.shared.security.rowlevel.RowLevelPolicySet;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.shared.security.rowlevel.Tri;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * Bốn API đọc giúp vận hành phạm vi dòng: {@code /metadata} (dựng ô chọn), {@code /explain} (chính sách nào đang áp),
 * {@code /simulate} (vì sao không thấy bản ghi này), {@code /coverage} (vai nào chưa có chính sách).
 */
@Service
@Transactional(readOnly = true)
public class RowLevelPolicyInsights {

    private final RowLevelRegistry registry;

    // Dùng thẳng lớp cài đặt vì cần EffectiveScope, thứ không có trên interface dùng chung.
    private final RowLevelSecurityImpl security;
    private final RowLevelPrincipalResolver principals;
    private final EntityEvaluator evaluator;
    private final RoleService roleService;
    private final EntityManager entityManager;

    public RowLevelPolicyInsights(RowLevelRegistry registry,
                                  RowLevelSecurityImpl security,
                                  RowLevelPrincipalResolver principals,
                                  EntityEvaluator evaluator,
                                  RoleService roleService,
                                  EntityManager entityManager) {
        this.registry = registry;
        this.security = security;
        this.principals = principals;
        this.evaluator = evaluator;
        this.roleService = roleService;
        this.entityManager = entityManager;
    }

    /** Những gì một chính sách trên resource này được khai. */
    public PolicyMetadataResponse metadata(String resource) {
        RowLevelRegistry.Managed managed = resource(resource);
        RowLevelPolicySet<Object> policySet = managed.typedPolicySet();

        List<PolicyMetadataResponse.Field> fields = managed.fields().values().stream()
                .map(RowLevelPolicyInsights::describe)
                .toList();

        List<PolicyMetadataResponse.Context> context = registry.contextProviders().stream()
                .map(provider -> new PolicyMetadataResponse.Context(
                        provider.key(), wireType(provider.type()), provider.isCollection()))
                .toList();

        List<PolicyMetadataResponse.DesignTime> designTime = new ArrayList<>();
        policySet.scopes().forEach(scope -> designTime.add(new PolicyMetadataResponse.DesignTime(
                "SCOPE", scope.action().code(), scope.roleCode(), scope.name())));
        policySet.filters().forEach(filter -> designTime.add(new PolicyMetadataResponse.DesignTime(
                "FILTER", filter.action().code(), null, filter.name())));

        return new PolicyMetadataResponse(
                managed.resource(),
                policySet.defaultScope().name(),
                fields,
                context,
                List.copyOf(policySet.notCheckSafe()),
                List.copyOf(designTime));
    }

    /** Các chính sách áp cho một tài khoản và kết quả gộp. */
    public ExplainResponse explain(String resource, String action, long userId) {
        RowLevelRegistry.Managed managed = resource(resource);
        Action parsed = action(action);
        RowLevelPrincipal principal = principal(userId);

        EffectiveScope effective = security.effectiveScope(managed, parsed);
        List<EffectiveScope.Contribution> applicable = security.applicableScopes(effective, principal);

        // Chính sách trong CSDL gắn vai theo id, đổi sang mã vai để người đọc hiểu.
        Map<String, String> roleCodes = roleCodes();

        List<ExplainResponse.Rule> scopes = effective.scopes().stream()
                .map(scope -> rule(scope, applicable.contains(scope), roleCodes))
                .toList();
        List<ExplainResponse.Rule> filters = effective.filters().stream()
                // FILTER không gắn vai nên luôn áp dụng.
                .map(filter -> rule(filter, true, roleCodes))
                .toList();

        return new ExplainResponse(
                new ExplainResponse.Principal(
                        principal.userId(),
                        principal.schoolId(),
                        List.copyOf(principal.roleCodes())),
                managed.resource(),
                parsed.code(),
                effective.defaultScope().name(),
                scopes,
                filters,
                effectiveReading(effective, applicable),
                warnings(managed, effective, principal, parsed));
    }

    /**
     * Thử một tài khoản có làm được thao tác trên một bản ghi không, và vì sao không.
     * Đọc bản ghi thẳng qua {@code EntityManager}, không lọc theo phạm vi, vì đây chính là công cụ giải thích dòng bị ẩn.
     */
    public SimulateResponse simulate(SimulateRequest request) {
        RowLevelRegistry.Managed managed = resource(request.resource());
        Action action = action(request.action());
        RowLevelPrincipal principal = principal(request.userId());

        Object entity = entityManager.find(managed.entityClass(), request.recordId());
        if (entity == null) {
            throw new ResourceNotFoundException(managed.resource(), request.recordId());
        }

        EffectiveScope effective = security.effectiveScope(managed, action);
        Tri result = security.evaluate(effective, entity, principal);

        if (result.isTrue()) {
            return new SimulateResponse(true, result.name(), null, null);
        }

        Optional<ScopePlan.Leaf> failure = firstFailure(effective, principal, entity);
        return new SimulateResponse(
                false,
                result.name(),
                failure.map(leaf -> leaf.field().policyPath() + " " + leaf.op().code()).orElse(null),
                because(failure, entity, result));
    }

    /** Bảng vai nào có chính sách ở đâu. */
    public CoverageResponse coverage() {
        // Lấy mọi vai trong một trang.
        MultiValueMap<String, String> everyRole = new LinkedMultiValueMap<>();
        everyRole.add("_start", "0");
        everyRole.add("_end", "1000");
        List<Role> roles = roleService.list(new ListParams(everyRole)).getContent();

        List<CoverageResponse.Resource> resources = new ArrayList<>();
        for (RowLevelRegistry.Managed managed : registry.all()) {
            DefaultScope defaultScope = managed.policySet().defaultScope();

            List<CoverageResponse.Cell> cells = new ArrayList<>();
            for (Role role : roles) {
                for (Action action : Action.values()) {
                    EffectiveScope effective = security.effectiveScope(managed, action);
                    boolean hasScope = effective.scopes().stream().anyMatch(scope ->
                            scope.isRuntime()
                                    ? String.valueOf(role.getId()).equals(scope.role())
                                    : role.getCode().equals(scope.role()));

                    cells.add(new CoverageResponse.Cell(
                            role.getCode(),
                            action.code(),
                            hasScope,
                            hasScope ? "OK" : defaultScope == DefaultScope.FULL ? "UNRESTRICTED" : "CLOSED"));
                }
            }
            resources.add(new CoverageResponse.Resource(
                    managed.resource(), defaultScope.name(), List.copyOf(cells)));
        }
        return new CoverageResponse(List.copyOf(resources));
    }

    private Optional<ScopePlan.Leaf> firstFailure(
            EffectiveScope effective, RowLevelPrincipal principal, Object entity) {

        for (EffectiveScope.Contribution scope : security.applicableScopes(effective, principal)) {
            if (scope.isRuntime()) {
                Optional<ScopePlan.Leaf> failure = evaluator.firstFailure(scope.plan(), entity, principal);
                if (failure.isPresent()) {
                    return failure;
                }
            }
        }
        for (EffectiveScope.Contribution filter : effective.filters()) {
            if (filter.isRuntime()) {
                Optional<ScopePlan.Leaf> failure = evaluator.firstFailure(filter.plan(), entity, principal);
                if (failure.isPresent()) {
                    return failure;
                }
            }
        }
        return Optional.empty();
    }

    /** Lý do bằng lời. Nêu rõ cột bị null vì đó là nguyên nhân thường gặp của {@code UNKNOWN}. */
    private String because(Optional<ScopePlan.Leaf> failure, Object entity, Tri result) {
        if (failure.isEmpty()) {
            return result == Tri.FALSE
                    ? "no scope grants this account access to this row"
                    : "the policies could not be evaluated against this row";
        }

        FieldDescriptor field = failure.get().field();
        Object value = org.springframework.beans.PropertyAccessorFactory
                .forBeanPropertyAccess(entity)
                .getPropertyValue(field.attribute());

        if (value == null) {
            return "%s is null, so the condition is UNKNOWN — and UNKNOWN refuses the row"
                    .formatted(field.attribute());
        }
        return "%s does not satisfy the condition".formatted(field.policyPath());
    }

    private List<String> warnings(
            RowLevelRegistry.Managed managed,
            EffectiveScope effective,
            RowLevelPrincipal principal,
            Action action) {

        if (effective.defaultScope() != DefaultScope.FULL) {
            return List.of();
        }

        List<String> warnings = new ArrayList<>();
        for (String roleCode : principal.roleCodes()) {
            boolean covered = effective.scopes().stream().anyMatch(scope ->
                    scope.isRuntime()
                            ? principal.roleIds().contains(Long.valueOf(scope.role()))
                            : roleCode.equals(scope.role()));
            if (!covered) {
                warnings.add("role %s has no SCOPE for (%s, %s), so it is not narrowed — defaultScope is FULL"
                        .formatted(roleCode, managed.resource(), action.code()));
            }
        }
        if (effective.blocked()) {
            warnings.add("a FILTER on this resource is quarantined, so everything is refused until it is fixed");
        }
        return List.copyOf(warnings);
    }

    private static String effectiveReading(
            EffectiveScope effective, List<EffectiveScope.Contribution> applicable) {

        if (effective.blocked()) {
            return "nothing (a FILTER is quarantined)";
        }

        String visible = applicable.isEmpty()
                ? effective.defaultScope() == DefaultScope.FULL ? "everything" : "nothing"
                : applicable.stream()
                        .map(EffectiveScope.Contribution::describe)
                        .reduce((a, b) -> a + " OR " + b)
                        .map(text -> "(" + text + ")")
                        .orElse("nothing");

        if (effective.filters().isEmpty()) {
            return visible;
        }
        return effective.filters().stream()
                .map(EffectiveScope.Contribution::describe)
                .reduce(visible, (a, b) -> a + " AND " + b);
    }

    private static ExplainResponse.Rule rule(
            EffectiveScope.Contribution contribution,
            boolean applies,
            Map<String, String> roleCodes) {

        return new ExplainResponse.Rule(
                contribution.source(),
                // Vai vừa bị xoá thì hiện tạm id.
                contribution.role() == null
                        ? null
                        : roleCodes.getOrDefault(contribution.role(), contribution.role()),
                contribution.name(),
                contribution.describe(),
                // Chỉ hiện khi khác điều kiện đọc.
                contribution.hasDistinctCheck() ? contribution.describeCheck() : null,
                applies);
    }

    /** Mã vai theo id (dạng chuỗi). */
    private Map<String, String> roleCodes() {
        MultiValueMap<String, String> everyRole = new LinkedMultiValueMap<>();
        everyRole.add("_start", "0");
        everyRole.add("_end", "1000");

        Map<String, String> codes = new LinkedHashMap<>();
        for (Role role : roleService.list(new ListParams(everyRole)).getContent()) {
            codes.put(String.valueOf(role.getId()), role.getCode());
        }
        return codes;
    }

    private RowLevelRegistry.Managed resource(String name) {
        return registry.byResource(name).orElseThrow(() -> new PolicyValidationException(
                "resource", "\"%s\" is not under row-level management".formatted(name)));
    }

    private static Action action(String value) {
        try {
            return Action.from(value);
        } catch (IllegalArgumentException e) {
            throw new PolicyValidationException("action", "must be read, write or delete");
        }
    }

    private RowLevelPrincipal principal(long userId) {
        return principals.forUser(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    private static PolicyMetadataResponse.Field describe(FieldDescriptor field) {
        Class<?> type = field.comparableType();

        List<String> values = List.of();
        if (type.isEnum()) {
            List<String> names = new ArrayList<>();
            for (Object constant : type.getEnumConstants()) {
                names.add(((Enum<?>) constant).name());
            }
            values = List.copyOf(names);
        }

        return new PolicyMetadataResponse.Field(
                field.policyPath(),
                wireType(type),
                field.nullable(),
                values,
                field.operators().stream().map(Op::code).sorted().toList(),
                // Cột có thể null thì not(x = v) từ chối cả dòng có x null, giao diện phải nhắc thêm nhánh isNull.
                field.nullable());
    }

    /** Tên kiểu để giao diện vẽ ô nhập, thay cho tên lớp Java. */
    private static String wireType(Class<?> type) {
        if (type.isEnum()) {
            return "enum";
        }
        if (type == Long.class || type == Integer.class) {
            return "long";
        }
        if (type == Double.class || type == BigDecimal.class) {
            return "number";
        }
        if (type == Boolean.class) {
            return "boolean";
        }
        if (type == LocalDate.class) {
            return "date";
        }
        if (type == Instant.class || type == LocalDateTime.class) {
            return "datetime";
        }
        if (CharSequence.class.isAssignableFrom(type)) {
            return "string";
        }
        return type.getSimpleName().toLowerCase(Locale.ROOT);
    }
}
