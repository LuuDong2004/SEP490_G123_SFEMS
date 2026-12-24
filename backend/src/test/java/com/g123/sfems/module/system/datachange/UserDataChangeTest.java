package com.g123.sfems.module.system.datachange;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserStatus;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.support.TestAccounts;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sửa tài khoản để lại vết ở Lịch sử thay đổi dữ liệu dưới tài nguyên {@code users} (PQ-23): tài khoản là kế thừa JOINED,
 * thực thể thật mang bảng con nên trước đây bị bỏ qua. Mật khẩu chỉ ghi "(đã đổi)", không ghi giá trị.
 */
@SpringBootTest
@Transactional
class UserDataChangeTest {

    @Autowired
    UserRepository users;

    @Autowired
    EntityManager em;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void lockingAndPasswordChangeAreRecordedUnderUsers() {
        User user = users.findByUsernameOrEmail(TestAccounts.schoolStaff(jdbc)).orElseThrow();
        String hash = user.getPasswordHash();
        user.setStatus(UserStatus.INACTIVE);
        user.setPasswordHash(hash + "x");
        em.flush();

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT field, old_value, new_value FROM data_changes WHERE resource = 'users' AND record_id = ?", user.getId());
        assertThat(rows).extracting(r -> r.get("field")).contains("status", "password");
        assertThat(rows).filteredOn(r -> "password".equals(r.get("field"))).singleElement()
                .satisfies(r -> {
                    assertThat(r.get("new_value")).isEqualTo("(đã đổi)");
                    assertThat(r.get("old_value")).isNull();
                });
        assertThat(rows).noneMatch(r -> String.valueOf(r.get("new_value")).contains(hash));
    }
}
