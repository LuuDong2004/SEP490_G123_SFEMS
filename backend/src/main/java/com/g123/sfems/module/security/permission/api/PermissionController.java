package com.g123.sfems.module.security.permission.api;

import com.g123.sfems.domain.security.permission.Permission;
import com.g123.sfems.module.security.permission.api.dto.PermissionResponse;
import com.g123.sfems.module.security.permission.service.PermissionService;
import com.g123.sfems.shared.security.Permissions;
import com.g123.sfems.shared.web.ListParams;
import com.g123.sfems.shared.web.ListResponse;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API danh mục mã quyền {@code /api/permissions}, chỉ đọc. Mã quyền mới đi cùng code kiểm nó nên thêm bằng changelog. */
@RestController
@RequestMapping("/api/permissions")
@PreAuthorize("hasAuthority('" + Permissions.PERMISSIONS_READ + "')")
public class PermissionController {

    private final PermissionService service;

    public PermissionController(PermissionService service) {
        this.service = service;
    }

    /** Danh sách có phân trang. Có tham số {@code ids} thì trả đúng các quyền đó, không phân trang. */
    @GetMapping
    public ResponseEntity<List<PermissionResponse>> list(@RequestParam MultiValueMap<String, String> query) {
        ListParams params = new ListParams(query);

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            List<PermissionResponse> rows = service.getMany(ids).stream()
                    .map(PermissionResponse::from)
                    .toList();
            return ListResponse.of(rows, rows.size());
        }

        Page<Permission> page = service.list(params);
        return ListResponse.of(page.map(PermissionResponse::from).getContent(), page.getTotalElements());
    }

    @GetMapping("/{id}")
    public PermissionResponse get(@PathVariable Long id) {
        return PermissionResponse.from(service.get(id));
    }
}
