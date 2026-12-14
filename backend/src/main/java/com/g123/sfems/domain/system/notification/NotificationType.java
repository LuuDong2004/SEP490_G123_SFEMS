package com.g123.sfems.domain.system.notification;

import com.g123.sfems.domain.security.user.UserType;
import java.util.EnumSet;
import java.util.Set;

/**
 * Loại thông báo, quyết định có gửi email không. Quản trị viên bật / tắt từng loại ({@code notification_type_settings}),
 * người dùng bật / tắt email cho mình ({@code notification_preferences}).
 * Thêm loại mới thì thêm hằng ở đây và một dòng {@code notification_type_settings} bằng changelog.
 */
public enum NotificationType {
    /** Phiếu (đề xuất, kế hoạch, ghi tăng, kiểm kê) tới lượt người nhận duyệt. */
    VOUCHER_PENDING("Phiếu chờ duyệt", true, true, EnumSet.of(UserType.SCHOOL, UserType.SO)),
    /** Phiếu của người nhận được duyệt, bị trả lại hoặc bị từ chối. */
    VOUCHER_RESULT("Kết quả duyệt phiếu", true, true, EnumSet.of(UserType.SCHOOL, UserType.SO)),
    /** Sở phát động đợt kiểm kê. */
    INVENTORY_CAMPAIGN("Đợt kiểm kê", true, true, EnumSet.of(UserType.SCHOOL)),
    /**
     * Năm học mới thành hiện hành, trường xác nhận đã khai dữ liệu đầu năm, điều chỉnh chuẩn tối thiểu hết hiệu lực.
     */
    YEAR_PROFILE("Hồ sơ năm học, chuẩn tối thiểu", true, true, EnumSet.of(UserType.SCHOOL, UserType.SO)),
    /** Cảnh báo vận hành, ví dụ gửi thư lỗi. Không tắt được trên hệ thống. */
    SYSTEM_ALERT("Cảnh báo vận hành", true, false, EnumSet.of(UserType.SYSTEM)),
    /** Quản trị viên gửi tay, không tắt được trên hệ thống. */
    ADMIN_MESSAGE("Thông báo của quản trị", false, false, EnumSet.allOf(UserType.class));

    private final String label;
    private final boolean emailByDefault;
    private final boolean inAppOptional;
    private final Set<UserType> audience;

    NotificationType(String label, boolean emailByDefault, boolean inAppOptional, Set<UserType> audience) {
        this.label = label;
        this.emailByDefault = emailByDefault;
        this.inAppOptional = inAppOptional;
        this.audience = audience;
    }

    public String label() {
        return label;
    }

    /** Có gửi email theo mặc định khi quản trị viên chưa đổi. */
    public boolean emailByDefault() {
        return emailByDefault;
    }

    /** Quản trị viên có được tắt thông báo trên hệ thống của loại này không. */
    public boolean inAppOptional() {
        return inAppOptional;
    }

    /** Loại tài khoản này có nhận loại thông báo này không. */
    public boolean reaches(UserType type) {
        return audience.contains(type);
    }
}
