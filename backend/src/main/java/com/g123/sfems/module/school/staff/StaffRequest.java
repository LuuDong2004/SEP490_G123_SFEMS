package com.g123.sfems.module.school.staff;

import com.g123.sfems.domain.catalog.enums.StaffPosition;
import com.g123.sfems.domain.school.staff.StaffType;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.school.base.SchoolOwnedInput;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Payload tạo cán bộ. {@code school} vắng = trường của tài khoản đang đăng nhập. */
public record StaffRequest(
        // Để trống (hoặc vắng) là để máy chủ cấp theo quy tắc mã; danh mục không có quy tắc thì báo thiếu.
        @Text(value = FieldRule.CODE, label = "Mã cán bộ", max = 20)
        String code,
        @NotBlank(message = "Vui lòng nhập họ tên")
        @Size(min = 2, message = "Họ tên tối thiểu 2 ký tự")
        @Text(value = FieldRule.PERSON_NAME, label = "Họ tên", max = 50)
        String name,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,
        Boolean active,
        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note,
        IdRef school,
        @NotNull(message = "Vui lòng chọn loại")
        StaffType staffType,
        @NotNull(message = "Vui lòng chọn chức vụ")
        StaffPosition position,
        @Text(value = FieldRule.SHORT_TEXT, label = "Phòng ban")
        String department,
        @Text(value = FieldRule.PHONE, label = "Số điện thoại")
        String phone,
        @Text(value = FieldRule.EMAIL, label = "Email")
        String email,
        List<IdRef> subjects,
        IdRef mainSubject,
        // Cơ sở làm việc — trống = cơ sở chính (271).
        IdRef campus) implements SchoolOwnedInput {
}
