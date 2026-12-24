package com.g123.sfems.module.school.staff;

import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.school.staff.StaffAccountService.Issued;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API tài khoản đăng nhập của một cán bộ {@code /api/staff/{id}/account}, xem {@link StaffAccountService}. */
@RestController
@RequestMapping("/api/staff/{id}/account")
@PreAuthorize("hasAuthority('staff_accounts:write')")
public class StaffAccountController {

    private final StaffAccountService accounts;

    public StaffAccountController(StaffAccountService accounts) {
        this.accounts = accounts;
    }

    public record CreateRequest(
            @Text(value = FieldRule.USERNAME, label = "Tên đăng nhập") String username,
            @Text(value = FieldRule.CODE, label = "Vai trò") String role,
            /** Cơ sở của tài khoản, để trống là cả trường. */
            IdRef campus) {
    }

    public record StatusRequest(boolean active) {
    }

    /** Cấp tài khoản. Mật khẩu tạm chỉ trả về lần này. */
    @PostMapping
    public Issued create(@PathVariable Long id, @Valid @RequestBody(required = false) CreateRequest request) {
        return accounts.create(id, request == null ? null : request.username(), request == null ? null : request.role(),
                request == null || request.campus() == null ? null : request.campus().id());
    }

    /** Đặt lại mật khẩu, mọi phiên đang mở của tài khoản bị đăng xuất. */
    @PostMapping("/password")
    public Issued resetPassword(@PathVariable Long id) {
        return accounts.resetPassword(id);
    }

    /** Khoá hoặc mở lại tài khoản. */
    @PostMapping("/status")
    public Map<String, Boolean> setStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        accounts.setActive(id, request.active());
        return Map.of("active", request.active());
    }
}
