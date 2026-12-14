package com.g123.sfems.module.security.permission.service;

import com.g123.sfems.domain.security.permission.Permission;
import com.g123.sfems.module.security.permission.repo.PermissionRepository;
import com.g123.sfems.module.security.permission.repo.PermissionSpecifications;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.web.ListParams;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Đọc danh mục mã quyền. Không có thêm hay xoá vì mã quyền chỉ có nghĩa khi có code kiểm nó, thêm mới bằng changelog. */
@Service
@Transactional(readOnly = true)
public class PermissionService {

    /** Cột được sắp xếp ở danh sách. Cột khác bị bỏ qua. */
    private static final Set<String> SORTABLE = Set.of("id", "code", "name", "systemPermission");

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.asc("code"));

    private final PermissionRepository repository;

    public PermissionService(PermissionRepository repository) {
        this.repository = repository;
    }

    public Page<Permission> list(ListParams params) {
        return repository.findAll(
                PermissionSpecifications.from(params),
                params.pageable(SORTABLE, DEFAULT_SORT));
    }

    public Permission get(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Permission", id));
    }

    public List<Permission> getMany(List<Long> ids) {
        return repository.findAllById(ids);
    }

    /** Lấy các quyền theo id. Có id không tồn tại thì báo lỗi cả lần, không lặng lẽ lưu vai thiếu quyền. */
    public List<Permission> resolveAll(List<Long> ids) {
        List<Permission> found = repository.findAllById(ids);
        if (found.size() != Set.copyOf(ids).size()) {
            Set<Long> foundIds = found.stream().map(Permission::getId).collect(Collectors.toSet());
            Long missing = ids.stream().filter(id -> !foundIds.contains(id)).findFirst().orElse(null);
            throw new ResourceNotFoundException("Permission", missing);
        }
        return found;
    }
}
