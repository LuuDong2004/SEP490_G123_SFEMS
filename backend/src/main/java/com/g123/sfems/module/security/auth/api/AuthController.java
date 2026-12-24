package com.g123.sfems.module.security.auth.api;

import com.g123.sfems.module.security.auth.api.dto.AuthoritiesResponse;
import com.g123.sfems.module.security.auth.api.dto.ChangePasswordRequest;
import com.g123.sfems.module.security.auth.api.dto.CurrentUserResponse;
import com.g123.sfems.module.security.auth.api.dto.LoginRequest;
import com.g123.sfems.module.security.auth.api.dto.RefreshRequest;
import com.g123.sfems.module.security.auth.api.dto.TokenResponse;
import com.g123.sfems.module.security.auth.service.AuthService;
import com.g123.sfems.module.security.token.service.RefreshTokenService.Client;
import com.g123.sfems.module.security.user.service.PasswordResetService;
import com.g123.sfems.shared.security.PasswordPolicy;
import com.g123.sfems.shared.security.ActivityActor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API phiên đăng nhập {@code /api/auth}: đăng nhập, làm mới token, đăng xuất, quên mật khẩu, thông tin và quyền của mình.
 * Đăng nhập, làm mới, đăng xuất và quên / đặt lại mật khẩu không cần token. Các API còn lại chỉ cần đã đăng nhập,
 * không cần mã quyền.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;
    private final PasswordResetService passwordReset;

    public AuthController(AuthService service, PasswordResetService passwordReset) {
        this.service = service;
        this.passwordReset = passwordReset;
    }

    public record ForgotPasswordRequest(
            @Size(max = 254, message = "Tên đăng nhập hoặc email tối đa 254 ký tự")
            String login) {
    }

    public record ResetPasswordRequest(
            @Size(max = 512, message = "Mã đặt lại mật khẩu không hợp lệ")
            String token,

            @Size(max = 128, message = "Mật khẩu tối đa 128 ký tự")
            String newPassword) {
    }

    /** Không bắt buộc refresh token, vì đăng xuất phải chạy được cả khi token đã hết hạn hoặc không còn. */
    public record LogoutRequest(
            @Size(max = 512, message = "Mã làm mới phiên đăng nhập không hợp lệ")
            String refreshToken) {
    }

    /** Quên mật khẩu. Luôn trả cùng một câu dù tài khoản có tồn tại hay không, để không dò được tài khoản. */
    @PostMapping("/forgot-password")
    public Map<String, Object> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordReset.request(request.login());
        return Map.of("success", true,
                "message", "Nếu tài khoản có email, link đặt lại mật khẩu đã được gửi tới đó. Kiểm tra hộp thư trong vài phút.");
    }

    /** Đặt mật khẩu mới bằng mã trong link gửi qua email. */
    @PostMapping("/reset-password")
    public Map<String, Object> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordReset.reset(request.token(), PasswordPolicy.strip(request.newPassword()));
        return Map.of("success", true);
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        // Ghi trước khi kiểm: đăng nhập sai sẽ ném lỗi nhưng nhật ký vẫn cần tên đăng nhập đã gõ.
        ActivityActor.name(http, request.username());
        TokenResponse token = service.login(request, client(http));
        ActivityActor.id(http, token.user().id());
        return token;
    }

    /** Đổi refresh token lấy cặp token mới. Token cũ dùng một lần, client phải lưu token mới. */
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request, HttpServletRequest http) {
        return service.refresh(request.refreshToken(), client(http));
    }

    /** Các phiên đang mở của chính mình. */
    @GetMapping("/sessions")
    public List<AuthService.MySession> sessions() {
        return service.mySessions();
    }

    /** Đăng xuất một phiên của chính mình. */
    @DeleteMapping("/sessions/{sessionId}")
    public Map<String, Object> endSession(@PathVariable String sessionId) {
        return Map.of("success", service.endMySession(sessionId));
    }

    /** Đăng xuất mọi thiết bị khác, giữ phiên đang dùng. */
    @PostMapping("/sessions/end-others")
    public Map<String, Object> endOtherSessions() {
        return Map.of("ended", service.endOtherSessions());
    }

    /**
     * IP và trình duyệt của request, ghi vào phiên. Dùng {@code getRemoteAddr()} vì Tomcat chỉ nhận {@code X-Forwarded-For}
     * từ proxy tin cậy. Tự đọc header này là tin địa chỉ do client khai.
     */
    static Client client(HttpServletRequest http) {
        return new Client(http.getRemoteAddr(), http.getHeader("User-Agent"));
    }

    /** Đăng xuất. Luôn trả 200 kèm body vì giao diện đọc nội dung của mọi phản hồi. */
    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(@Valid @RequestBody(required = false) LogoutRequest request,
            HttpServletRequest http) {
        ActivityActor.id(http, service.logout(request == null ? null : request.refreshToken()));
        return ResponseEntity.ok(Map.of("success", true));
    }

    /** Tài khoản đang đăng nhập, đọc lại từ CSDL. */
    @GetMapping("/me")
    public CurrentUserResponse me() {
        return service.me();
    }

    /** Vai và mã quyền của mình. Token không mang quyền nên giao diện gọi API này sau khi đăng nhập và sau mỗi lần làm mới. */
    @GetMapping("/permissions")
    public AuthoritiesResponse permissions() {
        return service.authorities();
    }

    /** Tự đổi mật khẩu. Mọi phiên bị đóng nên trả cặp token mới để phiên đang dùng không bị đăng xuất. */
    @PostMapping("/change-password")
    public TokenResponse changePassword(@Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest http) {
        return service.changePassword(request, client(http));
    }
}
