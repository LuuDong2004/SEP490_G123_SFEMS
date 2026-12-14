package com.g123.sfems.module.catalog.originsource;

import com.g123.sfems.domain.catalog.originsource.OriginSource;
import com.g123.sfems.module.catalog.base.CatalogRepository;

public interface OriginSourceRepository extends CatalogRepository<OriginSource> {

    /** Dòng danh mục của một quy tắc, khoá hệ thống là tên {@code OriginRule}. */
    java.util.Optional<OriginSource> findBySystemKey(String systemKey);
}
