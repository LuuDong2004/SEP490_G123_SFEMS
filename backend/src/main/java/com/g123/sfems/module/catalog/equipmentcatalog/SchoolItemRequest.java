package com.g123.sfems.module.catalog.equipmentcatalog;

import com.g123.sfems.domain.catalog.enums.AssetCategory;
import com.g123.sfems.domain.catalog.equipmentcatalog.CatalogOrigin;
import com.g123.sfems.domain.catalog.equipmentcatalog.TrackingType;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.PhysicalDigitalType;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;

/**
 * Payload trường thêm thiết bị ngoài danh mục của Sở. Mã do hệ thống cấp, trường lấy từ tài khoản đăng nhập.
 * Môn học để trống là dùng chung.
 */
public record SchoolItemRequest(
        @NotBlank(message = "Vui lòng nhập tên")
        @Text(value = FieldRule.NAME, label = "Tên")
        String name,
        @NotNull(message = "Vui lòng chọn loại thiết bị")
        IdRef equipmentType,
        IdRef subject,
        /** Các môn dùng thiết bị này, môn đầu là môn chính. Có danh sách thì bỏ qua {@code subject}. */
        @Size(max = 6, message = "Chọn tối đa 6 môn")
        List<IdRef> subjects,
        @NotNull(message = "Vui lòng chọn đơn vị tính")
        IdRef unit,
        @NotNull(message = "Vui lòng chọn phân loại kế toán")
        AssetCategory assetCategory,
        TrackingType trackingType,
        PhysicalDigitalType physicalOrDigital,
        @NotNull(message = "Vui lòng chọn nguồn gốc")
        CatalogOrigin origin,
        @Text(value = FieldRule.SHORT_TEXT, label = "Model")
        String model,
        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note) {
}
