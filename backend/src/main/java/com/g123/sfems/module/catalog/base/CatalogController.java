package com.g123.sfems.module.catalog.base;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.module.catalog.base.dto.CatalogInput;
import com.g123.sfems.module.catalog.base.dto.CatalogResponse;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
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

/**
 * Các API chung của một danh mục. Lớp con khai {@code @RestController}, {@code @RequestMapping("/api/<tên>")}, đường dẫn
 * phải trùng tên resource trong {@code routes.tsx}.
 * Mã quyền suy từ tên resource: {@code #root.this.authority('read')} trả về {@code <resource>:read}.
 */
public abstract class CatalogController<
        T extends CatalogEntity, C extends CatalogInput, P extends CatalogInput> {

    private final CatalogService<T, C, P> service;
    private final RowLevelSecurity rowLevel;

    protected CatalogController(CatalogService<T, C, P> service, RowLevelSecurity rowLevel) {
        this.service = service;
        this.rowLevel = rowLevel;
    }

    /** Tên resource, ví dụ {@code units}. Dùng làm nửa đầu mã quyền và đường dẫn. */
    protected abstract String resource();

    /** Mã quyền cho một hành động. Phải public vì SpEL của {@code @PreAuthorize} gọi qua {@code #root.this}. */
    public String authority(String action) {
        return resource() + ":" + action;
    }

    /** Phản hồi của một mục. Danh mục có trường riêng thì ghi đè để trả thêm. */
    protected Object respond(T item, RowLevelSecurity rowLevel) {
        return CatalogResponse.from(item, rowLevel);
    }

    /** Phản hồi của một mục trong danh sách. Ghi đè để bỏ trường văn bản dài chỉ dùng ở màn chi tiết. */
    protected Object respondInList(T item, RowLevelSecurity rowLevel) {
        return respond(item, rowLevel);
    }

    /** Danh sách có phân trang. Có tham số {@code ids} thì trả đúng các mục đó, không phân trang. */
    @GetMapping
    @PreAuthorize("hasAuthority(#root.this.authority('read'))")
    public ResponseEntity<List<Object>> list(
            @RequestParam MultiValueMap<String, String> query) {
        ListParams params = new ListParams(query);

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            List<Object> rows = service.getMany(ids).stream()
                    .map(row -> respond(row, rowLevel))
                    .toList();
            return ListResponse.of(rows, rows.size());
        }

        Page<T> page = service.list(params);
        return ListResponse.of(
                page.map(row -> respondInList(row, rowLevel)).getContent(),
                page.getTotalElements());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority(#root.this.authority('read'))")
    public Object get(@PathVariable Long id) {
        return respond(service.get(id), rowLevel);
    }

    @PostMapping
    @PreAuthorize("hasAuthority(#root.this.authority('write'))")
    public ResponseEntity<Object> create(@Valid @RequestBody C request) {
        T created = service.create(request);
        return ResponseEntity
                .created(URI.create("/api/" + resource() + "/" + created.getId()))
                .body(respond(created, rowLevel));
    }

    @RequestMapping(value = "/{id}", method = {RequestMethod.PATCH, RequestMethod.PUT})
    @PreAuthorize("hasAuthority(#root.this.authority('write'))")
    public Object update(@PathVariable Long id, @Valid @RequestBody P request) {
        return respond(service.update(id, request), rowLevel);
    }

    /** Xoá và trả lại bản ghi vừa xoá, vì frontend đọc body trả về. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority(#root.this.authority('delete'))")
    public Object delete(@PathVariable Long id) {
        return respond(service.delete(id), null);
    }
}
