package com.g123.sfems.domain.organization;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/**
 * Cơ quan quản lý của trường được xác định bằng cách nào, để phân biệt dữ liệu thật với phần suy luận.
 * Khai báo theo độ tin cậy giảm dần. Hai nhóm cuối cần Sở đối soát.
 */
public enum DepartmentSource {

    /** Theo phân cấp quản lý: THPT thuộc Sở GD&amp;ĐT. */
    PHAN_CAP,

    /** Địa bàn có sẵn trong dữ liệu nguồn. */
    NGUON,

    /** Suy từ phường cũ trong địa chỉ qua Nghị quyết 1685/NQ-UBTVQH15 (2025), phường cũ ứng đúng một phường mới. */
    NQ_1685,

    /** Như trên nhưng phải qua nhiều lần sắp xếp đơn vị hành chính (2021, 2025) nên kém chắc hơn {@link #NQ_1685}. */
    NHIEU_CHANG,

    /** Phường cũ bị chia cho nhiều phường mới, đã chọn một phường trong số đó. */
    PHUONG_CHIA,

    /** Địa chỉ chỉ có quận / huyện cũ, gán về phường đại diện của quận. Kém tin cậy nhất. */
    QUAN_CU;

    @JsonValue
    public String json() {
        return name().toLowerCase(Locale.ROOT);
    }

    @JsonCreator
    public static DepartmentSource from(String value) {
        return value == null ? null : valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
