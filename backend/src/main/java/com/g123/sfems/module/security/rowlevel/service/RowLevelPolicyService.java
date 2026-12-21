package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.rowlevel.PolicyKind;
import com.g123.sfems.domain.security.rowlevel.RowLevelPolicy;
import com.g123.sfems.domain.security.rowlevel.RowLevelPolicyAudit;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.role.service.RoleService;
import com.g123.sfems.module.security.rowlevel.api.dto.RoleRef;
import com.g123.sfems.module.security.rowlevel.api.dto.RowLevelPolicyPatchRequest;
import com.g123.sfems.module.security.rowlevel.api.dto.RowLevelPolicyRequest;
import com.g123.sfems.module.security.rowlevel.api.dto.RowLevelPolicyResponse;
import com.g123.sfems.module.security.rowlevel.repo.RowLevelPolicyAuditRepository;
import com.g123.sfems.module.security.rowlevel.repo.RowLevelPolicyRepository;
import com.g123.sfems.module.security.rowlevel.repo.RowLevelPolicySpecifications;
import com.g123.sfems.module.security.user.service.UserService;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.PolicyValidationException;
import com.g123.sfems.shared.security.rowlevel.RowLevelPoliciesChanged;
import com.g123.sfems.shared.security.rowlevel.ScopeTree;
import com.g123.sfems.shared.web.ListParams;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Thêm, sửa, xoá chính sách phạm vi dòng. Điều kiện luôn được biên dịch thử trước khi lưu, sai thì trả 422 chỉ đúng nút sai.
 * Mọi thay đổi đều ghi nhật ký. Bảng nhật ký không có khoá ngoại tới chính sách nên còn lại sau khi chính sách bị xoá.
 */
@Service
@Transactional(readOnly = true)
public class RowLevelPolicyService {

