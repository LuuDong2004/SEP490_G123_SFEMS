package com.g123.sfems.domain.catalog.originsource;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.domain.catalog.base.SystemKeyed;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Nguồn hình thành, danh mục dùng chung cho mọi trường. Luật của từng nguồn ở {@link OriginRule}. */
@Entity
@Table(name = "origin_sources")
public class OriginSource extends CatalogEntity implements SystemKeyed {

    /** Khoá hệ thống, trùng tên hằng của {@link OriginRule}. Chỉ đọc, mã hiển thị là NG001…. */
    @Column(name = "system_key", length = 64, insertable = false, updatable = false)
    private String systemKey;

    @Override
    public String getSystemKey() {
        return systemKey;
    }

    /** Chỉ dùng cho đối tượng dựng trong bộ nhớ khi test, JPA không ghi cột này. */
    public void setSystemKey(String systemKey) {
        this.systemKey = systemKey;
    }
}
