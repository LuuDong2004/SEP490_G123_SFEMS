package com.g123.sfems.module.security.user.service;

import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.shared.security.PasswordPolicy;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.user.AgencyUser;
import com.g123.sfems.domain.security.user.SchoolUser;
import com.g123.sfems.domain.security.user.SystemUser;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.shared.security.AdminIps;
import com.g123.sfems.domain.security.user.UserStatus;
import com.g123.sfems.module.organization.departmentofeducation.service.DepartmentOfEducationService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.security.role.service.RoleService;
import com.g123.sfems.module.security.token.service.RefreshTokenService;
import com.g123.sfems.module.security.user.api.dto.ManagingBodyRef;
import com.g123.sfems.module.security.user.api.dto.SchoolRef;
import com.g123.sfems.module.security.user.api.dto.RoleRef;
import com.g123.sfems.module.security.user.api.dto.UserPatchRequest;
import com.g123.sfems.module.security.user.api.dto.UserProfileRequest;
import com.g123.sfems.module.security.user.api.dto.UserRequest;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.module.security.user.repo.UserSpecifications;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.AuthoritiesChanged;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.web.ListParams;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tài khoản người dùng: tạo, sửa, khoá, xoá, gán vai trò, đặt mật khẩu, xem phiên đăng nhập. */
@Service
@Transactional(readOnly = true)
public class UserService {

    /** Vai quản trị. Luôn phải còn ít nhất một tài khoản đang hoạt động giữ vai này, nếu không sẽ không ai cấp lại quyền được. */
    private static final String ADMIN_ROLE_CODE = "ADMIN";

    /** Cột được sắp xếp ở danh sách. Cột khác bị bỏ qua. */
    private static final Set<String> SORTABLE =
            Set.of("id", "username", "email", "fullName", "status", "createdAt", "lastLoginAt");

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final UserRepository repository;

    // Vai, trường, cơ quan đọc qua service của phân hệ đó để id không tồn tại trả 404 giống API của phân hệ.
    private final RoleService roleService;
    private final SchoolService schoolService;
    private final DepartmentOfEducationService managingBodyService;


    // Khoá tài khoản hoặc đặt lại mật khẩu thì đóng ngay các phiên đang mở.
    private final RefreshTokenService refreshTokenService;
    /** Sai mật khẩu hiện tại khi đổi mật khẩu cũng đếm như đăng nhập sai. */
    private final LoginGuard loginGuard;

    private final PasswordEncoder passwordEncoder;

    // Báo bộ nhớ đệm quyền khi quyền của một tài khoản đổi. Dùng sự kiện vì bộ nhớ đệm cũng gọi service này.
    private final ApplicationEventPublisher events;

    public UserService(UserRepository repository,
                       RoleService roleService,
                       SchoolService schoolService,
                       DepartmentOfEducationService managingBodyService,
                       RefreshTokenService refreshTokenService,
                       PasswordEncoder passwordEncoder,
                       ApplicationEventPublisher events,
                       LoginGuard loginGuard) {
        this.loginGuard = loginGuard;
        this.repository = repository;
        this.roleService = roleService;
        this.schoolService = schoolService;
        this.managingBodyService = managingBodyService;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
    }

    public Page<User> list(ListParams params) {
        return repository.findAll(
                UserSpecifications.from(params),
                params.pageable(SORTABLE, DEFAULT_SORT));
    }

    /** Tài khoản của một trường, cho màn "Tài khoản của trường". */
    public Page<User> listInSchool(ListParams params, Long schoolId) {
        return listInSchool(params, schoolId, null);
    }

    /** Tài khoản của một trường. {@code campusId} khác null thì chỉ lấy tài khoản của cơ sở đó. */
    public Page<User> listInSchool(ListParams params, Long schoolId, Long campusId) {
        return repository.findAll(
                UserSpecifications.from(params)
                        .and((root, query, cb) -> cb.equal(cb.treat(root, SchoolUser.class).get("school").get("id"),
                                schoolId))
                        .and((root, query, cb) -> campusId == null ? null
                                : cb.equal(cb.treat(root, SchoolUser.class).get("campus").get("id"), campusId)),
                params.pageable(SORTABLE, DEFAULT_SORT));
    }

