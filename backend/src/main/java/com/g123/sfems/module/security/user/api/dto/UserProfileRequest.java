package com.g123.sfems.module.security.user.api.dto;

import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;

/**
 * Thông tin riêng theo loại tài khoản. Ô không thuộc loại đó bị báo lỗi. Ô null là giữ nguyên.
 *
 * @param jobTitle   chức danh, mọi loại
 * @param workPhone  điện thoại cơ quan, tài khoản Sở
 * @param note       ghi chú, tài khoản quản trị
 * @param superAdmin quản trị cấp cao, chỉ quản trị cấp cao đặt được
 * @param allowedIps IP hoặc dải IP được đăng nhập, cách nhau dấu phẩy, chỉ quản trị cấp cao đặt được
 */
public record UserProfileRequest(
        @Text(value = FieldRule.SHORT_TEXT, label = "Chức danh", max = 100, min = 2) String jobTitle,
        @Text(value = FieldRule.PHONE, label = "Điện thoại cơ quan") String workPhone,
        @Text(value = FieldRule.NOTE, label = "Ghi chú") String note,
        Boolean superAdmin,
        @Text(value = FieldRule.LONG_TEXT, label = "IP được đăng nhập", max = 1000) String allowedIps) {
}
