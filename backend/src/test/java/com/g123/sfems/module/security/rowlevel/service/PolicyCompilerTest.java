package com.g123.sfems.module.security.rowlevel.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.module.organization.school.security.SchoolRowLevelPolicies;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.Op;
import com.g123.sfems.shared.security.rowlevel.PolicyValidationException;
import com.g123.sfems.shared.security.rowlevel.RowLevelContextProvider;
import com.g123.sfems.shared.security.rowlevel.RowLevelPolicySet;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.shared.security.rowlevel.ScopeTree;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Chuẩn hoá cây điều kiện và các phép kiểm khi lưu một chính sách. Không cần CSDL hay Spring context. */
class PolicyCompilerTest {

    private RowLevelRegistry registry;
    private PolicyCompiler compiler;
    private ScopeTreeCodec codec;
    private RowLevelRegistry.Managed schools;

    @BeforeEach
    void setUp() {
        List<RowLevelPolicySet<?>> policySets = List.of(new SchoolRowLevelPolicies());
        List<RowLevelContextProvider> context = List.of(
                provider("user.id", Long.class),
                provider("user.schoolId", Long.class));

        registry = new RowLevelRegistry(policySets, context);
        compiler = new PolicyCompiler(registry);
        codec = new ScopeTreeCodec(JsonMapper.builder().build());
        schools = registry.byResource("schools").orElseThrow();
    }

    @Test
    @DisplayName("T3: not disappears from the inner nodes and is absorbed into the leaf operator")
    void notIsPushedToTheLeaves() {
        ScopePlan plan = compile(Action.READ, """
                { "not": { "all": [
                    { "field": "status", "op": "eq", "value": { "lit": "INACTIVE" } },
                    { "field": "departmentOfEducation.id", "op": "eq", "value": { "ctx": "user.schoolId" } }
                ]}}""");

        // Theo De Morgan, not(all) thành any.
        ScopePlan.Any any = assertInstanceOf(ScopePlan.Any.class, plan);
        assertEquals(2, any.nodes().size());

        // Mỗi toán tử được thay bằng toán tử phủ định của nó chứ không bọc thêm NOT. Nhờ vậy EXISTS trong SQL cho cùng
        // kết quả với phép xét trong bộ nhớ khi khoá ngoại null, xem ScopePlan.
        assertEquals(Op.NE, ((ScopePlan.Leaf) any.nodes().get(0)).op());
        assertEquals(Op.NE, ((ScopePlan.Leaf) any.nodes().get(1)).op());
        assertTrue(containsNoNegationNode(plan));
    }

    @Test
    @DisplayName("T3: a double negation cancels rather than accumulating")
    void doubleNegationCancels() {
        ScopePlan plan = compile(Action.READ,
                """
                { "not": { "not": { "field": "status", "op": "eq", "value": { "lit": "ACTIVE" } } } }""");

        ScopePlan.Leaf leaf = assertInstanceOf(ScopePlan.Leaf.class, plan);
        assertEquals(Op.EQ, leaf.op());
    }

    @Test
    @DisplayName("between is expanded, so nothing downstream has a two-operand operator to handle")
    void betweenIsExpanded() {
        ScopePlan plan = compile(Action.READ, """
                { "field": "createdAt", "op": "between",
                  "value": { "lit": ["2000-01-01T00:00:00Z", "2100-01-01T00:00:00Z"] } }""");

        ScopePlan.All all = assertInstanceOf(ScopePlan.All.class, plan);
        assertEquals(Op.GTE, ((ScopePlan.Leaf) all.nodes().get(0)).op());
        assertEquals(Op.LTE, ((ScopePlan.Leaf) all.nodes().get(1)).op());
    }

    @Test
    @DisplayName("Negating between falls out of the expansion as any[lt, gt], with no rule of its own")
    void negatedBetweenNeedsNoSpecialCase() {
        ScopePlan plan = compile(Action.READ, """
                { "not": { "field": "createdAt", "op": "between",
                           "value": { "lit": ["2000-01-01T00:00:00Z", "2100-01-01T00:00:00Z"] } } }""");

        ScopePlan.Any any = assertInstanceOf(ScopePlan.Any.class, plan);
        assertEquals(Op.LT, ((ScopePlan.Leaf) any.nodes().get(0)).op());
        assertEquals(Op.GT, ((ScopePlan.Leaf) any.nodes().get(1)).op());
    }

    @Test
    @DisplayName("A literal is coerced to the field's own type when the policy is saved, not per row")
    void literalsAreCoercedOnce() {
        ScopePlan plan = compile(Action.READ,
                """
                { "field": "status", "op": "eq", "value": { "lit": "inactive" } }""");

        ScopePlan.Leaf leaf = assertInstanceOf(ScopePlan.Leaf.class, plan);
        ScopePlan.Operand.Literal literal =
                assertInstanceOf(ScopePlan.Operand.Literal.class, leaf.operand());
        assertEquals(OrgStatus.INACTIVE, literal.value());
    }

