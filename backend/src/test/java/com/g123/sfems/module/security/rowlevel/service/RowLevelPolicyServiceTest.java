package com.g123.sfems.module.security.rowlevel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.domain.security.rowlevel.RowLevelPolicy;
import com.g123.sfems.domain.security.rowlevel.RowLevelPolicyAudit;
import com.g123.sfems.module.security.role.repo.RoleSpecifications;
import com.g123.sfems.module.security.role.repo.RoleRepository;
import com.g123.sfems.module.security.rowlevel.api.dto.RowLevelPolicyPatchRequest;
import com.g123.sfems.module.security.rowlevel.api.dto.RowLevelPolicyRequest;
import com.g123.sfems.module.security.rowlevel.repo.RowLevelPolicyAuditRepository;
import com.g123.sfems.shared.web.ListParams;
import jakarta.validation.Validator;
import java.util.Comparator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import tools.jackson.databind.ObjectMapper;

/** Tạo, sửa chính sách phạm vi dòng từ đúng JSON giao diện gửi lên, gồm cả ô {@code null}. */
@SpringBootTest
@Transactional
class RowLevelPolicyServiceTest {

    private static final String READ_SCOPE = """
            {"field":"id","op":"eq","value":{"ctx":"user.schoolId"}}""";
    private static final String CHECK_SCOPE = """
            {"field":"status","op":"eq","value":{"lit":"ACTIVE"}}""";

    @Autowired
    RowLevelPolicyService service;

    @Autowired
    RowLevelPolicyAuditRepository audits;

    @Autowired
    RoleRepository roles;

    @Autowired
    ObjectMapper mapper;

    @Autowired
    ScopeTreeCodec codec;

    @Autowired
    Validator validator;

    @Autowired
    JdbcTemplate jdbc;

    private Long role;

    @BeforeEach
    void setUp() {
        role = jdbc.queryForObject("SELECT min(id) FROM roles", Long.class);
    }

    /** {@code id} không dùng được cho điều kiện sau khi ghi nên các ca ghi dùng cột khác. */
    private static final String WRITE_SCOPE = """
            {"field":"educationLevel.id","op":"isNotNull"}""";

    @Test
    void createWithNullCheckScopeReusesTheReadScope() {
        RowLevelPolicy policy = create(",\"checkScope\":null");
        assertThat(policy.getCheckScope()).isNull();
        assertThat(codec.parse(policy.effectiveCheckScope())).isEqualTo(codec.parse(WRITE_SCOPE));
    }

    @Test
    void createWithoutCheckScopeReusesTheReadScope() {
        assertThat(create("").getCheckScope()).isNull();
    }

    @Test
    void createWithNullScopeIsRejected() {
        RowLevelPolicyRequest request = mapper.readValue("""
                {"kind":"SCOPE","role":{"id":%d},"resource":"schools","action":"read","name":"Thử","scope":null}"""
                .formatted(role), RowLevelPolicyRequest.class);
        assertThat(validator.validate(request)).anySatisfy(v ->
                assertThat(v.getPropertyPath()).hasToString("scope"));
    }

    @Test
    void updateWithNullCheckScopeClearsIt() {
        RowLevelPolicy policy = create(",\"checkScope\":" + CHECK_SCOPE);
        assertThat(policy.getCheckScope()).isNotNull();

        patch(policy, "{\"checkScope\":null}");
        assertThat(policy.getCheckScope()).isNull();
    }

    @Test
    void updateWithoutCheckScopeKeepsIt() {
        RowLevelPolicy policy = create(",\"checkScope\":" + CHECK_SCOPE);
        patch(policy, "{\"name\":\"Tên khác\"}");
        assertThat(codec.parse(policy.getCheckScope())).isEqualTo(codec.parse(CHECK_SCOPE));
    }

    /** {@code scope: null} khi sửa là giữ nguyên, không được thành thấy hết. */
    @Test
    void updateWithNullScopeKeepsIt() {
        RowLevelPolicy policy = create("");
        patch(policy, "{\"scope\":null}");
        assertThat(codec.parse(policy.getScope())).isEqualTo(codec.parse(WRITE_SCOPE));
    }

    /** Bỏ điều kiện riêng mà phạm vi đọc không dùng được cho ghi thì phải báo lỗi, không lưu. */
    @Test
    void clearingCheckScopeStillChecksTheReadScope() {
        RowLevelPolicy policy = create(READ_SCOPE, ",\"checkScope\":" + CHECK_SCOPE);
        assertThatThrownBy(() -> patch(policy, "{\"checkScope\":null}")).hasMessageContaining("write policy");
    }

    @Test
    void togglingIsLoggedAsToggleOnlyWhenNothingElseChanged() {
        RowLevelPolicy policy = create("");
        patch(policy, "{\"enabled\":false}");
        assertThat(lastOperation()).isEqualTo(RowLevelPolicyAudit.Operation.DISABLE);

        patch(policy, "{\"enabled\":true,\"checkScope\":" + CHECK_SCOPE + "}");
        assertThat(lastOperation()).isEqualTo(RowLevelPolicyAudit.Operation.UPDATE);
    }

    @Test
    void searchIgnoresAccentsInDescription() {
        RowLevelPolicy policy = create(",\"description\":\"Khoá điều chỉnh đặc biệt\"");
        assertThat(service.list(search("khoa dieu chinh dac biet")).getContent()).contains(policy);

        jdbc.update("UPDATE roles SET description = 'Khoá điều chỉnh đặc biệt' WHERE id = ?", role);
        assertThat(roles.findAll(RoleSpecifications.from(search("khoa dieu chinh dac biet"))))
                .anySatisfy(r -> assertThat(r.getId()).isEqualTo(role));
    }

    private RowLevelPolicy create(String extra) {
        return create(WRITE_SCOPE, extra);
    }

    private RowLevelPolicy create(String scope, String extra) {
        return service.create(mapper.readValue("""
                {"kind":"SCOPE","role":{"id":%d},"resource":"schools","action":"write","name":"Thử điều kiện ghi",\
                "scope":%s%s}""".formatted(role, scope, extra), RowLevelPolicyRequest.class));
    }

    private void patch(RowLevelPolicy policy, String json) {
        service.update(policy.getId(), mapper.readValue(json, RowLevelPolicyPatchRequest.class));
    }

    private RowLevelPolicyAudit.Operation lastOperation() {
        return audits.findAll().stream().max(Comparator.comparing(RowLevelPolicyAudit::getId)).orElseThrow()
                .getOperation();
    }

    private static ListParams search(String term) {
        LinkedMultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("q", term);
        return new ListParams(params);
    }
}
