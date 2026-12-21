package com.g123.sfems.module.security.rowlevel.api;

import com.g123.sfems.domain.security.rowlevel.RowLevelPolicy;
import com.g123.sfems.module.security.rowlevel.api.dto.CoverageResponse;
import com.g123.sfems.module.security.rowlevel.api.dto.ExplainResponse;
import com.g123.sfems.module.security.rowlevel.api.dto.PolicyMetadataResponse;
import com.g123.sfems.module.security.rowlevel.api.dto.RowLevelPolicyPatchRequest;
import com.g123.sfems.module.security.rowlevel.api.dto.RowLevelPolicyRequest;
import com.g123.sfems.module.security.rowlevel.api.dto.RowLevelPolicyResponse;
import com.g123.sfems.module.security.rowlevel.api.dto.SimulateRequest;
import com.g123.sfems.module.security.rowlevel.api.dto.SimulateResponse;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPolicyInsights;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPolicyService;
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
 * API chính sách phạm vi dòng {@code /api/row_level_policies}, kèm bốn API hỗ trợ: {@code metadata}, {@code explain},
 * {@code simulate}, {@code coverage}.
 * {@code explain} và {@code simulate} cần thêm {@code users:read} vì chúng xem quyền của người khác.
 */
@RestController
@RequestMapping("/api/row_level_policies")
public class RowLevelPolicyController {

    private final RowLevelPolicyService service;
    private final RowLevelPolicyInsights insights;

    public RowLevelPolicyController(RowLevelPolicyService service, RowLevelPolicyInsights insights) {
        this.service = service;
        this.insights = insights;
    }

    /** Danh sách có phân trang. Có tham số {@code ids} thì trả đúng các chính sách đó, không phân trang. */
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.ROW_LEVEL_POLICIES_READ + "')")
    public ResponseEntity<List<RowLevelPolicyResponse>> list(
            @RequestParam MultiValueMap<String, String> query) {

        ListParams params = new ListParams(query);

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            List<RowLevelPolicyResponse> rows = service.getMany(ids).stream()
                    .map(service::toResponse)
                    .toList();
            return ListResponse.of(rows, rows.size());
        }

        Page<RowLevelPolicy> page = service.list(params);
        return ListResponse.of(
                page.map(service::toResponse).getContent(),
                page.getTotalElements());
    }

    /** Cột, phép so và khoá ngữ cảnh dùng được cho một resource, kèm chính sách khai trong mã nguồn. */
    @GetMapping("/metadata")
    @PreAuthorize("hasAuthority('" + Permissions.ROW_LEVEL_POLICIES_READ + "')")
    public PolicyMetadataResponse metadata(@RequestParam String resource) {
        return insights.metadata(resource);
    }

    /** Các chính sách áp cho một tài khoản trên một resource và kết quả gộp. */
    @GetMapping("/explain")
    @PreAuthorize("hasAuthority('" + Permissions.ROW_LEVEL_POLICIES_READ + "') "
            + "and hasAuthority('" + Permissions.USERS_READ + "')")
    public ExplainResponse explain(
            @RequestParam String resource,
            @RequestParam String action,
            @RequestParam Long userId) {
        return insights.explain(resource, action, userId);
    }

    /** Thử một tài khoản có làm được thao tác trên một bản ghi không, và vì sao không. */
    @PostMapping("/simulate")
    @PreAuthorize("hasAuthority('" + Permissions.ROW_LEVEL_POLICIES_READ + "') "
            + "and hasAuthority('" + Permissions.USERS_READ + "')")
    public SimulateResponse simulate(@Valid @RequestBody SimulateRequest request) {
        return insights.simulate(request);
    }

    /** Bảng vai và thao tác, để thấy chỗ chưa có chính sách. */
    @GetMapping("/coverage")
    @PreAuthorize("hasAuthority('" + Permissions.ROW_LEVEL_POLICIES_READ + "')")
    public CoverageResponse coverage() {
        return insights.coverage();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ROW_LEVEL_POLICIES_READ + "')")
    public RowLevelPolicyResponse get(@PathVariable Long id) {
        return service.toResponse(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.ROW_LEVEL_POLICIES_WRITE + "')")
    public ResponseEntity<RowLevelPolicyResponse> create(
            @Valid @RequestBody RowLevelPolicyRequest request) {

        RowLevelPolicy created = service.create(request);
        return ResponseEntity
                .created(URI.create("/api/row_level_policies/" + created.getId()))
                .body(service.toResponse(created));
    }

    /** Sửa chính sách. Nhận cả PATCH (giao diện gửi) và PUT. */
    @RequestMapping(value = "/{id}", method = {RequestMethod.PATCH, RequestMethod.PUT})
    @PreAuthorize("hasAuthority('" + Permissions.ROW_LEVEL_POLICIES_WRITE + "')")
    public RowLevelPolicyResponse update(
            @PathVariable Long id,
            @Valid @RequestBody RowLevelPolicyPatchRequest request) {

        return service.toResponse(service.update(id, request));
    }

    /** Trả lại dòng vừa xoá vì giao diện đọc nội dung phản hồi của lệnh DELETE. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ROW_LEVEL_POLICIES_DELETE + "')")
    public RowLevelPolicyResponse delete(@PathVariable Long id) {
        return service.toResponse(service.delete(id));
    }
}
