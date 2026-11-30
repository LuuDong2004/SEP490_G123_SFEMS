package com.g123.sfems.module.catalog.ward;

import com.g123.sfems.domain.catalog.ward.Ward;
import com.g123.sfems.module.catalog.base.CatalogController;
import com.g123.sfems.module.catalog.base.dto.CatalogPatchRequest;
import com.g123.sfems.module.catalog.base.dto.CatalogRequest;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code /api/wards} — danh mục phường/xã: xem, thêm, sửa, xoá theo khuôn chung của danh mục. */
@RestController
@RequestMapping("/api/wards")
public class WardController extends CatalogController<Ward, CatalogRequest, CatalogPatchRequest> {

    public WardController(WardService service, RowLevelSecurity rowLevel) {
        super(service, rowLevel);
    }

    @Override
    protected String resource() {
        return "wards";
    }
}
