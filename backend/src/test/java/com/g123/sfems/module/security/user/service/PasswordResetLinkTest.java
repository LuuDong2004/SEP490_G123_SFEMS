package com.g123.sfems.module.security.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserStatus;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.shared.mail.MailContent;
import com.g123.sfems.shared.mail.MailService;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** Link đặt mật khẩu báo đúng mức độ dài cho màn hình: tài khoản quyền cao mang {@code &strong=1}. */
class PasswordResetLinkTest {

    private final MailService mail = mock(MailService.class);
    private final PasswordResetService service = new PasswordResetService(mock(UserService.class),
            mock(LoginGuard.class), mail, mock(JdbcTemplate.class), "http://localhost:5555",
            mock(PlatformTransactionManager.class));

    private static User withRole(String code) {
        User user = User.create(UserType.SYSTEM, "thu.link", "thu.link@example.com", "x", "Người Thử",
                UserStatus.ACTIVE, null, null);
        user.setRoles(Set.of(new Role(code, code, null, false, UserType.SYSTEM)));
        return user;
    }

    private String sentUrl() {
        ArgumentCaptor<MailContent> content = ArgumentCaptor.forClass(MailContent.class);
        verify(mail).send(anyString(), any(), content.capture());
        return content.getValue().actionUrl();
    }

    @Test
    void privilegedInviteAsksForALongerPassword() {
        service.invite(withRole("SO_SPECIALIST"));
        assertThat(sentUrl()).endsWith("&invite=1&strong=1");
    }

    @Test
    void privilegedResetLinkAsksForALongerPassword() {
        service.sendResetLink(withRole("ADMIN"), null);
        assertThat(sentUrl()).endsWith("&strong=1");
    }

    @Test
    void ordinaryAccountLinkHasNoFlag() {
        service.invite(withRole("SCHOOL_STAFF"));
        assertThat(sentUrl()).endsWith("&invite=1");
    }
}
