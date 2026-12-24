package com.g123.sfems.module.security.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.module.security.user.service.LoginGuard;
import com.g123.sfems.module.security.user.service.PasswordResetService;
import com.g123.sfems.shared.security.AdminAccessDeniedException;
import com.g123.sfems.shared.security.Hashes;
import com.g123.sfems.support.TempAccount;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/**
 * Khoá tạm theo cặp (tài khoản, IP) sau 5 lần sai, khoá cả tài khoản sau 20 lần từ mọi IP (HT-01). Kẻ xấu ở máy khác
 * không khoá được người dùng thật; tên không tồn tại nhận đúng chuỗi câu báo như tài khoản thật; IP quản trị kiểm trước
 * mật khẩu.
 */
@SpringBootTest
class LoginLockByIpTest {

    static final String INVALID = "401 Sai tên đăng nhập hoặc mật khẩu";
    static final String LOCK = "401 " + LoginGuard.lockMessage();
    static final String LOCKED = "401 " + LoginGuard.lockedMessage(Instant.now().plus(LoginGuard.LOCK), Instant.now());
    static final int PER_IP = LoginGuard.MAX_FAILURES_PER_IP;
    static final int IPS_TO_LOCK_ACCOUNT = LoginGuard.MAX_FAILURES_PER_ACCOUNT / LoginGuard.MAX_FAILURES_PER_IP;

    @Autowired
    WebApplicationContext context;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder encoder;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @Autowired
    PasswordResetService resets;

