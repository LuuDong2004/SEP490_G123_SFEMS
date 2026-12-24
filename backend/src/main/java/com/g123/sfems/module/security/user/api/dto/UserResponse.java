package com.g123.sfems.module.security.user.api.dto;

import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.ManagingBodyType;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.user.AgencyUser;
import com.g123.sfems.domain.security.user.SchoolUser;
import com.g123.sfems.domain.security.user.SystemUser;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserPosition;
import com.g123.sfems.domain.security.user.UserStatus;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/** Tài khoản trả về giao diện. Không có ô mật khẩu nào, kể cả bản băm. */
public record UserResponse(
        Long id,
        String username,
        String email,
        String fullName,
        /** Loại tài khoản, không đổi sau khi tạo. */
        UserType userType,
        UserStatus status,
        List<RoleSummary> roles,
        /** Rỗng nếu tài khoản không thuộc trường nào. */
        SchoolSummary school,
        /** Cơ sở của tài khoản trường. Rỗng là cả trường. */
        CampusSummary campus,
        ManagingBodySummary managingBody,
        /** Thông tin riêng theo loại tài khoản. */
        Profile profile,
        Instant createdAt,
        Instant updatedAt,
        Instant lastLoginAt) {

    /** Vai rút gọn, không kèm danh sách quyền. */
    public record RoleSummary(Long id, String code, String name) {

        static RoleSummary from(Role role) {
            return new RoleSummary(role.getId(), role.getCode(), role.getName());
        }
    }

    /** Cơ quan quản lý rút gọn, kèm loại để màn hình hiện nhãn mà không gọi thêm API. */
    public record ManagingBodySummary(Long id, String code, String name, ManagingBodyType type) {

        static ManagingBodySummary from(DepartmentOfEducation body) {
            return new ManagingBodySummary(
                    body.getId(), body.getCode(), body.getName(), body.getType());
        }
    }

    /** Cơ sở của tài khoản trường, cho nhãn "Phạm vi". */
    public record CampusSummary(Long id, String name, boolean primary) {

        static CampusSummary of(User user) {
            if (!(user instanceof SchoolUser s) || s.getCampus() == null) {
                return null;
            }
            return new CampusSummary(s.getCampus().getId(), s.getCampus().getName(),
                    Boolean.TRUE.equals(s.getCampus().getPrimaryCampus()));
        }
    }

    /** Trường rút gọn. */
    public record SchoolSummary(Long id, String code, String name) {

        static SchoolSummary from(School school) {
            return new SchoolSummary(school.getId(), school.getCode(), school.getName());
        }
    }

    /**
     * Thông tin riêng theo loại tài khoản, ô không thuộc loại để null.
     * {@code position} suy từ vai (LEADER hoặc STAFF), chỉ đọc. {@code allowedIps} chỉ có ở tài khoản quản trị.
     */
    public record Profile(UserPosition position, String jobTitle, String workPhone, String note, Boolean superAdmin,
            String allowedIps) {

        static Profile from(User user) {
            return switch (user) {
                case SystemUser a -> new Profile(null, a.getJobTitle(), null, a.getNote(), a.isSuperAdmin(),
                        a.getAllowedIps());
                case AgencyUser a -> new Profile(a.getPosition(), a.getJobTitle(), a.getWorkPhone(), null, null, null);
                case SchoolUser s -> new Profile(s.getPosition(), s.getJobTitle(), null, null, null, null);
                default -> null;
            };
        }
    }

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getUserType(),
                user.getStatus(),
                user.getRoles().stream()
                        // Sắp theo mã vai để thứ tự nhãn không đổi giữa các lần tải.
                        .sorted(Comparator.comparing(Role::getCode))
                        .map(RoleSummary::from)
                        .toList(),
                user.schoolOrNull() == null ? null : SchoolSummary.from(user.schoolOrNull()),
                CampusSummary.of(user),
                user.managingBodyOrNull() == null
                        ? null
                        : ManagingBodySummary.from(user.managingBodyOrNull()),
                Profile.from(user),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getLastLoginAt());
    }
}
