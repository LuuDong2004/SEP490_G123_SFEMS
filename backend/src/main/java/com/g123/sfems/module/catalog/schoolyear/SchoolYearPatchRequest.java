package com.g123.sfems.module.catalog.schoolyear;

import com.g123.sfems.module.catalog.base.dto.CatalogInput;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import com.g123.sfems.shared.validation.DateRange;
import com.g123.sfems.shared.validation.DateRule;
import com.g123.sfems.shared.validation.DateValue;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;

/**
 * Payload sửa năm học, {@code null} là để nguyên. {@code @DateRange} chỉ kiểm được khi gửi cả hai ngày, trường hợp gửi
 * một ngày do service kiểm trên giá trị đã gộp.
 */
@DateRange(from = "startDate", to = "endDate", message = "Ngày kết thúc phải sau ngày bắt đầu")
public record SchoolYearPatchRequest(
        @Size(min = 1, message = "Vui lòng nhập mã")
        @Text(value = FieldRule.CODE, label = "Mã", max = 64)
        String code,
        @Size(min = 1, message = "Vui lòng nhập tên")
        @Text(value = FieldRule.NAME, label = "Tên")
        String name,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,
        Boolean active,
        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note,
        @DateValue(value = DateRule.ANY, label = "Ngày bắt đầu")
        LocalDate startDate,
        @DateValue(value = DateRule.ANY, label = "Ngày kết thúc")
        LocalDate endDate,
        Boolean current) implements CatalogInput {
}
