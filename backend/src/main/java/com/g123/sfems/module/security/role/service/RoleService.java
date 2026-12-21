package com.g123.sfems.module.security.role.service;

import com.g123.sfems.domain.security.permission.Permission;
import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.module.security.permission.service.PermissionGrants;
import com.g123.sfems.module.security.permission.service.PermissionService;
import com.g123.sfems.module.security.role.api.dto.PermissionRef;
import com.g123.sfems.module.security.role.api.dto.RolePatchRequest;
import com.g123.sfems.module.security.role.api.dto.RoleRequest;
import com.g123.sfems.module.security.role.repo.RoleRepository;
import com.g123.sfems.module.security.role.repo.RoleSpecifications;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.AuthoritiesChanged;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.web.ListParams;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nghiệp vụ vai trò: xem, tạo, sửa, xoá vai trò và gán mã quyền cho vai trò. */
@Service
@Transactional(readOnly = true)
public class RoleService {

    /** Cột được sắp xếp ở danh sách. Cột khác bị bỏ qua. */
    private static final Set<String> SORTABLE = Set.of("id", "code", "name", "systemRole", "roleType");

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.asc("code"));

    /** Vai bị khoá quyền. Nếu sửa được thì quản trị viên có thể tự bỏ quyền quản lý vai và không ai mở lại được. */
    private static final String ADMIN = "ADMIN";

    private final RoleRepository repository;

    // Quyền đọc qua service của phân hệ quyền để id không tồn tại trả 404 giống API của phân hệ đó.
    private final PermissionService permissionService;

    // Báo quyền của vai đã đổi. Không dò xem tài khoản nào giữ vai, xem AuthoritiesChanged.ForEveryone.
    private final ApplicationEventPublisher events;

    public RoleService(RoleRepository repository,
                       PermissionService permissionService,
                       ApplicationEventPublisher events) {
        this.repository = repository;
        this.permissionService = permissionService;
        this.events = events;
    }

    public Page<Role> list(ListParams params) {
        return repository.findAll(
                RoleSpecifications.from(params),
                params.pageable(SORTABLE, DEFAULT_SORT));
    }

    public Role get(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Role", id));
    }

    /** Vai theo mã (SCHOOL_STAFF, SCHOOL_LEADER…), cho các chỗ cấp tài khoản có vai cố định. */
    public Role getByCode(String code) {
        return repository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new ResourceNotFoundException("Role", code));
    }

    public List<Role> getMany(List<Long> ids) {
        return repository.findAllById(ids);
    }

    /** Lấy các vai theo id. Có id không tồn tại thì báo lỗi cả lần, không lặng lẽ lưu tài khoản thiếu quyền. */
    public List<Role> resolveAll(List<Long> ids) {
        List<Role> found = repository.findAllById(ids);
        if (found.size() != Set.copyOf(ids).size()) {
            Set<Long> foundIds = new LinkedHashSet<>();
            found.forEach(role -> foundIds.add(role.getId()));
            Long missing = ids.stream().filter(id -> !foundIds.contains(id)).findFirst().orElse(null);
            throw new ResourceNotFoundException("Role", missing);
        }
        return found;
    }

    @Transactional
    public Role create(RoleRequest request) {
        String code = request.code().trim();
        requireCodeAvailable(code, null);
        requireNameAvailable(request.name().trim(), request.roleType(), null);

        Role role = new Role(code, request.name().trim(), trimToNull(request.description()), false,
                request.roleType());
        role.setPermissions(resolvePermissions(request.permissions(), role.getRoleType()));
        return repository.save(role);
    }

    @Transactional
    public Role update(Long id, RolePatchRequest request) {
        Role role = get(id);

        if (request.code() != null) {
            String code = request.code().trim();
            if (role.isSystemRole() && !code.equalsIgnoreCase(role.getCode())) {
                // Dữ liệu mẫu và code tham chiếu vai hệ thống theo mã nên không cho đổi.
                throw new ConflictException("Không đổi được mã của vai trò hệ thống");
            }
            requireCodeAvailable(code, role.getId());
            role.setCode(code);
        }
        if (request.name() != null) {
            requireNameAvailable(request.name().trim(), role.getRoleType(), role.getId());
            role.setName(request.name().trim());
        }
        if (request.description() != null) {
            role.setDescription(trimToNull(request.description()));
        }
        // null là giữ nguyên quyền, danh sách rỗng là bỏ hết quyền.
        if (request.permissions() != null && !samePermissions(role, request.permissions())) {
            if (ADMIN.equals(role.getCode())) {
                throw new ConflictException("Quyền của vai Quản trị viên được khoá, không sửa được");
            }
            role.setPermissions(resolvePermissions(request.permissions(), role.getRoleType()));
            events.publishEvent(new AuthoritiesChanged.ForEveryone());
        }
        return repository.save(role);
    }

    /** Xoá vai. Vai còn gán cho tài khoản thì từ chối (409) và báo số tài khoản đang giữ. */
    @Transactional
    public Role delete(Long id) {
        Role role = get(id);
        if (role.isSystemRole()) {
            throw new ConflictException(
                    "%s là vai trò hệ thống, không xoá được".formatted(role.getCode()));
        }
        long holders = repository.countHolders(role.getId());
        if (holders > 0) {
            throw new ConflictException(("Vai trò %s đang được gán cho %d tài khoản — gỡ vai trò khỏi các tài khoản đó"
                    + " ở màn Người dùng rồi xoá lại").formatted(role.getCode(), holders));
        }
        repository.delete(role);
        // Không còn ai giữ vai này, nhưng vẫn báo cho chắc, chỉ tốn một lần nạp lại quyền.
        events.publishEvent(new AuthoritiesChanged.ForEveryone());

        // Trả lại dòng vừa xoá vì giao diện đọc nội dung phản hồi của lệnh DELETE.
        return role;
    }

    /** Form luôn gửi lại cả bộ quyền dù chỉ đổi tên, mô tả. Bộ quyền không đổi thì không coi là sửa quyền. */
    private static boolean samePermissions(Role role, List<PermissionRef> refs) {
        Set<Long> current = new LinkedHashSet<>();
        role.getPermissions().forEach(p -> current.add(p.getId()));
        Set<Long> asked = new LinkedHashSet<>();
        refs.forEach(ref -> asked.add(ref.id()));
        return current.equals(asked);
    }

    /** Từ chối quyền mà loại vai này không mang được ({@link PermissionGrants}) và vai vừa lập vừa duyệt cùng loại phiếu. */
    private Set<Permission> resolvePermissions(List<PermissionRef> refs, UserType roleType) {
        List<Long> ids = refs.stream().map(PermissionRef::id).toList();
        Set<Permission> permissions = new LinkedHashSet<>(permissionService.resolveAll(ids));
        for (Permission permission : permissions) {
            if (!PermissionGrants.grantable(permission, roleType)) {
                throw new FieldValidationException("permissions", "Quyền %s (%s) không dùng cho vai %s".formatted(
                        permission.getCode(), permission.getScope().label().toLowerCase(Locale.ROOT),
                        roleType.label()));
            }
        }
        Set<String> codes = new LinkedHashSet<>();
        permissions.forEach(p -> codes.add(p.getCode()));
        List<String> both = PermissionGrants.selfApproving(codes);
        if (!both.isEmpty()) {
            throw new FieldValidationException("permissions",
                    "Một vai không được vừa lập vừa duyệt: %s".formatted(String.join(", ", both)));
        }
        return permissions;
    }

    /** Vai theo mã, phải đúng loại {@code type}. */
    public Role getByCode(String code, UserType type) {
        Role role = getByCode(code);
        if (role.getRoleType() != type) {
            throw new FieldValidationException("role", "Vai \"%s\" không dùng cho tài khoản %s".formatted(
                    role.getName(), type.label()));
        }
        return role;
    }

    /** Báo trùng mã. {@code selfId} là vai đang sửa, null khi tạo mới. */
    private void requireCodeAvailable(String code, Long selfId) {
        repository.findByCodeIgnoreCase(code).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                throw new ConflictException("Vai trò có mã %s đã tồn tại".formatted(code));
            }
        });
    }

    /**
     * Tên vai không trùng trong cùng loại tài khoản, vì ô chọn vai chỉ hiện tên. Khác loại thì được trùng
     * (ví dụ "Cán bộ thiết bị" ở Sở và ở trường).
     */
    private void requireNameAvailable(String name, UserType roleType, Long selfId) {
        if (repository.existsByRoleTypeAndNameIgnoreCaseAndIdNot(roleType, name, selfId == null ? -1L : selfId)) {
            throw new FieldValidationException("name", "Tên vai trò đã có");
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
