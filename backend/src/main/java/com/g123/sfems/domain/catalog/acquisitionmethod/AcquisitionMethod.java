package com.g123.sfems.domain.catalog.acquisitionmethod;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.domain.catalog.base.SystemKeyed;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Hình thức mua sắm, danh mục dùng chung cho mọi trường. */
@Entity
@Table(name = "acquisition_methods")
public class AcquisitionMethod extends CatalogEntity implements SystemKeyed {

    /** Mã chữ cố định mà nghiệp vụ dựa vào. Chỉ đọc, {@code null} với mục thêm sau. */
    @Column(name = "system_key", length = 64, insertable = false, updatable = false)
    private String systemKey;

    @Override
    public String getSystemKey() {
        return systemKey;
    }
}
