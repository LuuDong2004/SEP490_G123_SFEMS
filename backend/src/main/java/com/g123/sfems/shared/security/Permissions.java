package com.g123.sfems.shared.security;

/**
 * Các mã quyền dạng {@code resource:action}, dùng trong {@code @PreAuthorize}. Nửa đầu phải trùng tên resource trong
 * {@code routes.tsx}, vì frontend tự ghép mã quyền từ tên resource.
 * Ba hành động: {@code read} (danh sách, xem), {@code write} (tạo, sửa), {@code delete}.
 */
public final class Permissions {

    public static final String USERS_READ = "users:read";
    public static final String USERS_WRITE = "users:write";

    public static final String ROLES_READ = "roles:read";
    public static final String ROLES_WRITE = "roles:write";
    public static final String ROLES_DELETE = "roles:delete";

    public static final String PERMISSIONS_READ = "permissions:read";

    /** Cơ quan quản lý và các trường trực thuộc. */
    public static final String DEPARTMENTS_OF_EDUCATION_READ = "departments_of_education:read";
    public static final String DEPARTMENTS_OF_EDUCATION_WRITE = "departments_of_education:write";
    public static final String DEPARTMENTS_OF_EDUCATION_DELETE = "departments_of_education:delete";

    public static final String SCHOOLS_READ = "schools:read";
    public static final String SCHOOLS_WRITE = "schools:write";
    /** Trường tự sửa hồ sơ của mình (ảnh, địa chỉ, mã định danh Bộ). */
    public static final String SCHOOL_PROFILE_WRITE = "school_profile:write";

    /** Cấp học. */
    public static final String EDUCATION_LEVELS_READ = "education_levels:read";
    public static final String EDUCATION_LEVELS_WRITE = "education_levels:write";

    // Chỉ cấp cho quản trị viên, vì sửa phạm vi dữ liệu là sửa mô hình phân quyền.
    public static final String ROW_LEVEL_POLICIES_READ = "row_level_policies:read";
    public static final String ROW_LEVEL_POLICIES_WRITE = "row_level_policies:write";
    public static final String ROW_LEVEL_POLICIES_DELETE = "row_level_policies:delete";

    // Cấp cho mọi vai trò, chỉ dùng cho thông báo của chính mình. Không có notifications:write vì không ai sửa thông báo,
    // gửi thông báo cho người khác cần USERS_WRITE.
    public static final String NOTIFICATIONS_READ = "notifications:read";
    public static final String NOTIFICATIONS_DELETE = "notifications:delete";
    public static final String NOTIFICATION_SETTINGS_READ = "notification_type_settings:read";
    public static final String NOTIFICATION_SETTINGS_WRITE = "notification_type_settings:write";

    public static final String MAIL_CONFIG_READ  = "mail_config:read";
    public static final String MAIL_CONFIG_WRITE = "mail_config:write";

    private Permissions() {
    }
}
