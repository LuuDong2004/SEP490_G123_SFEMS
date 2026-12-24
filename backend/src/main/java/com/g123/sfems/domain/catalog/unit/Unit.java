package com.g123.sfems.domain.catalog.unit;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.domain.catalog.base.SystemKeyed;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import java.math.BigDecimal;

/** Đơn vị tính, danh mục dùng chung. Có cờ cho phép số lẻ: kg, lít, mét thì được, cái / chiếc / bộ thì không. */
@Entity
@Table(name = "units")
public class Unit extends CatalogEntity implements SystemKeyed {

    /** Mã chữ cố định mà nghiệp vụ dựa vào. Chỉ đọc, {@code null} với mục thêm sau. */
    @Column(name = "system_key", length = 64, insertable = false, updatable = false)
    private String systemKey;

    @Override
    public String getSystemKey() {
        return systemKey;
    }

    @Column(name = "allows_fraction", nullable = false)
    private boolean allowsFraction;

    public boolean isAllowsFraction() {
        return allowsFraction;
    }

    public void setAllowsFraction(boolean allowsFraction) {
        this.allowsFraction = allowsFraction;
    }

    /** Số lượng này có hợp với đơn vị không. Số lẻ chỉ được khi đơn vị cho phép. */
    public static boolean accepts(Unit unit, BigDecimal quantity) {
        if (quantity == null || quantity.stripTrailingZeros().scale() <= 0) {
            return true;
        }
        return unit != null && unit.isAllowsFraction();
    }
}
