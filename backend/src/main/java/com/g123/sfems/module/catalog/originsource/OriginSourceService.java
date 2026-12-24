package com.g123.sfems.module.catalog.originsource;

import com.g123.sfems.domain.catalog.originsource.OriginRule;
import com.g123.sfems.domain.catalog.originsource.OriginSource;
import com.g123.sfems.module.catalog.base.CatalogService;
import com.g123.sfems.module.catalog.base.dto.CatalogPatchRequest;
import com.g123.sfems.module.catalog.base.dto.CatalogRequest;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.springframework.stereotype.Service;

/**
 * Nguồn hình thành. Danh mục cố định theo {@link OriginRule} nên không cho thêm, sửa, xoá, vì code rẽ nhánh theo từng
 * giá trị và dòng tự thêm sẽ không có quy tắc nào.
 */
@Service
public class OriginSourceService extends CatalogService<OriginSource, CatalogRequest, CatalogPatchRequest> {

    @Override
    protected boolean codeLocked() {
        return true;
    }

    private final OriginSourceRepository repository;

    public OriginSourceService(OriginSourceRepository repository, RowLevelSecurity rowLevel) {
        super(repository, rowLevel, OriginSource.class, OriginSource::new, "Nguồn hình thành");
        this.repository = repository;
    }

    @Override
    protected boolean uniqueName() {
        return true;
    }

    /** Dòng danh mục của một nguồn hình thành, dùng khi phiếu ghi tăng sinh từ phiếu nghiệp vụ khác. */
    public OriginSource of(OriginRule rule) {
        return repository.findBySystemKey(rule.name())
                .orElseThrow(() -> new IllegalStateException("Thiếu nguồn hình thành " + rule.name() + " trong danh mục"));
    }

    @Override
    public OriginSource create(CatalogRequest request) {
        throw fixed();
    }

    @Override
    public OriginSource update(Long id, CatalogPatchRequest request) {
        throw fixed();
    }

    @Override
    public OriginSource delete(Long id) {
        throw fixed();
    }

    private static FieldValidationException fixed() {
        return new FieldValidationException("code",
                "Nguồn hình thành là danh mục cố định (sáu nguồn), không thêm, sửa hay xoá được");
    }
}
