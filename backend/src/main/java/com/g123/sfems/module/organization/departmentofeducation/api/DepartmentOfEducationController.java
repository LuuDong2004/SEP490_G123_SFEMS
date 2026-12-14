package com.g123.sfems.module.organization.departmentofeducation.api;

import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.module.organization.departmentofeducation.api.dto.DepartmentOfEducationPatchRequest;
import com.g123.sfems.module.organization.departmentofeducation.api.dto.DepartmentOfEducationRequest;
import com.g123.sfems.module.organization.departmentofeducation.api.dto.DepartmentOfEducationResponse;
import com.g123.sfems.module.organization.departmentofeducation.service.DepartmentOfEducationService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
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

/**
 * API cơ quan quản lý {@code /api/departments_of_education}. Đường dẫn phải trùng tên resource trong {@code routes.tsx}.
 */
@RestController
@RequestMapping("/api/departments_of_education")
public class DepartmentOfEducationController {

    private final DepartmentOfEducationService service;

    // Chỉ dùng để ghi quyền trên từng dòng vào phản hồi, việc lọc phạm vi do service làm.
    private final RowLevelSecurity rowLevel;

    public DepartmentOfEducationController(
            DepartmentOfEducationService service, RowLevelSecurity rowLevel) {
        this.service = service;
        this.rowLevel = rowLevel;
    }

    /** Danh sách có phân trang. Có tham số {@code ids} thì trả đúng các dòng đó, không phân trang. */
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.DEPARTMENTS_OF_EDUCATION_READ + "')")
    public ResponseEntity<List<DepartmentOfEducationResponse>> list(
            @RequestParam MultiValueMap<String, String> query) {
        ListParams params = new ListParams(query);

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            List<DepartmentOfEducationResponse> rows = service.getMany(ids).stream()
                    .map(row -> DepartmentOfEducationResponse.from(row, rowLevel))
                    .toList();
            return ListResponse.of(rows, rows.size());
        }

        Page<DepartmentOfEducation> page = service.list(params);
        return ListResponse.of(
                page.map(row -> DepartmentOfEducationResponse.from(row, rowLevel)).getContent(),
                page.getTotalElements());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.DEPARTMENTS_OF_EDUCATION_READ + "')")
    public DepartmentOfEducationResponse get(@PathVariable Long id) {
        return DepartmentOfEducationResponse.from(service.get(id), rowLevel);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.DEPARTMENTS_OF_EDUCATION_WRITE + "')")
    public ResponseEntity<DepartmentOfEducationResponse> create(
            @Valid @RequestBody DepartmentOfEducationRequest request) {
        DepartmentOfEducation created = service.create(request);
        return ResponseEntity
                .created(URI.create("/api/departments_of_education/" + created.getId()))
                .body(DepartmentOfEducationResponse.from(created, rowLevel));
    }

    @RequestMapping(value = "/{id}", method = {RequestMethod.PATCH, RequestMethod.PUT})
    @PreAuthorize("hasAuthority('" + Permissions.DEPARTMENTS_OF_EDUCATION_WRITE + "')")
    public DepartmentOfEducationResponse update(
            @PathVariable Long id, @Valid @RequestBody DepartmentOfEducationPatchRequest request) {
        return DepartmentOfEducationResponse.from(service.update(id, request), rowLevel);
    }

    /** Xoá và trả lại bản ghi vừa xoá, vì frontend đọc body trả về. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.DEPARTMENTS_OF_EDUCATION_DELETE + "')")
    public DepartmentOfEducationResponse delete(@PathVariable Long id) {
        return DepartmentOfEducationResponse.from(service.delete(id));
    }
}
