package com.g123.sfems.module.security.user.api;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.api.dto.SetPasswordRequest;
import com.g123.sfems.module.security.user.api.dto.UserPatchRequest;
import com.g123.sfems.module.security.user.api.dto.UserRequest;
import com.g123.sfems.module.security.user.api.dto.UserResponse;
import com.g123.sfems.module.security.user.service.PasswordResetService;
import com.g123.sfems.module.security.user.service.UserService;
import com.g123.sfems.shared.security.Permissions;
import com.g123.sfems.shared.web.ListParams;
import com.g123.sfems.shared.web.ListResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import com.g123.sfems.module.security.token.service.RefreshTokenService;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API tài khoản người dùng {@code /api/users}: danh sách, xem, tạo, sửa, đặt mật khẩu, phiên đăng nhập.
 * Đặt mật khẩu là API riêng vì nó đóng mọi phiên của tài khoản, sửa thông tin thì không.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService service;
    private final PasswordResetService invites;

    public UserController(UserService service, PasswordResetService invites) {
        this.service = service;
        this.invites = invites;
    }

    /** Danh sách có phân trang. Có tham số {@code ids} thì trả đúng các tài khoản đó, không phân trang. */
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.USERS_READ + "')")
    public ResponseEntity<List<UserResponse>> list(@RequestParam MultiValueMap<String, String> query) {
        ListParams params = new ListParams(query);

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            List<UserResponse> rows = service.getMany(ids).stream()
                    .map(UserResponse::from)
                    .toList();
            return ListResponse.of(rows, rows.size());
        }

        Page<User> page = service.list(params);
        return ListResponse.of(page.map(UserResponse::from).getContent(), page.getTotalElements());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.USERS_READ + "')")
    public UserResponse get(@PathVariable Long id) {
        return UserResponse.from(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.USERS_WRITE + "')")
    public ResponseEntity<UserResponse> create(@Valid @RequestBody UserRequest request) {
        User created = service.create(request);
        // Bỏ trống mật khẩu thì gửi thư mời tự đặt mật khẩu. Header X-Invite-Sent-To báo thư gửi tới đâu.
        boolean invite = request.password() == null || request.password().isBlank();
        String sentTo = invite ? invites.invite(created) : null;
        ResponseEntity.BodyBuilder response = ResponseEntity.created(URI.create("/api/users/" + created.getId()));
        if (sentTo != null) {
            response.header("X-Invite-Sent-To", sentTo);
        }
        return response.body(UserResponse.from(created));
    }

    /** Sửa tài khoản. Nhận cả PATCH (giao diện gửi) và PUT. */
    @RequestMapping(value = "/{id}", method = {RequestMethod.PATCH, RequestMethod.PUT})
    @PreAuthorize("hasAuthority('" + Permissions.USERS_WRITE + "')")
    public UserResponse update(@PathVariable Long id, @Valid @RequestBody UserPatchRequest request) {
        return UserResponse.from(service.update(id, request));
    }

    /** Quản trị viên đặt mật khẩu mới và đăng xuất mọi phiên của tài khoản. Không trả lại mật khẩu. */
    @PostMapping("/{id}/password")
    @PreAuthorize("hasAuthority('" + Permissions.USERS_WRITE + "')")
    public UserResponse setPassword(@PathVariable Long id, @Valid @RequestBody SetPasswordRequest request) {
        return UserResponse.from(service.setPassword(id, request.password()));
    }

    /**
     * Đặt lại mật khẩu qua email: mật khẩu cũ hết hiệu lực, mọi phiên bị đăng xuất, người dùng nhận link tự đặt mật khẩu.
     * Trả email đã che bớt. Tài khoản chưa có email thì lỗi 422.
     */
    @PostMapping("/{id}/password-reset-link")
    @PreAuthorize("hasAuthority('" + Permissions.USERS_WRITE + "')")
    public Map<String, String> sendPasswordResetLink(@PathVariable Long id) {
        return Map.of("sentTo", invites.resetByEmail(id));
    }

    /** Phiên đăng nhập đang mở của tài khoản. */
    @GetMapping("/{id}/sessions")
    @PreAuthorize("hasAuthority('" + Permissions.USERS_READ + "')")
    public List<RefreshTokenService.SessionView> sessions(@PathVariable Long id) {
        return service.sessions(id);
    }

    /** Đăng xuất một phiên. Thiết bị đó mất phiên ở lần làm mới token kế tiếp. */
    @DeleteMapping("/{id}/sessions/{sessionId}")
    @PreAuthorize("hasAuthority('" + Permissions.USERS_WRITE + "')")
    public Map<String, Object> endSession(@PathVariable Long id, @PathVariable String sessionId) {
        return Map.of("success", service.endSession(id, sessionId));
    }
}
