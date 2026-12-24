package com.g123.sfems.module.school.facility;

import java.util.List;
import java.util.Map;
import com.g123.sfems.domain.school.facility.FacilityStructure;
import com.g123.sfems.domain.school.facility.FacilityCondition;
import com.g123.sfems.domain.school.facility.RoomUsageStatus;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.school.base.SchoolOwnedInput;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

/**
 * Body tạo phòng. Giới hạn độ dài phải khớp {@code RoomService.MAX_*}. {@link RoomPatchRequest} không đặt giới hạn này
 * vì phòng cũ có thể dài hơn, service chỉ kiểm khi ô vừa đổi.
 */
public record RoomRequest(
        // Để trống thì hệ thống tự cấp mã.
        @Text(value = FieldRule.CODE, label = "Mã phòng", max = 20)
        String code,
        @NotBlank(message = "Vui lòng nhập tên")
        @Text(value = FieldRule.NAME, label = "Tên phòng", max = 100)
        String name,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,
        Boolean active,
        @Text(value = FieldRule.NOTE, label = "Ghi chú", max = 255)
        String note,
        IdRef school,
        IdRef campus,
        IdRef building,
        IdRef roomType,
        IdRef subject,
        @Text(value = FieldRule.SHORT_TEXT, label = "Vị trí", max = 100)
        String location,
        @Text(value = FieldRule.SHORT_TEXT, label = "Tầng", max = 50)
        String floor,
        @Num(value = NumberRule.AREA, label = "Diện tích")
        BigDecimal area,
        @Num(value = NumberRule.COUNT, label = "Sức chứa")
        Integer capacity,
        FacilityCondition condition,
        RoomUsageStatus usageStatus,
        IdRef managingStaff,
        @Text(value = FieldRule.SHORT_TEXT, label = "Đơn vị quản lý", max = 100)
        String managingUnit,
        /** Kết cấu của phòng. */
        FacilityStructure structure,
        /** Loại CSVC thứ hai mà phòng dùng kết hợp. */
        IdRef combinedType,
        /** Thông số riêng theo loại CSVC. */
        Map<String, String> params,
        /** Thứ mở cửa, 1 đến 7 theo ISO. Rỗng là mọi ngày. */
        List<Integer> openDays,
        /** Buổi mở cửa: SANG, CHIEU, TOI. Rỗng là mọi buổi. */
        List<String> openSessions) implements SchoolOwnedInput {
}
