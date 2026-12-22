package com.g123.sfems.module.school.staff;

import com.g123.sfems.shared.security.PasswordPolicy;
import com.g123.sfems.domain.catalog.enums.StaffPosition;
import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserStatus;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.module.security.role.service.RoleService;
import com.g123.sfems.module.security.user.api.dto.RoleRef;
import com.g123.sfems.module.security.user.api.dto.SchoolRef;
import com.g123.sfems.module.security.user.api.dto.UserPatchRequest;
import com.g123.sfems.module.security.user.api.dto.UserRequest;
import com.g123.sfems.module.security.user.service.PasswordResetService;
import com.g123.sfems.module.security.user.service.SchoolUserService;
import com.g123.sfems.module.security.user.service.UserService;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cấp tài khoản đăng nhập cho cán bộ của trường, không cần quyền {@code users:write}.
 * Tài khoản luôn thuộc trường của cán bộ và chỉ nhận vai trò của trường.
 */
@Service
public class StaffAccountService {

    /** Hai vai được cấp ở đây (R3 1.2.3): Cán bộ thiết bị (CSVC), Lãnh đạo trường. */
    static final java.util.Set<String> GRANTABLE_ROLES = java.util.Set.of("SCHOOL_STAFF", "SCHOOL_LEADER");

    private final StaffService staff;
    private final UserService users;
    private final RoleService roles;
    private final SchoolUserService schoolUsers;
    private final PasswordResetService invites;

    public StaffAccountService(StaffService staff, UserService users, RoleService roles,
            SchoolUserService schoolUsers, PasswordResetService invites) {
        this.invites = invites;
        this.staff = staff;
        this.users = users;
        this.roles = roles;
        this.schoolUsers = schoolUsers;
    }

    /** Kết quả cấp hoặc đặt lại. {@code invitedEmail} là email đã che của người nhận thư, null là không gửi thư. */
    public record Issued(Long userId, String username, String role, String temporaryPassword, String invitedEmail) {
    }

    @Transactional
    public Issued create(Long staffId, String requestedUsername, String requestedRole, Long campusId) {
        Staff person = staff.getWritable(staffId);
        if (!Boolean.TRUE.equals(person.getActive())) {
            // Cán bộ đã nghỉ không được cấp tài khoản.
            throw new FieldValidationException("staff",
                    "%s đã nghỉ việc — không cấp tài khoản được. Đặt lại đang làm việc nếu cán bộ quay lại".formatted(person.getName()));
        }
        if (person.getAccount() != null) {
            throw new ConflictException("Cán bộ này đã có tài khoản " + person.getAccount().getUsername());
        }
        String role = requestedRole == null || requestedRole.isBlank() ? defaultRole(person) : requestedRole.trim().toUpperCase(Locale.ROOT);
        if (role == null) {
            throw new FieldValidationException("role", "Vui lòng chọn vai trò");
        }
        // Chỉ nhận hai vai của docs, mã khác báo 422 chứ không 404.
        if (!GRANTABLE_ROLES.contains(role)) {
            throw new FieldValidationException("role", "Vai trò không hợp lệ — chọn Cán bộ thiết bị (CSVC) hoặc Lãnh đạo trường");
        }
        Long roleId = roles.getByCode(role, UserType.SCHOOL).getId();
        String username = requestedUsername == null || requestedUsername.isBlank()
                ? suggestUsername(person)
                : requestedUsername.trim().toLowerCase(Locale.ROOT);
        String email = person.getEmail() != null && !person.getEmail().isBlank()
                ? person.getEmail().trim().toLowerCase(Locale.ROOT)
                : username + PasswordResetService.PLACEHOLDER_DOMAIN;
        String password = temporaryPassword();

        User user = users.create(new UserRequest(
                username, email, person.getName(), password, UserStatus.ACTIVE,
                new SchoolRef(person.getSchool().getId()), null,
                List.of(new RoleRef(roleId)), null));
        // Để trống là cả trường. SchoolUserService kiểm cơ sở có thuộc trường không.
        schoolUsers.assignCampus(user, campusId);
        staff.linkAccount(staffId, user);
        // Cán bộ có email thì gửi thêm thư mời tự đặt mật khẩu.
        return new Issued(user.getId(), user.getUsername(), role, password, invites.invite(user));
    }

    @Transactional
    public Issued resetPassword(Long staffId) {
        User account = accountOf(staffId);
        String password = temporaryPassword();
        User updated = users.setPassword(account.getId(), password);
        // Có email thì gửi thêm liên kết tự đặt mật khẩu.
        return new Issued(account.getId(), account.getUsername(), null, password,
                invites.sendResetLink(updated, "Lãnh đạo trường"));
    }

    /** Khoá (Bị khoá) hoặc mở lại tài khoản của cán bộ. */
    @Transactional
    public void setActive(Long staffId, boolean active) {
        User account = accountOf(staffId);
        users.update(account.getId(), new UserPatchRequest(
                null, null, null, active ? UserStatus.ACTIVE : UserStatus.LOCKED, null, null, null, null));
    }

    private User accountOf(Long staffId) {
        Staff person = staff.getWritable(staffId);
        if (person.getAccount() == null) {
            throw new ConflictException("Cán bộ này chưa có tài khoản");
        }
        // Tài khoản đã được cấp vai trò ngoài trường thì trường không được đặt lại mật khẩu, tránh bị chiếm tài khoản.
        if (!SchoolUserService.onlySchoolRoles(person.getAccount())) {
            throw new ConflictException("Tài khoản này mang vai ngoài trường — liên hệ quản trị viên");
        }
        return person.getAccount();
    }

    /** Vai trò mặc định theo chức vụ, null thì người cấp phải tự chọn. */
    static String defaultRole(Staff person) {
        StaffPosition position = person.getPosition();
        if (position == StaffPosition.HIEU_TRUONG || position == StaffPosition.PHO_HIEU_TRUONG) {
            return "SCHOOL_LEADER";
        }
        return position == StaffPosition.CAN_BO_THIET_BI ? "SCHOOL_STAFF" : null;
    }

    /** Gợi ý tên đăng nhập từ mã trường và mã cán bộ, ví dụ "thcsbinhanq2.gv01". Trùng thì thêm số. */
    private String suggestUsername(Staff person) {
        String base = (slug(person.getSchool().getCode()) + "." + slug(person.getCode())).replaceAll("(?:^\\.)|(?:\\.$)", "");
        if (base.length() < 3) {
            base = "canbo." + base;
        }
        String candidate = base;
        for (int i = 2; users.findForAuthentication(candidate).isPresent(); i++) {
            candidate = base + i;
        }
        return candidate;
    }

    private static String slug(String raw) {
        String plain = Normalizer.normalize(raw == null ? "" : raw, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D');
        return plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "");
    }

    private static String temporaryPassword() {
        return PasswordPolicy.temporary();
    }
}