    public User get(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    /** Thông tin bộ nhớ đệm quyền cần về một tài khoản, đọc bằng ba truy vấn hẹp. Rỗng nếu không có tài khoản. */
    public Optional<AuthorityFacts> authorityFacts(long id) {
        List<Object[]> header = repository.authorityHeader(id);
        if (header.isEmpty()) {
            return Optional.empty();
        }
        Object[] h = header.get(0);
        Set<Long> roleIds = new TreeSet<>();
        Set<String> roleCodes = new TreeSet<>();
        for (Object[] role : repository.authorityRoles(id)) {
            roleIds.add(((Number) role[0]).longValue());
            roleCodes.add((String) role[1]);
        }
        Set<String> permissions = new TreeSet<>(repository.authorityPermissionCodes(id));
        if (h.length > 6 && h[6] == OrgStatus.INACTIVE) {
            // Trường đã ngưng hoạt động thì tài khoản của trường chỉ còn xem và xuất.
            permissions.removeIf(code -> !code.endsWith(":read") && !code.endsWith(":export"));
        }
        return Optional.of(new AuthorityFacts(
                h[0] == UserStatus.ACTIVE, roleCodes, roleIds, permissions,
                h[1] == null ? null : ((Number) h[1]).longValue(),
                h[2] == null ? null : ((Number) h[2]).longValue(),
                (Instant) h[3],
                Boolean.TRUE.equals(h[4]),
                h[5] == null ? null : ((Number) h[5]).longValue()));
    }

    /** Thông tin quyền của một tài khoản. Các tập đã sắp xếp. */
    public record AuthorityFacts(boolean canSignIn, Set<String> roleCodes, Set<Long> roleIds,
                                 Set<String> permissionCodes, Long schoolId, Long managingBodyId,
                                 Instant passwordChangedAt,
                                 /* Đã bật mã xác thực qua email. */
                                 boolean secondFactor,
                                 /* Cơ sở của tài khoản trường. null là cả trường. */
                                 Long campusId) {
    }

    public List<User> getMany(List<Long> ids) {
        return repository.findAllById(ids);
    }

    /** Tìm tài khoản theo tên đăng nhập hoặc email gõ ở màn đăng nhập. */
    public Optional<User> findForAuthentication(String identifier) {
        return repository.findByUsernameOrEmail(identifier.trim());
    }

    /** Tên đăng nhập tài khoản trường có dạng {@code <mã trường>.<tên>}. Đã có tiền tố thì giữ nguyên. */
    static String schoolLogin(School school, String username) {
        if (school == null || school.getCode() == null) {
            return username;
        }
        String prefix = java.text.Normalizer.normalize(school.getCode(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]", "");
        return prefix.isEmpty() || username.toLowerCase(java.util.Locale.ROOT).startsWith(prefix + ".")
                ? username : prefix + "." + username;
    }

    @Transactional
    public User create(UserRequest request) {
        School school = resolveSchool(request.school(), null);
        String username = requireUsernameFits(schoolLogin(school, request.username().trim()));
        String email = FieldRule.EMAIL.normalize(request.email().trim());

        requireUsernameAvailable(username, null);
        requireEmailAvailable(email, null);
        Set<Role> roles = resolveRoles(request.roles());
        // Bỏ trống mật khẩu là mời qua email: đặt mật khẩu ngẫu nhiên, người dùng tự đặt lại qua link trong thư.
        boolean invited = request.password() == null || request.password().isBlank();
        String password = invited ? PasswordPolicy.temporary() : request.password();
        if (!invited) {
            PasswordPolicy.check("password", password, username, privileged(roles));
        }

        DepartmentOfEducation managingBody = resolveManagingBody(request.managingBody(), null);
        if (school != null && managingBody != null) {
            throw new FieldValidationException("managingBody", "Tài khoản trường không gắn cơ quan quản lý");
        }
        // Loại tài khoản theo đơn vị: trường → SCHOOL, Sở → SO, UBND → UBND, không có đơn vị → SYSTEM.
        UserType type = UserType.of(school, managingBody);
        requireRolesFitType(type, roles);
        if (type == UserType.SYSTEM) {
            requireSuperAdminCaller();
        }
        User user = User.create(
                type,
                username,
                email,
                passwordEncoder.encode(password),
                request.fullName().trim(),
                request.status() == null ? UserStatus.ACTIVE : request.status(),
                school,
                managingBody);
        user.setRoles(roles);
        applyProfile(user, request.profile());

        return repository.save(user);
    }

    @Transactional
    public User update(Long id, UserPatchRequest request) {
        User user = get(id);
        requireMayManage(user);

        if (request.username() != null) {
            // Tài khoản trường luôn giữ tiền tố mã trường, kể cả khi người sửa gõ tên không có tiền tố.
            String username = requireUsernameFits(schoolLogin(user.schoolOrNull(), request.username().trim()));
            requireUsernameAvailable(username, user.getId());
            user.setUsername(username);
        }
        if (request.email() != null) {
            String email = FieldRule.EMAIL.normalize(request.email().trim());
            if (email.isEmpty()) {
                throw new FieldValidationException("email", "Vui lòng nhập email");
            }
            requireEmailAvailable(email, user.getId());
            user.setEmail(email);
        }
        if (request.fullName() != null) {
            user.setFullName(request.fullName().trim());
        }

        // Đơn vị công tác không đổi sau khi tạo. Gửi lại đúng đơn vị đang có thì được, đổi đơn vị thì tạo tài khoản mới.
        requireSameUnit("school", request.school() == null ? null : request.school().id(), request.school() != null,
                user.schoolOrNull() == null ? null : user.schoolOrNull().getId());
        requireSameUnit("managingBody", request.managingBody() == null ? null : request.managingBody().id(),
                request.managingBody() != null,
                user.managingBodyOrNull() == null ? null : user.managingBodyOrNull().getId());
        applyProfile(user, request.profile());

        // Kiểm theo vai và trạng thái sau khi sửa: không để mất quản trị viên cuối cùng.
        Set<Role> roles = request.roles() == null ? user.getRoles() : resolveRoles(request.roles());
        UserStatus status = request.status() == null ? user.getStatus() : request.status();
        requireAdminSurvives(user, roles, status);

        if (request.roles() != null) {
            requireRolesFitType(user.getUserType(), roles);
            user.setRoles(roles);
        }

        boolean wasActive = user.canSignIn();
        user.setStatus(status);
        User saved = repository.save(user);

        // Vừa bị khoá thì thu hồi luôn refresh token đang giữ.
        if (wasActive && !saved.canSignIn()) {
            refreshTokenService.revokeAllFor(saved, Instant.now());
        }

        // Chỉ báo bộ nhớ đệm quyền khi vai hoặc trạng thái đổi. Sửa họ tên, email không ảnh hưởng quyền.
        if (request.roles() != null || request.status() != null) {
            events.publishEvent(new AuthoritiesChanged.ForUser(saved.getId()));
        }
        return saved;
    }

    /** Quản trị viên đặt mật khẩu cho tài khoản khác. Đóng mọi phiên đang mở vì thường làm việc này khi tài khoản bị lộ. */
    @Transactional
    public User setPassword(Long id, String rawPassword) {
        User user = get(id);
        requireMayManage(user);
        PasswordPolicy.check("password", rawPassword, user.getUsername(), privileged(user.getRoles()));
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        User saved = repository.save(user);
        refreshTokenService.revokeAllFor(saved, Instant.now());
        return saved;
    }

    /** Kiểm mật khẩu của tài khoản, dùng để xác nhận lại trước việc nguy hiểm như khôi phục sao lưu. */
    @Transactional(readOnly = true)
    public boolean passwordMatches(Long id, String rawPassword) {
        return rawPassword != null && passwordEncoder.matches(PasswordPolicy.strip(rawPassword), get(id).getPasswordHash());
    }

    static final String WRONG_CURRENT_PASSWORD = "Mật khẩu hiện tại không đúng";

    /**
     * Người dùng tự đổi mật khẩu. Bắt nhập đúng mật khẩu hiện tại để người cầm phiên đang mở không đổi được.
     *
     * @param ip IP của máy đang đổi, để lần sai đếm chung với đăng nhập sai từ cùng máy
     */
    @Transactional
    public User changeOwnPassword(Long id, String currentPassword, String newPassword, String ip) {
        User user = get(id);
        // Sai mật khẩu hiện tại đếm chung với đăng nhập sai (theo IP và cả tài khoản), lỗi báo vào ô Mật khẩu hiện tại.
        try {
            loginGuard.requireNotLocked(user, ip, Instant.now());
            if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
                loginGuard.recordFailure(user.getId(), ip, WRONG_CURRENT_PASSWORD);
            }
        } catch (BadCredentialsException e) {
            throw new FieldValidationException("currentPassword", e.getMessage());
        }
        loginGuard.recordSuccess(user, ip);
        // Mật khẩu mới trùng mật khẩu cũ thì coi như không đổi.
        if (newPassword != null && passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new FieldValidationException("newPassword", "Mật khẩu mới phải khác mật khẩu hiện tại");
        }
        PasswordPolicy.check("newPassword", newPassword, user.getUsername(), privileged(user.getRoles()));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        User saved = repository.save(user);
        // Đóng mọi phiên. Controller trả cặp token mới cho phiên đang đổi nên người dùng không bị đăng xuất.
        refreshTokenService.revokeAllFor(saved, Instant.now());
        return saved;
    }

    /** Ghi thời điểm đăng nhập thành công. */
    @Transactional
    public void recordLogin(User user, Instant when) {
        user.setLastLoginAt(when);
        repository.save(user);
    }

    @Transactional
    public User delete(Long id) {
        User user = get(id);
        requireMayManage(user);

        // Không cho xoá chính tài khoản đang đăng nhập vì không khôi phục được. Cần thì khoá tài khoản.
        if (CurrentUser.id().filter(user.getId()::equals).isPresent()) {
            throw new ConflictException("Không xoá được chính tài khoản bạn đang đăng nhập");
        }
        requireAdminSurvives(user, Set.of(), UserStatus.INACTIVE);

        repository.delete(user);
        // Báo bộ nhớ đệm quyền ngay để token của tài khoản vừa xoá hết dùng được luôn.
        events.publishEvent(new AuthoritiesChanged.ForUser(user.getId()));

        // Trả lại dòng vừa xoá vì giao diện đọc nội dung phản hồi của lệnh DELETE.
        return user;
    }

    private static boolean privileged(Set<Role> roles) {
        return PasswordPolicy.privileged(roles.stream().map(Role::getCode).toList());
    }

    private Set<Role> resolveRoles(List<RoleRef> refs) {
        List<Long> ids = refs.stream().map(RoleRef::id).toList();
        return new LinkedHashSet<>(roleService.resolveAll(ids));
    }

    /** Đơn vị gửi lên phải trùng đơn vị đang có. */
    private static void requireSameUnit(String field, Long requested, boolean present, Long current) {
        if (present && !Objects.equals(requested, current)) {
            throw new FieldValidationException(field,
                    "Không đổi được đơn vị công tác của tài khoản — tạo tài khoản mới");
        }
    }

    /**
     * Ghi thông tin riêng theo loại tài khoản. Ô không thuộc loại đó bị từ chối.
     * Quyền quản trị cấp cao và IP được đăng nhập chỉ quản trị cấp cao đổi được.
     */
    private void applyProfile(User user, UserProfileRequest profile) {
        if (profile == null) {
            return;
        }
        switch (user) {
            case SystemUser admin -> {
                rejectField("workPhone", profile.workPhone());
                // Form thường gửi lại nguyên giá trị cũ. Chỉ khi giá trị đổi thật mới cần quản trị cấp cao.
                String ips = profile.allowedIps() == null ? null : checkAllowedIps(AdminIps.normalize(profile.allowedIps()));
                boolean superChanges = profile.superAdmin() != null && profile.superAdmin() != admin.isSuperAdmin();
                boolean ipsChange = profile.allowedIps() != null && !Objects.equals(ips, admin.getAllowedIps());
                if (superChanges || ipsChange) {
                    requireSuperAdminCaller();
                }
                if (superChanges) {
                    if (admin.isSuperAdmin() && !profile.superAdmin() && admin.getId() != null
                            && repository.countActiveSuperAdmins() <= 1) {
                        throw new ConflictException("Phải còn ít nhất một quản trị cấp cao đang hoạt động");
                    }
                    admin.setSuperAdmin(profile.superAdmin());
                }
                if (ipsChange) {
                    admin.setAllowedIps(ips);
                }
                if (profile.jobTitle() != null) {
                    admin.setJobTitle(blankToNull(profile.jobTitle()));
                }
                if (profile.note() != null) {
                    admin.setNote(blankToNull(profile.note()));
                }
            }
            case AgencyUser agency -> {
                rejectAdminFields(profile);
                rejectField("note", profile.note());
                if (profile.jobTitle() != null) {
                    agency.setJobTitle(blankToNull(profile.jobTitle()));
                }
                if (profile.workPhone() != null) {
                    agency.setWorkPhone(blankToNull(FieldRule.PHONE.normalize(profile.workPhone())));
                }
            }
            case SchoolUser member -> {
                rejectAdminFields(profile);
                rejectField("note", profile.note());
                rejectField("workPhone", profile.workPhone());
                if (profile.jobTitle() != null) {
                    member.setJobTitle(blankToNull(profile.jobTitle()));
                }
            }
            default -> throw new IllegalStateException("Loại tài khoản chưa xử lý: " + user.getUserType());
        }
    }

    /** Số mục tối đa và độ dài cột {@code user_systems.allowed_ips}. */
    private static final int MAX_ALLOWED_IPS = 50;
    private static final int ALLOWED_IPS_COLUMN = 1000;

    /**
     * Kiểm danh sách IP được đăng nhập (đã chuẩn hoá): bỏ mục trùng, tối đa 50 mục,
     * dải không quá rộng (IPv4 từ /8, IPv6 từ /16), tổng độ dài vừa cột.
     */
    static String checkAllowedIps(String normalized) {
        if (normalized == null) {
            return null;
        }
        LinkedHashSet<String> items = new LinkedHashSet<>(List.of(normalized.split(", ")));
        if (items.size() > MAX_ALLOWED_IPS) {
            throw new FieldValidationException("profile.allowedIps", "Tối đa " + MAX_ALLOWED_IPS + " IP / dải IP");
        }
        for (String item : items) {
            int slash = item.indexOf('/');
            if (slash < 0) {
                continue;
            }
            int prefix = Integer.parseInt(item.substring(slash + 1));
            int floor = item.contains(":") ? 16 : 8;
            if (prefix < floor) {
                throw new FieldValidationException("profile.allowedIps",
                        "Dải IP quá rộng: " + item + " (tối thiểu /" + floor + ")");
            }
        }
        String joined = String.join(", ", items);
        if (joined.length() > ALLOWED_IPS_COLUMN) {
            throw new FieldValidationException("profile.allowedIps",
                    "IP được đăng nhập tối đa " + ALLOWED_IPS_COLUMN + " ký tự");
        }
        return joined;
    }

    private static void rejectAdminFields(UserProfileRequest profile) {
        rejectField("superAdmin", profile.superAdmin());
        rejectField("allowedIps", profile.allowedIps());
    }

    private static void rejectField(String field, Object value) {
        if (value != null) {
            throw new FieldValidationException("profile." + field, "Ô này không dùng cho loại tài khoản này");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Tài khoản quản trị của người khác chỉ quản trị cấp cao được sửa, đặt mật khẩu, xoá. Tự sửa mình thì được. */
    private void requireMayManage(User target) {
        if (target instanceof SystemUser && CurrentUser.id().filter(target.getId()::equals).isEmpty()) {
            requireSuperAdminCaller();
        }
    }

    /** Người đang gọi phải là quản trị cấp cao. Không có người gọi (job, seed) thì cho qua. */
    private void requireSuperAdminCaller() {
        Optional<Long> caller = CurrentUser.id();
        if (caller.isEmpty()) {
            return;
        }
        boolean superAdmin = repository.findById(caller.get())
                .filter(SystemUser.class::isInstance)
                .map(u -> ((SystemUser) u).isSuperAdmin())
                .orElse(false);
        if (!superAdmin) {
            throw new ConflictException("Chỉ quản trị cấp cao được đặt quyền quản trị cấp cao và IP được đăng nhập");
        }
    }

    /** Vai phải cùng loại với tài khoản, ví dụ ADMIN chỉ gán cho tài khoản quản trị, SO_LEADER chỉ cho tài khoản Sở. */
    private static void requireRolesFitType(UserType type, Set<Role> roles) {
        for (Role role : roles) {
            if (role.getRoleType() != type) {
                throw new FieldValidationException("roles",
                        "Vai \"" + role.getName() + "\" không dùng cho tài khoản " + type.label().toLowerCase());
            }
        }
    }

    /** Trường theo request. Không gửi thì giữ trường hiện tại, gửi {@code {"id": null}} là bỏ trường. */
    private School resolveSchool(SchoolRef ref, School current) {
        if (ref == null) {
            return current;
        }
        return ref.id() == null ? null : schoolService.get(ref.id());
    }

    /** Cơ quan quản lý theo request, xử lý như {@link #resolveSchool}. */
    private DepartmentOfEducation resolveManagingBody(ManagingBodyRef ref, DepartmentOfEducation current) {
        if (ref == null) {
            return current;
        }
        return ref.id() == null ? null : managingBodyService.get(ref.id());
    }

    /** Chặn thay đổi làm hệ thống không còn quản trị viên đang hoạt động. {@code roles}, {@code status} là giá trị sau khi sửa. */
    private void requireAdminSurvives(User user, Set<Role> roles, UserStatus status) {
        boolean wasAdmin = user.roleCodes().contains(ADMIN_ROLE_CODE) && user.canSignIn();
        boolean staysAdmin = roles.stream().anyMatch(role -> ADMIN_ROLE_CODE.equals(role.getCode()))
                && status == UserStatus.ACTIVE;

        if (wasAdmin && !staysAdmin && repository.countActiveWithRole(ADMIN_ROLE_CODE) <= 1) {
            throw new ConflictException(
                    "Đây là quản trị viên đang hoạt động cuối cùng — cấp quyền quản trị cho một tài khoản khác trước");
        }
    }

    /** Tên đăng nhập kể cả tiền tố mã trường tối đa 100 ký tự (độ dài cột {@code users.username}). */
    private static String requireUsernameFits(String username) {
        if (username.length() > 100) {
            throw new FieldValidationException("username",
                    "Tên đăng nhập (kể cả tiền tố mã trường) tối đa 100 ký tự");
        }
        return username;
    }

    // Báo lỗi trùng vào đúng ô để form hiện ngay dưới ô đó.
    private void requireUsernameAvailable(String username, Long selfId) {
        repository.findByUsernameIgnoreCase(username).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                throw new FieldValidationException("username", "Tên đăng nhập %s đã có người dùng".formatted(username));
            }
        });
    }

    private void requireEmailAvailable(String email, Long selfId) {
        repository.findByEmailIgnoreCase(email).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                throw new FieldValidationException("email", "Email %s đã được dùng cho một tài khoản khác".formatted(email));
            }
        });
    }

    /** Các phiên đăng nhập đang mở của một tài khoản — quản trị viên xem. */
    @Transactional(readOnly = true)
    public List<RefreshTokenService.SessionView> sessions(Long id) {
        return refreshTokenService.sessions(get(id).getId(), Instant.now());
    }

    /** Quản trị viên đăng xuất một phiên của tài khoản. */
    @Transactional
    public boolean endSession(Long id, String sessionId) {
        return refreshTokenService.revokeSession(get(id).getId(), sessionId, Instant.now());
    }
}
