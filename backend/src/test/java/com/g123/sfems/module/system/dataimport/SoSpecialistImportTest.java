package com.g123.sfems.module.system.dataimport;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.office.XlsxWriter;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.shared.web.portal.Portal;
import com.g123.sfems.shared.web.portal.PortalRoutes;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quyền của chuyên viên Sở trên dữ liệu trường (TS-07): không sửa tay cơ sở, phòng, cán bộ, thiết bị (changelog 289 thu
 * mã quyền ghi, cổng Sở chỉ đọc), nhưng nhập được dữ liệu ban đầu cho một trường qua lô nhập, lô ghi tên người nhập.
 */
@SpringBootTest
@Transactional
class SoSpecialistImportTest {

    static final List<String> SCHOOL_DATA = List.of("campuses", "buildings", "rooms", "staff", "school_classes",
            "subject_teams", "equipment");

    @Autowired
    OnboardingService onboarding;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtService jwt;

    @Autowired
    JwtDecoder decoder;

    @Autowired
    UserRepository users;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Chuyên viên Sở không có quyền ghi dữ liệu trường, cổng Sở chỉ đọc các dữ liệu đó")
    void noDirectWriteOnSchoolData() {
        List<String> codes = jdbc.queryForList("""
                SELECT p.code FROM roles r JOIN role_permissions rp ON rp.role_id = r.id
                JOIN permissions p ON p.id = rp.permission_id WHERE r.code = 'SO_SPECIALIST'""", String.class);
        assertThat(codes).contains("data_imports:read", "data_imports:write", "data_imports:delete");
        for (String resource : SCHOOL_DATA) {
            assertThat(codes).doesNotContain(resource + ":write", resource + ":delete");
            assertThat(PortalRoutes.rule(resource).write()).doesNotContain(Portal.SO);
            assertThat(PortalRoutes.rule(resource).read()).contains(Portal.SO);
        }
        assertThat(PortalRoutes.rule("data_imports").write()).contains(Portal.SO);
    }

    @Test
    @DisplayName("Chuyên viên Sở chọn trường, tải tệp cơ sở rồi bấm Ghi → cơ sở vào trường đó, lô ghi người nhập")
    void importsIntoAChosenSchool() {
        long school = TestAccounts.school(jdbc);
        String username = TestAccounts.soSpecialist(jdbc);
        User so = signIn(username);
        byte[] file = XlsxWriter.writeAll(List.of(tab(OnboardingSheet.CAMPUS, List.of(
                Map.of("code", "ZT-SO1", "name", "Điểm trường thử của Sở", "primary", "Không")))));
        OnboardingService.Batch batch = onboarding.upload(school, "co-so-thu.xlsx", file);
        OnboardingService.Batch committed = onboarding.commit(batch.id());
        assertThat(committed.created()).containsEntry("campuses", 1);
        Map<String, Object> campus = jdbc.queryForMap(
                "SELECT school_id, created_by_id FROM campuses WHERE school_id = ? AND code = 'ZT-SO1'", school);
        assertThat(((Number) campus.get("created_by_id")).longValue()).isEqualTo(so.getId());
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT school_id, created_by_id, committed_by_id FROM data_import_batches WHERE id = ?", batch.id());
        assertThat(((Number) row.get("school_id")).longValue()).isEqualTo(school);
        assertThat(((Number) row.get("created_by_id")).longValue()).isEqualTo(so.getId());
        assertThat(((Number) row.get("committed_by_id")).longValue()).isEqualTo(so.getId());
    }

    private User signIn(String username) {
        User user = users.findByUsernameOrEmail(username).orElseThrow();
        String token = jwt.issueAccessToken(user, Instant.now(), null);
        List<SimpleGrantedAuthority> granted = jdbc.queryForList("SELECT DISTINCT p.code FROM user_roles ur"
                + " JOIN role_permissions rp ON rp.role_id = ur.role_id JOIN permissions p ON p.id = rp.permission_id"
                + " WHERE ur.user_id = ?", String.class, user.getId()).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(decoder.decode(token), granted));
        return user;
    }

    private static XlsxWriter.Tab tab(OnboardingSheet sheet, List<Map<String, Object>> rows) {
        List<XlsxWriter.Column> columns = sheet.columns().stream()
                .map(c -> new XlsxWriter.Column(c.key(), c.label(), "text")).toList();
        return new XlsxWriter.Tab(sheet.title(), new XlsxWriter.Sheet(sheet.title(), "", columns, rows));
    }
}
