package com.g123.sfems.module.school.intake;

import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.shared.validation.DateRule;
import com.g123.sfems.shared.validation.DateValue;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import java.time.LocalDate;

/**
 * Một hoá đơn của phiếu ghi tăng, gửi nguyên danh sách cùng các dòng. Hoá đơn có {@code id} thì được sửa tại chỗ
 * vì tệp hoá đơn gắn theo id. Dòng trỏ tới hoá đơn bằng {@link EquipmentIntakeLineInput#documentIndex()}.
 */
public record EquipmentIntakeDocumentInput(
        Long id,
        @Text(value = FieldRule.NAME, label = "Nhà cung cấp", max = 200, min = 2)
        String supplier,
        @Text(value = FieldRule.TAX_CODE, label = "Mã số thuế")
        String taxCode,
        // Phiếu mua sắm còn kiểm định dạng số hoá đơn ở service, nguồn khác ghi số quyết định hoặc biên bản.
        @Text(value = FieldRule.SHORT_TEXT, label = "Số chứng từ", max = 100)
        String documentNo,
        @DateValue(value = DateRule.PAST_OR_TODAY, label = "Ngày chứng từ")
        LocalDate documentDate,
        FundingSource fundingSource,
        @Text(value = FieldRule.SHORT_TEXT, label = "Ghi rõ nguồn kinh phí", max = 200, min = 5)
        String fundingNote,
        IdRef acquisitionMethod,
        @Text(value = FieldRule.SHORT_TEXT, label = "Ghi rõ hình thức mua sắm", max = 200, min = 5)
        String acquisitionNote,
        // Số điện thoại hoặc email, kiểm ở EquipmentIntakeService.contactProblem.
        String contact) {
}
