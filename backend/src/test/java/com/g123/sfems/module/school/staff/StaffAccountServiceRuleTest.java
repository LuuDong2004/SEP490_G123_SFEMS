package com.g123.sfems.module.school.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserStatus;
import com.g123.sfems.module.security.role.service.RoleService;
import com.g123.sfems.module.security.user.api.dto.UserPatchRequest;
import com.g123.sfems.module.security.user.service.PasswordResetService;
import com.g123.sfems.module.security.user.service.SchoolUserService;
import com.g123.sfems.module.security.user.service.UserService;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** HT-07: chỉ cấp hai vai của docs, mã vai sai báo 422, khoá tài khoản ghi trạng thái Bị khoá. */
class StaffAccountServiceRuleTest {

    StaffService staff = mock(StaffService.class);
    UserService users = mock(UserService.class);
    RoleService roles = mock(RoleService.class);
    StaffAccountService service;

    @BeforeEach
    void setUp() {
        service = new StaffAccountService(staff, users, roles, mock(SchoolUserService.class),
                mock(PasswordResetService.class));
    }

    @Test
    void roleOutsideDocsIsRejected() {
        Staff person = mock(Staff.class);
        when(person.getActive()).thenReturn(true);
        when(staff.getWritable(1L)).thenReturn(person);
        assertThatThrownBy(() -> service.create(1L, null, "SCHOOL_TEACHER", null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Vai trò không hợp lệ");
    }

    @Test
    void missingRoleUsesMsg01() {
        Staff person = mock(Staff.class);
        when(person.getActive()).thenReturn(true);
        when(staff.getWritable(1L)).thenReturn(person);
        assertThatThrownBy(() -> service.create(1L, null, null, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage("Vui lòng chọn vai trò");
    }

    @Test
    void lockSetsLockedStatus() {
        User account = mock(User.class);
        when(account.getId()).thenReturn(5L);
        when(account.getRoles()).thenReturn(Set.of());
        Staff person = mock(Staff.class);
        when(person.getAccount()).thenReturn(account);
        when(staff.getWritable(1L)).thenReturn(person);

        service.setActive(1L, false);

        ArgumentCaptor<UserPatchRequest> patch = ArgumentCaptor.forClass(UserPatchRequest.class);
        verify(users).update(eq(5L), patch.capture());
        assertThat(patch.getValue().status()).isEqualTo(UserStatus.LOCKED);
    }
}
