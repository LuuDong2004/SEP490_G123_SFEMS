package com.g123.sfems.module.security.rowlevel.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.shared.security.rowlevel.DefaultScope;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.shared.security.rowlevel.Tri;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Cách gộp các phạm vi của nhiều vai trò. Dựng {@link EffectiveScope} bằng tay, không cần CSDL. Việc SQL và phép xét
 * trong bộ nhớ hiểu giống nhau do {@link CompilerAgreementTest} kiểm.
 */
class ScopeAlgebraTest {

    /** Các nhánh được kiểm chỉ dùng tới {@code EntityEvaluator}, phần còn lại để null. */
    private final RowLevelSecurityImpl security = new RowLevelSecurityImpl(
            null, null, null, null, new EntityEvaluator(), null);

    @Test
    @DisplayName("T1: scopes union, so a second role can only ever widen")
    void scopesUnion() {
        School todo = school(OrgStatus.ACTIVE, "ACTIVE-1");

        List<EffectiveScope.Contribution> both = List.of(
                matching("CLOSER", false),   // mọi thứ trừ ACTIVE
                matching("OPENER", true));   // chỉ ACTIVE
        EffectiveScope effective = scope(DefaultScope.NONE, both, List.of());

        assertEquals(Tri.FALSE, security.evaluate(effective, todo, holding("CLOSER")));
        assertEquals(Tri.TRUE, security.evaluate(effective, todo, holding("CLOSER", "OPENER")));
    }

    @Test
    @DisplayName("T1 and T6: filters intersect, and there is no role to not-hold in order to escape one")
    void filtersIntersect() {
        School todo = school(OrgStatus.ACTIVE, "ACTIVE-1");

        EffectiveScope wideOpen = scope(DefaultScope.FULL, List.of(), List.of());
        assertEquals(Tri.TRUE, security.evaluate(wideOpen, todo, holding()));

        EffectiveScope forbidden = scope(DefaultScope.FULL, List.of(), List.of(refusing()));
        assertEquals(Tri.FALSE, security.evaluate(forbidden, todo, holding()));
        assertEquals(Tri.FALSE, security.evaluate(forbidden, todo, holding("OPENER")));
    }

    @Test
    @DisplayName("T1: with no applicable scope, the resource's declared default decides")
    void defaultScopeApplies() {
        School todo = school(OrgStatus.ACTIVE, "ACTIVE-1");

        assertEquals(Tri.TRUE,
                security.evaluate(scope(DefaultScope.FULL, List.of(), List.of()), todo, holding()));
        assertEquals(Tri.FALSE,
                security.evaluate(scope(DefaultScope.NONE, List.of(), List.of()), todo, holding()));
    }

    @Test
    @DisplayName("T1: a scope belonging to a role the caller does not hold contributes nothing")
    void scopesOfOtherRolesAreIgnored() {
        EffectiveScope somebodyElses =
                scope(DefaultScope.NONE, List.of(matching("SOMEBODY_ELSE", true)), List.of());

        assertEquals(Tri.FALSE, security.evaluate(somebodyElses, school(OrgStatus.ACTIVE, "ACTIVE-1"), holding("OPENER")));
    }

    @Test
    @DisplayName("T14: a quarantined FILTER closes the pair rather than letting the prohibition vanish")
    void blockedRefusesEverything() {
        EffectiveScope blocked = new EffectiveScope("schools", DefaultScope.FULL, List.of(), List.of(), true);
        assertEquals(Tri.FALSE, security.evaluate(blocked, school(OrgStatus.ACTIVE, "ACTIVE-1"), holding("OPENER")));
    }

