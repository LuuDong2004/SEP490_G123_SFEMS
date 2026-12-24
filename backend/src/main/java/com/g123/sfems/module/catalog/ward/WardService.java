package com.g123.sfems.module.catalog.ward;

import com.g123.sfems.domain.catalog.ward.Ward;
import com.g123.sfems.module.catalog.base.CatalogService;
import com.g123.sfems.module.catalog.base.dto.CatalogPatchRequest;
import com.g123.sfems.module.catalog.base.dto.CatalogRequest;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.springframework.stereotype.Service;

/** Nghiệp vụ danh mục phường/xã. */
@Service
public class WardService extends CatalogService<Ward, CatalogRequest, CatalogPatchRequest> {

    @Override
    protected boolean codeLocked() {
        return true;
    }

    public WardService(WardRepository repository, RowLevelSecurity rowLevel) {
        super(repository, rowLevel, Ward.class, Ward::new, "Phường/Xã");
    }

    /** Phường trùng tên thì ô chọn địa chỉ của trường không phân biệt được. */
    @Override
    protected boolean uniqueName() {
        return true;
    }

    /** Mã phường/xã nhập tay phải đúng 5 chữ số theo danh mục hành chính quốc gia. */
    @Override
    protected void applyCreate(Ward item, CatalogRequest request) {
        if (item.getCode() != null && !item.getCode().isBlank() && !item.getCode().matches("^[0-9]{5}$")) {
            throw new FieldValidationException("code", "Mã phường/xã gồm 5 chữ số, vd. 26734");
        }
    }
}