    /** Cột được sắp xếp ở danh sách. Cột khác bị bỏ qua. */
    private static final Set<String> SORTABLE =
            Set.of("id", "kind", "resource", "action", "name", "policyGroup", "enabled", "createdAt", "updatedAt");

    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.asc("resource"), Sort.Order.asc("action"), Sort.Order.asc("id"));

    private final RowLevelPolicyRepository repository;
    private final RowLevelPolicyAuditRepository auditRepository;
    private final RowLevelRegistry registry;
    private final PolicyCompiler compiler;
    private final ScopeTreeCodec codec;
    private final ObjectMapper mapper;

    // Đọc qua service của phân hệ đó để id không tồn tại trả 404 giống API của phân hệ.
    private final RoleService roleService;
    private final UserService userService;

    // Báo bộ chính sách đã đổi. Dùng sự kiện để không phụ thuộc vòng với bộ nhớ đệm.
    private final ApplicationEventPublisher events;

    public RowLevelPolicyService(RowLevelPolicyRepository repository,
                                 RowLevelPolicyAuditRepository auditRepository,
                                 RowLevelRegistry registry,
                                 PolicyCompiler compiler,
                                 ScopeTreeCodec codec,
                                 ObjectMapper mapper,
                                 RoleService roleService,
                                 UserService userService,
                                 ApplicationEventPublisher events) {
        this.repository = repository;
        this.auditRepository = auditRepository;
        this.registry = registry;
        this.compiler = compiler;
        this.codec = codec;
        this.mapper = mapper;
        this.roleService = roleService;
        this.userService = userService;
        this.events = events;
    }

    public Page<RowLevelPolicy> list(ListParams params) {
        return repository.findAll(
                RowLevelPolicySpecifications.from(params),
                params.pageable(SORTABLE, DEFAULT_SORT));
    }

    public RowLevelPolicy get(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Row-level policy", id));
    }

    public List<RowLevelPolicy> getMany(List<Long> ids) {
        return repository.findAllById(ids);
    }

    @Transactional
    public RowLevelPolicy create(RowLevelPolicyRequest request) {
        PolicyKind kind = kind(request.kind());
        Action action = action(request.action());
        RowLevelRegistry.Managed resource = resource(request.resource());
        Role role = role(kind, request.role());

        ScopeTree tree = codec.parse(request.scope());
        compiler.compile(resource, action, tree);

        // Không khai điều kiện sau khi ghi thì dùng lại điều kiện đọc, nhưng vẫn phải qua compileCheck để bắt cột chỉ có
        // giá trị sau khi lưu.
        ScopeTree checkTree = request.checkScope() == null ? null : codec.parse(request.checkScope());
        compiler.compileCheck(resource, action, checkTree == null ? tree : checkTree);

        RowLevelPolicy policy = new RowLevelPolicy(
                kind, role, resource.resource(), action.code(), request.name().trim(), codec.write(tree));
        policy.setCheckScope(checkTree == null ? null : codec.write(checkTree));
        policy.setPolicyGroup(trimToNull(request.policyGroup()));
        policy.setDescription(trimToNull(request.description()));
        policy.setEnabled(request.enabled() == null || request.enabled());
        policy.setCreatedBy(currentUser());
        policy.setUpdatedBy(policy.getCreatedBy());

        RowLevelPolicy saved = repository.save(policy);
        record(saved, RowLevelPolicyAudit.Operation.CREATE, null, snapshot(saved));
        announce();
        return saved;
    }

    @Transactional
    public RowLevelPolicy update(Long id, RowLevelPolicyPatchRequest request) {
        RowLevelPolicy policy = get(id);
        String before = snapshot(policy);
        boolean wasEnabled = policy.isEnabled();

        RowLevelRegistry.Managed resource = resource(policy.getResource());
        Action action = request.action() == null ? action(policy.getAction()) : action(request.action());

        if (request.role() != null) {
            policy.setRole(role(policy.getKind(), request.role()));
        }
        if (request.action() != null) {
            policy.setAction(action.code());
        }
        if (request.name() != null) {
            policy.setName(request.name().trim());
        }
        if (request.policyGroup() != null) {
            policy.setPolicyGroup(trimToNull(request.policyGroup()));
        }
        if (request.description() != null) {
            policy.setDescription(trimToNull(request.description()));
        }
        if (request.scope() != null) {
            ScopeTree tree = codec.parse(request.scope());
            compiler.compile(resource, action, tree);
            policy.setScope(codec.write(tree));
        }
        if (request.checkScope() != null && request.checkScope().isNull()) {
            policy.setCheckScope(null);
        } else if (request.checkScope() != null) {
            ScopeTree checkTree = codec.parse(request.checkScope());
            compiler.compileCheck(resource, action, checkTree);
            policy.setCheckScope(codec.write(checkTree));
        }
        if (request.scope() != null || request.checkScope() != null) {
            // Đổi nửa nào thì điều kiện sau khi ghi đang có hiệu lực cũng phải biên dịch lại được.
            compiler.compileCheck(resource, action, codec.parse(policy.effectiveCheckScope()));
        }
        if (request.scope() == null && request.checkScope() == null && request.action() != null) {
            // Chỉ đổi thao tác cũng phải biên dịch lại, vì cột như `createdAt` dùng được cho đọc nhưng không dùng được cho ghi.
            compiler.compileCheck(resource, action, codec.parse(policy.effectiveCheckScope()));
        }
        if (request.enabled() != null) {
            if (request.enabled() && request.scope() == null) {
                // Bật lại chính sách đã bị tự tắt mà không sửa điều kiện: biên dịch thử để trả 422, nếu không thì lưu được
                // nhưng lần nạp sau lại bị tắt.
                compiler.compile(resource, action, codec.parse(policy.getScope()));
                compiler.compileCheck(resource, action, codec.parse(policy.effectiveCheckScope()));
            }
            policy.setEnabled(request.enabled());
            if (request.enabled()) {
                // Biên dịch được rồi nên xoá lý do bị tắt.
                policy.setInvalidReason(null);
            }
        }
        policy.setUpdatedBy(currentUser());

        RowLevelPolicy saved = repository.save(policy);
        record(saved, operationFor(request, wasEnabled), before, snapshot(saved));
        announce();
        return saved;
    }

    @Transactional
    public RowLevelPolicy delete(Long id) {
        RowLevelPolicy policy = get(id);
        String before = snapshot(policy);

        // Ghi nhật ký trước khi xoá.
        record(policy, RowLevelPolicyAudit.Operation.DELETE, before, null);
        repository.delete(policy);
        announce();

        // Trả lại dòng vừa xoá vì giao diện đọc nội dung phản hồi của lệnh DELETE.
        return policy;
    }

    public RowLevelPolicyResponse toResponse(RowLevelPolicy policy) {
        return RowLevelPolicyResponse.from(
                policy,
                codec.read(policy.getScope()),
                // Giữ null để giao diện phân biệt "không khai riêng" với "khai riêng mà giống nhau".
                policy.getCheckScope() == null ? null : codec.read(policy.getCheckScope()));
    }

    private void announce() {
        events.publishEvent(new RowLevelPoliciesChanged.Changed());
    }

    private RowLevelRegistry.Managed resource(String name) {
        return registry.byResource(name).orElseThrow(() -> new PolicyValidationException(
                "resource",
                "Chức năng \"%s\" không có phạm vi dòng. Các chức năng có phạm vi: %s".formatted(
                        name, registry.all().stream().map(RowLevelRegistry.Managed::resource).toList())));
    }

    private static PolicyKind kind(String value) {
        try {
            return PolicyKind.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new PolicyValidationException("kind", "Loại phạm vi phải là SCOPE hoặc FILTER");
        }
    }

    private static Action action(String value) {
        try {
            return Action.from(value);
        } catch (IllegalArgumentException e) {
            throw new PolicyValidationException("action", "Thao tác phải là read, write hoặc delete");
        }
    }

    /**
     * Vai của chính sách. {@code FILTER} không được gắn vai, vì nếu gắn thì ai không giữ vai đó sẽ thoát lệnh cấm.
     * {@code SCOPE} bắt buộc có vai. CSDL cũng chặn bằng {@code ck_rlp_kind}.
     */
    private Role role(PolicyKind kind, RoleRef ref) {
        Long id = ref == null ? null : ref.id();

        if (kind == PolicyKind.FILTER) {
            if (id != null) {
                throw new PolicyValidationException("role",
                        "Giới hạn (FILTER) áp cho mọi người nên không gắn vai trò");
            }
            return null;
        }
        if (id == null) {
            throw new PolicyValidationException("role", "Phạm vi (SCOPE) phải gắn vai trò được mở rộng");
        }
        return roleService.get(id);
    }

    private static RowLevelPolicyAudit.Operation operationFor(
            RowLevelPolicyPatchRequest request, boolean wasEnabled) {

        // Chỉ bật hoặc tắt thì ghi đúng là bật, tắt, không ghi chung là sửa.
        if (request.enabled() != null && request.enabled() != wasEnabled
                && request.scope() == null && request.checkScope() == null
                && request.role() == null && request.action() == null
                && request.name() == null && request.policyGroup() == null && request.description() == null) {
            return request.enabled()
                    ? RowLevelPolicyAudit.Operation.ENABLE
                    : RowLevelPolicyAudit.Operation.DISABLE;
        }
        return RowLevelPolicyAudit.Operation.UPDATE;
    }

    private void record(
            RowLevelPolicy policy,
            RowLevelPolicyAudit.Operation operation,
            String before,
            String after) {

        auditRepository.save(new RowLevelPolicyAudit(
                policy.getId(),
                operation,
                before,
                after,
                currentUser(),
                // Lưu cả tên đăng nhập để dòng nhật ký còn đọc được khi tài khoản đã bị xoá.
                CurrentUser.username().orElse("system")));
    }

    /** Chính sách dạng JSON để ghi nhật ký. */
    private String snapshot(RowLevelPolicy policy) {
        JsonNode node = mapper.valueToTree(toResponse(policy));
        return mapper.writeValueAsString(node);
    }

    /** Người đang thao tác, null khi không có ai đăng nhập. */
    private User currentUser() {
        return CurrentUser.id().map(userService::get).orElse(null);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
