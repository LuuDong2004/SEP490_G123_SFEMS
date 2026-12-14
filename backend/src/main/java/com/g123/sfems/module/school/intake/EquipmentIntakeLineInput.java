package com.g123.sfems.module.school.intake;

import com.g123.sfems.domain.catalog.enums.AssetCategory;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.PhysicalDigitalType;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.shared.validation.DateRule;
import com.g123.sfems.shared.validation.DateValue;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Một dòng của phiếu ghi tăng. Gửi nguyên danh sách, dòng không gửi là bị xoá.
 * Dòng có {@code id} thì được sửa tại chỗ vì tệp đính kèm gắn theo id.
 */
public record EquipmentIntakeLineInput(
        @NotNull(message = "Vui lòng chọn thiết bị trong danh mục")
        IdRef catalog,
        @Text(value = FieldRule.NAME, label = "Tên thiết bị", max = 200, min = 2)
        String name,
        PhysicalDigitalType physicalOrDigital,
        AssetCategory assetCategory,
        @NotNull(message = "Vui lòng nhập số lượng theo chứng từ")
        @Min(value = 1, message = "Số lượng theo chứng từ tối thiểu là 1")
        @Num(value = NumberRule.QUANTITY, label = "Số lượng theo chứng từ")
        Integer documentQuantity,
        @NotNull(message = "Vui lòng nhập số lượng thực nhận")
        @Min(value = 0, message = "Số lượng thực nhận không được âm")
        @Num(value = NumberRule.QUANTITY_OR_ZERO, label = "Số lượng thực nhận")
        Integer receivedQuantity,
        @Text(value = FieldRule.NOTE, label = "Lý do nhận khác hoá đơn", max = 255, min = 5)
        String varianceReason,
        @Num(value = NumberRule.UNIT_PRICE, label = "Đơn giá")
        BigDecimal unitPrice,
        IdRef room,
        Map<String, Object> details,
        // Thông tin riêng của dòng, để trống thì theo đầu phiếu.
        @Text(value = FieldRule.NAME, label = "Nhà cung cấp", max = 200, min = 2)
        String supplier,
        @Text(value = FieldRule.SHORT_TEXT, label = "Số hoá đơn", max = 100)
        String documentNo,
        @DateValue(value = DateRule.PAST_OR_TODAY, label = "Ngày hoá đơn")
        LocalDate documentDate,
        FundingSource fundingSource,
        @Text(value = FieldRule.SHORT_TEXT, label = "Ghi rõ nguồn kinh phí", max = 200, min = 5)
        String fundingNote,
        IdRef acquisitionMethod,
        @Text(value = FieldRule.SHORT_TEXT, label = "Ghi rõ hình thức mua sắm", max = 200, min = 5)
        String acquisitionNote,
        @Num(value = NumberRule.WARRANTY_MONTHS, label = "Bảo hành (tháng)")
        Integer warrantyMonths,
        // Model, hãng của lô hàng này.
        @Text(value = FieldRule.SHORT_TEXT, label = "Model", max = 50)
        String model,
        @Text(value = FieldRule.SHORT_TEXT, label = "Hãng sản xuất", max = 100)
        String manufacturer,
        @Text(value = FieldRule.NOTE, label = "Thông tin khác")
        String otherInfo,
        // Chỉ dùng cho vật tư tiêu hao, hoá chất.
        @DateValue(value = DateRule.ANY, label = "Hạn sử dụng")
        LocalDate expiryDate,
        // Quy cách bao bì của vật tư, hoá chất: 1 packUnit = packSize đơn vị của thiết bị.
        IdRef packUnit,
        @DecimalMin(value = "0.001", message = "Lượng trong một bao bì phải lớn hơn 0")
        @Num(value = NumberRule.DECIMAL_QUANTITY, label = "Quy cách")
        BigDecimal packSize,
        // Số serial của từng cái theo thứ tự, không bắt buộc. Service kiểm không quá số lượng và không trùng trong
        // trường.
        @Size(max = 10000, message = "Quá nhiều số serial")
        List<@Text(value = FieldRule.SERIAL, label = "Số serial", min = 3) String> serialNumbers,
        // Id của dòng đang có, dòng mới thì để trống.
        Long id,
        // Phòng nhận của từng cái theo vị trí, null là theo phòng nhận của dòng.
        @Size(max = 10000, message = "Quá nhiều phòng nhận")
        List<Long> unitRoomIds,
        // Model, hãng, bảo hành, thông tin khác của từng cái theo vị trí, trống là theo dòng.
        @Size(max = 10000, message = "Quá nhiều dòng")
        List<@Text(value = FieldRule.SHORT_TEXT, label = "Model", max = 50) String> unitModels,
        @Size(max = 10000, message = "Quá nhiều dòng")
        List<@Text(value = FieldRule.SHORT_TEXT, label = "Hãng sản xuất", max = 100) String> unitManufacturers,
        @Size(max = 10000, message = "Quá nhiều dòng")
        List<@Num(value = NumberRule.WARRANTY_MONTHS, label = "Bảo hành (tháng)") Integer> unitWarrantyMonths,
        @Size(max = 10000, message = "Quá nhiều dòng")
        List<@Text(value = FieldRule.NOTE, label = "Thông tin khác") String> unitOtherInfos,
        // Vị trí (từ 0) của hoá đơn trong documents của phiếu, không gửi thì là hoá đơn đầu tiên.
        Integer documentIndex) {
}