    /**
     * Với {@link DefaultScope#NONE}, gán thêm vai trò không bao giờ làm mất dòng đang thấy, vì các phạm vi được hợp
     * lại. Sinh ngẫu nhiên nhiều tổ hợp để bắt được trường hợp ai đó đổi phép hợp thành phép giao.
     */
    @Test
    @DisplayName("T5: under NONE, adding a role never reduces what is visible")
    void addingARoleNeverRemovesRows() {
        Random random = new Random(20260903L);
        // OrgStatus chỉ có hai giá trị nên mỗi trường mang một mã riêng để phân biệt.
        List<School> rows = List.of(
                school(OrgStatus.ACTIVE, "S1"), school(OrgStatus.INACTIVE, "S2"),
                school(OrgStatus.ACTIVE, "S3"), school(OrgStatus.INACTIVE, "S4"),
                school(OrgStatus.ACTIVE, "S5"));
        List<String> allRoles = List.of("R1", "R2", "R3", "R4", "R5", "R6");

        for (int trial = 0; trial < 200; trial++) {
            List<EffectiveScope.Contribution> scopes = new ArrayList<>();
            for (String role : allRoles) {
                scopes.add(matching(role, random.nextBoolean()));
            }
            EffectiveScope effective = scope(DefaultScope.NONE, scopes, List.of());

            Set<String> held = new LinkedHashSet<>();
            Set<String> before = visible(effective, rows, held);

            for (String role : allRoles) {
                held.add(role);
                Set<String> after = visible(effective, rows, held);

                assertTrue(after.containsAll(before),
                        "adding %s removed rows: %s -> %s".formatted(role, before, after));
                before = after;
            }
        }
    }

    /**
     * Với {@link DefaultScope#FULL}, tài khoản chưa có vai nào gắn phạm vi thì thấy hết, nên vai có phạm vi đầu tiên
     * làm hẹp lại. Từ vai thứ hai trở đi chỉ mở rộng thêm.
     */
    @Test
    @DisplayName("T5: under FULL the first scoped role narrows — and every role after it still only widens")
    void fullNarrowsOnlyOnTheFirstScopedRole() {
        School done = school(OrgStatus.INACTIVE, "INACTIVE-1");
        EffectiveScope effective = scope(
                DefaultScope.FULL,
                List.of(matching("OPENER", true), matching("CLOSER", false)),
                List.of());

        // Chưa có vai nào gắn phạm vi thì không bị hẹp.
        assertEquals(Tri.TRUE, security.evaluate(effective, done, holding()));
        assertEquals(Tri.TRUE, security.evaluate(effective, done, holding("UNSCOPED")));

        // Vai có phạm vi đầu tiên làm hẹp lại.
        assertFalse(security.evaluate(effective, done, holding("OPENER")).isTrue());

        // Thêm vai nữa thì chỉ mở rộng.
        assertEquals(Tri.TRUE, security.evaluate(effective, done, holding("OPENER", "CLOSER")));
    }

    private Set<String> visible(EffectiveScope effective, List<School> rows, Set<String> roleCodes) {
        RowLevelPrincipal principal = holding(roleCodes.toArray(String[]::new));

        Set<String> codes = new LinkedHashSet<>();
        for (School row : rows) {
            if (security.evaluate(effective, row, principal).isTrue()) {
                codes.add(row.getCode());
            }
        }
        return codes;
    }

    private static EffectiveScope scope(
            DefaultScope defaultScope,
            List<EffectiveScope.Contribution> scopes,
            List<EffectiveScope.Contribution> filters) {

        return new EffectiveScope("schools", defaultScope, scopes, filters, false);
    }

    /** Phạm vi khai trong code cho một vai trò, nên không cần trình biên dịch và CSDL. */
    private static EffectiveScope.Contribution matching(String roleCode, boolean matchActive) {
        return new EffectiveScope.Contribution(
                "test", roleCode, "scope for " + roleCode, null, null,
                new EffectiveScope.DesignTime(null, (entity, principal) -> {
                    boolean isActive = ((School) entity).getStatus() == OrgStatus.ACTIVE;
                    return Tri.of(isActive == matchActive);
                }));
    }

    private static EffectiveScope.Contribution refusing() {
        return new EffectiveScope.Contribution(
                "test", null, "nothing", null, null,
                new EffectiveScope.DesignTime(null, (entity, principal) -> Tri.FALSE));
    }

    private static RowLevelPrincipal holding(String... roleCodes) {
        return new RowLevelPrincipal(1L, 7L, null, null, Set.of(roleCodes), Set.of());
    }

    /** Trường chỉ có trong bộ nhớ, để trống Sở quản lý vì không điều kiện nào đọc tới. */
    private static School school(OrgStatus status, String code) {
        School school = new School(null, code, code);
        school.setStatus(status);
        return school;
    }
}