    MockMvc mvc;
    TempAccount account;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        account = TempAccount.create(users, encoder, jdbc);
    }

    @AfterEach
    void tearDown() {
        account.drop();
    }

    @Test
    void attackerIpLocksOnlyItselfAndTheRealUserStillSignsIn() throws Exception {
        String attacker = randomIp();
        List<String> answers = wrong(account.username, attacker, PER_IP);
        assertThat(answers.subList(0, PER_IP - 1)).containsOnly(INVALID);
        assertThat(answers.get(PER_IP - 1)).isEqualTo(LOCK);
        // Máy kẻ xấu bị khoá cả khi đã đúng mật khẩu.
        assertThat(answer(login(account.username, TempAccount.PASSWORD, attacker))).isEqualTo(LOCKED);
        // Cả tài khoản không khoá: người dùng thật ở máy khác đăng nhập bình thường.
        assertThat(lockedUntil()).isNull();
        assertThat(login(account.username, TempAccount.PASSWORD, randomIp()).getStatus()).isEqualTo(200);
    }

    @Test
    void twentyFailuresAcrossIpsLockTheAccountEverywhere() throws Exception {
        List<String> answers = new ArrayList<>();
        for (int i = 0; i < IPS_TO_LOCK_ACCOUNT; i++) {
            answers.addAll(wrong(account.username, randomIp(), PER_IP));
        }
        assertThat(answers).hasSize(LoginGuard.MAX_FAILURES_PER_ACCOUNT);
        assertThat(answers.getLast()).isEqualTo(LOCK);
        assertThat(lockedUntil()).isAfter(Instant.now());
        // Máy mới, đúng mật khẩu vẫn bị từ chối.
        assertThat(answer(login(account.username, TempAccount.PASSWORD, randomIp()))).isEqualTo(LOCKED);
    }

    @Test
    void unknownUsernameAnswersLikeARealAccountUnderBothThresholds() throws Exception {
        String unknown = "khong.ton.tai." + UUID.randomUUID().toString().substring(0, 8);
        List<String> real = bothThresholds(account.username);
        List<String> fake = bothThresholds(unknown);
        assertThat(fake).containsExactlyElementsOf(real);
        assertThat(real.get(PER_IP - 1)).isEqualTo(LOCK);
        assertThat(real.get(PER_IP)).isEqualTo(LOCKED);
        assertThat(real.getLast()).isEqualTo(LOCKED);
    }

    @Test
    void successResetsTheIpCounter() throws Exception {
        String ip = randomIp();
        assertThat(wrong(account.username, ip, PER_IP - 1)).containsOnly(INVALID);
        assertThat(login(account.username, TempAccount.PASSWORD, ip).getStatus()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT failed_login_count FROM users WHERE id = ?", Integer.class, account.id))
                .isZero();
        // Đếm lại từ đầu: thêm 4 lần sai vẫn chưa khoá, lần thứ 5 mới khoá.
        assertThat(wrong(account.username, ip, PER_IP - 1)).containsOnly(INVALID);
        assertThat(wrong(account.username, ip, 1)).containsExactly(LOCK);
    }

    @Test
    void wrongPasswordsFromADisallowedIpNeverLockTheAdmin() throws Exception {
        jdbc.update("UPDATE user_systems SET allowed_ips = '10.77.0.0/16' WHERE id = ?", account.id);
        // Đúng mật khẩu từ máy bị chặn: báo rõ máy không được phép, như trước. Chỉ người biết mật khẩu thấy câu này.
        MockHttpServletResponse blocked = login(account.username, TempAccount.PASSWORD, randomIp());
        assertThat(answer(blocked)).isEqualTo("403 " + AdminAccessDeniedException.IP_MESSAGE);

        List<String> answers = new ArrayList<>();
        for (int i = 0; i < IPS_TO_LOCK_ACCOUNT; i++) {
            answers.addAll(wrong(account.username, randomIp(), PER_IP + 1));
        }
        // Người ngoài nhận đúng chuỗi câu của một tài khoản thường, không thấy câu riêng của khu quản trị.
        String unknown = "khong.ton.tai." + UUID.randomUUID().toString().substring(0, 8);
        List<String> fake = new ArrayList<>();
        for (int i = 0; i < IPS_TO_LOCK_ACCOUNT; i++) {
            fake.addAll(wrong(unknown, randomIp(), PER_IP + 1));
        }
        assertThat(answers).containsExactlyElementsOf(fake);
        assertThat(answers.get(PER_IP - 1)).isEqualTo(LOCK);
        // Máy lạ khác, kể cả đúng mật khẩu, thấy như tài khoản đã khoá.
        assertThat(answer(login(account.username, TempAccount.PASSWORD, randomIp()))).isEqualTo(LOCKED);

        // Tài khoản thật không bị đếm, không bị khoá: quản trị viên ở máy được phép vẫn vào được.
        assertThat(jdbc.queryForObject("SELECT failed_login_count FROM users WHERE id = ?", Integer.class, account.id))
                .isZero();
        assertThat(lockedUntil()).isNull();
        assertThat(login(account.username, TempAccount.PASSWORD, "10.77.1.2").getStatus()).isEqualTo(200);
    }

    @Test
    void passwordResetClearsTheAccountLock() throws Exception {
        String lastIp = null;
        for (int i = 0; i < IPS_TO_LOCK_ACCOUNT; i++) {
            lastIp = randomIp();
            wrong(account.username, lastIp, PER_IP);
        }
        assertThat(lockedUntil()).isAfter(Instant.now());

        String token = "test-reset-" + UUID.randomUUID();
        jdbc.update("INSERT INTO password_reset_tokens (user_id, token_hash, expires_at, created_at) VALUES (?, ?, ?, ?)",
                account.id, Hashes.sha256(token), Timestamp.from(Instant.now().plusSeconds(600)),
                Timestamp.from(Instant.now()));
        String fresh = "Mat#Khau-Moi-2026x";
        resets.reset(token, fresh);

        assertThat(lockedUntil()).isNull();
        // Cả máy vừa bị khoá theo IP cũng vào được: khoá theo IP gắn với mật khẩu cũ.
        assertThat(login(account.username, fresh, lastIp).getStatus()).isEqualTo(200);
    }

    /** Sai 5 lần ở một IP, rồi thêm một lần ở IP đó; lặp cho đủ 20 lần, rồi thử ở một IP mới. */
    private List<String> bothThresholds(String username) throws Exception {
        List<String> answers = new ArrayList<>();
        for (int i = 0; i < IPS_TO_LOCK_ACCOUNT; i++) {
            String ip = randomIp();
            answers.addAll(wrong(username, ip, PER_IP + 1));
        }
        answers.addAll(wrong(username, randomIp(), 1));
        return answers;
    }

    private Instant lockedUntil() {
        Timestamp until = jdbc.queryForObject("SELECT login_locked_until FROM users WHERE id = ?", Timestamp.class,
                account.id);
        return until == null ? null : until.toInstant();
    }

    private List<String> wrong(String username, String ip, int n) throws Exception {
        List<String> answers = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            answers.add(answer(login(username, "Sai#MatKhau" + i, ip)));
        }
        return answers;
    }

    private MockHttpServletResponse login(String username, String password, String ip) throws Exception {
        return mvc.perform(post("/api/auth/login").with(r -> {
            r.setRemoteAddr(ip);
            return r;
        }).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("username", username, "password", password)))).andReturn().getResponse();
    }

    private String answer(MockHttpServletResponse response) throws Exception {
        return response.getStatus() + " "
                + json.readTree(response.getContentAsString(StandardCharsets.UTF_8)).path("message").asString();
    }

    /** Mỗi lần một IP ngẫu nhiên, để giới hạn theo máy và bộ đếm của test khác không chen vào. */
    private static String randomIp() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return "198.18." + random.nextInt(256) + "." + random.nextInt(1, 255);
    }
}