    @Test
    @DisplayName("T8: a write policy's CHECK clause may not name a field that only exists after the flush")
    void notCheckSafeIsRefusedAtSaveTime() {
        PolicyValidationException failure = assertThrows(PolicyValidationException.class, () ->
                compileCheck(Action.WRITE, """
                        { "field": "createdAt", "op": "gte", "value": { "ctx": "user.id" } }"""));

        // Phải từ chối ngay lúc lưu chính sách kèm lý do, không để tới lúc tạo bản ghi mới lỗi.
        assertTrue(failure.getMessage().contains("createdAt"));
        assertTrue(failure.getMessage().contains("saved"));
    }

    @Test
    @DisplayName("The same field is fine in the USING clause, which only ever runs on a row that exists")
    void notCheckSafeAppliesOnlyToTheCheckClause() {
        // USING xét trên dòng đã có trong CSDL nên luôn có createdAt. Chỉ phép kiểm trên dòng vừa tạo mới chưa có giá
        // trị này.
        ScopePlan plan = compile(Action.WRITE, """
                { "field": "createdAt", "op": "gte", "value": { "lit": "2020-01-01T00:00:00Z" } }""");
        assertInstanceOf(ScopePlan.Leaf.class, plan);
    }

    @Test
    @DisplayName("The same field is fine in a read policy — only write has the flush problem")
    void notCheckSafeAppliesOnlyToWrite() {
        // createdAt là NOT NULL nên không nhận isNull, dùng phép so khoảng.
        ScopePlan plan = compile(Action.READ, """
                { "field": "createdAt", "op": "gte", "value": { "lit": "2020-01-01T00:00:00Z" } }""");
        assertInstanceOf(ScopePlan.Leaf.class, plan);
    }

    @Test
    @DisplayName("An unknown field is refused, and the message lists the ones that exist")
    void unknownFieldIsRefused() {
        PolicyValidationException failure = assertThrows(PolicyValidationException.class, () ->
                compile(Action.READ, """
                        { "field": "name", "op": "eq", "value": { "lit": "x" } }"""));

        assertTrue(failure.getMessage().contains("name"));
        assertTrue(failure.getMessage().contains("status"));
    }

    @Test
    @DisplayName("An operator the field's type cannot support is refused")
    void wrongOperatorForTypeIsRefused() {
        // So thứ tự trên enum sẽ so tên theo bảng chữ cái, ra kết quả sai nghĩa.
        assertThrows(PolicyValidationException.class, () ->
                compile(Action.READ, """
                        { "field": "status", "op": "gt", "value": { "lit": "INACTIVE" } }"""));
    }

    @Test
    @DisplayName("An unregistered context key is refused, and the message lists the registered ones")
    void unknownContextKeyIsRefused() {
        PolicyValidationException failure = assertThrows(PolicyValidationException.class, () ->
                compile(Action.READ, """
                        { "field": "educationLevel.id", "op": "eq", "value": { "ctx": "user.manager" } }"""));

        assertTrue(failure.getMessage().contains("user.manager"));
        assertTrue(failure.getMessage().contains("user.id"));
    }

    @Test
    @DisplayName("isNull must not be given a value, so a condition cannot silently mean something else")
    void nullaryOperatorsRejectAnOperand() {
        assertThrows(PolicyValidationException.class, () ->
                codec.parse("""
                        { "field": "ward", "op": "isNull", "value": { "lit": 1 } }"""));
    }

    @Test
    @DisplayName("The empty tree is the full scope")
    void emptyTreeIsUnrestricted() {
        assertTrue(compile(Action.READ, "{\"all\": []}").isUnrestricted());
    }

    private ScopePlan compile(Action action, String json) {
        return compiler.compile(schools, action, codec.parse(json));
    }

    private ScopePlan compileCheck(Action action, String json) {
        return compiler.compileCheck(schools, action, codec.parse(json));
    }

    private static boolean containsNoNegationNode(ScopePlan plan) {
        // ScopePlan không có nút Not vì phủ định đã được đẩy xuống từng toán tử.
        return switch (plan) {
            case ScopePlan.Leaf ignored -> true;
            case ScopePlan.All all -> all.nodes().stream().allMatch(PolicyCompilerTest::containsNoNegationNode);
            case ScopePlan.Any any -> any.nodes().stream().allMatch(PolicyCompilerTest::containsNoNegationNode);
        };
    }

    private static RowLevelContextProvider provider(String key, Class<?> type) {
        return new RowLevelContextProvider() {
            @Override
            public String key() {
                return key;
            }

            @Override
            public Class<?> type() {
                return type;
            }

            @Override
            public Object resolve(RowLevelPrincipal principal) {
                return "user.id".equals(key) ? principal.userId() : principal.schoolId();
            }
        };
    }
}
