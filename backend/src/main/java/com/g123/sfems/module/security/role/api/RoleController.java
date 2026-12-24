package com.g123.sfems.module.security.role.api;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.module.security.role.api.dto.RolePatchRequest;
import com.g123.sfems.module.security.role.api.dto.RoleRequest;
import com.g123.sfems.module.security.role.api.dto.RoleResponse;
import com.g123.sfems.module.security.role.service.RoleService;
import com.g123.sfems.shared.security.Permissions;
import com.g123.sfems.shared.web.ListParams;
import com.g123.sfems.shared.web.ListResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API vai trò {@code /api/roles}: danh sách, xem, tạo, sửa, xoá. */
@RestController
@RequestMapping("/api/roles")
public class RoleController {

    private final RoleService service;

    public RoleController(RoleService service) {
        this.service = service;
    }

    /** Danh sách có phân trang. Có tham số {@code ids} thì trả đúng các vai đó, không phân trang. */
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.ROLES_READ + "')")
    public ResponseEntity<List<RoleResponse>> list(@RequestParam MultiValueMap<String, String> query) {
        ListParams params = new ListParams(query);

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            List<RoleResponse> rows = service.getMany(ids).stream()
                    .map(RoleResponse::from)
                    .toList();
            return ListResponse.of(rows, rows.size());
        }

        Page<Role> page = service.list(params);
        return ListResponse.of(page.map(RoleResponse::from).getContent(), page.getTotalElements());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ROLES_READ + "')")
    public RoleResponse get(@PathVariable Long id) {
        return RoleResponse.from(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.ROLES_WRITE + "')")
    public ResponseEntity<RoleResponse> create(@Valid @RequestBody RoleRequest request) {
        Role created = service.create(request);
        return ResponseEntity
                .created(URI.create("/api/roles/" + created.getId()))
                .body(RoleResponse.from(created));
    }

    /** Sửa vai. Nhận cả PATCH (giao diện gửi) và PUT. */
    @RequestMapping(value = "/{id}", method = {RequestMethod.PATCH, RequestMethod.PUT})
    @PreAuthorize("hasAuthority('" + Permissions.ROLES_WRITE + "')")
    public RoleResponse update(@PathVariable Long id, @Valid @RequestBody RolePatchRequest request) {
        return RoleResponse.from(service.update(id, request));
    }

    /** Trả lại dòng vừa xoá vì giao diện đọc nội dung phản hồi của lệnh DELETE. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ROLES_DELETE + "')")
    public RoleResponse delete(@PathVariable Long id) {
        return RoleResponse.from(service.delete(id));
    }
}
