package com.g123.sfems.module.security.rowlevel.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.shared.security.rowlevel.Tri;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Một chính sách phân quyền dòng được biên dịch hai lần: thành SQL ({@code PredicateCompiler}) để lọc danh sách và
 * thành phép xét trong bộ nhớ ({@code EntityEvaluator}) để cho lưu và hiện nút. Với mỗi cây điều kiện, hai bên phải
 * chọn đúng cùng một tập trường, nếu không sẽ có dòng thấy trong danh sách mà không lưu được, hoặc ngược lại.
 *
 * <p>Dữ liệu thử dùng {@code schools} vì có đủ các ca dễ lệch: khoá ngoại rỗng trong {@code EXISTS}
 * ({@code educationLevel}), giá trị vô hướng rỗng ({@code wardText}), khoá ngữ cảnh rỗng ({@code user.schoolId}) và tập
 * rỗng.
 */
@SpringBootTest
@Transactional
class CompilerAgreementTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private RowLevelRegistry registry;

    @Autowired
    private PolicyCompiler compiler;

    @Autowired
    private ScopeTreeCodec codec;

    @Autowired
    private PredicateCompiler predicates;

    @Autowired
    private EntityEvaluator evaluator;

    private RowLevelRegistry.Managed schools;
    private List<School> fixture;
    private DepartmentOfEducation department;
    private EducationLevel level;

    /** Đủ các tổ hợp rỗng và có giá trị của cấp học và phường, dựng riêng vì dữ liệu seed có thể bị sửa. */
    @BeforeEach
    void setUp() {
        schools = registry.byResource("schools").orElseThrow();

        department = entityManager
                .createQuery("select d from DepartmentOfEducation d order by d.id",
                        DepartmentOfEducation.class)
                .setMaxResults(1).getSingleResult();
        level = entityManager
                .createQuery("select e from EducationLevel e order by e.id", EducationLevel.class)
                .setMaxResults(1).getSingleResult();

        fixture = new ArrayList<>();
        fixture.add(school("both-set", level, "Phuong 1"));
        fixture.add(school("no-level", null, "Phuong 1"));
        fixture.add(school("no-ward", level, null));
        fixture.add(school("neither", null, null));
        fixture.add(school("percent", null, "Giam 50% dien"));
        fixture.add(school("underscore", null, "Khu_A"));
        fixture.add(school("backslash", null, "Khu\\A"));
        fixture.add(school("plain", null, "Khu-A 50 dien"));

        entityManager.flush();
    }

    static Stream<String> trees() {
        return Stream.of(
                // Các điều kiện thường.
                """
                { "field": "id", "op": "eq", "value": { "ctx": "user.schoolId" } }""",
                """
                { "field": "educationLevel.id", "op": "isNotNull" }""",
                """
                { "field": "status", "op": "in", "value": { "lit": ["ACTIVE", "INACTIVE"] } }""",

                // Phủ định trên khoá ngoại. Không chuẩn hoá thì thành NOT EXISTS, nhận cả dòng có khoá ngoại null trong
                // khi logic ba trị từ chối.
                """
                { "not": { "field": "educationLevel.id", "op": "isNotNull" } }""",
                """
                { "not": { "field": "departmentOfEducation.id", "op": "isNull" } }""",

                // Phủ định trên cột cho phép null.
                """
                { "not": { "field": "wardText", "op": "eq", "value": { "lit": "Phuong 1" } } }""",

                // Phủ định cả một nhóm điều kiện.
                """
                { "not": { "all": [
                    { "field": "wardText",              "op": "eq",        "value": { "lit": "Phuong 1" } },
                    { "field": "educationLevel.id", "op": "isNotNull" }
                ]}}""",
                """
                { "not": { "any": [
                    { "field": "wardText",              "op": "eq",        "value": { "lit": "Phuong 1" } },
                    { "field": "educationLevel.id", "op": "isNotNull" }
                ]}}""",

                // Muốn lấy cả dòng null thì phải viết thêm nhánh isNull.
                """
                { "any": [
                    { "not": { "field": "wardText", "op": "eq", "value": { "lit": "Phuong 1" } } },
                    { "field": "wardText", "op": "isNull" }
                ]}""",
                """
                { "field": "wardText", "op": "isNull" }""",
                """
                { "field": "departmentOfEducation.id", "op": "isNotNull" }""",

                // Tập rỗng. SQL không viết được x IN () nên kết quả do hệ thống tự quy ước.
                """
                { "field": "status", "op": "in", "value": { "lit": [] } }""",
                """
                { "field": "educationLevel.id", "op": "notIn", "value": { "lit": [] } }""",

                // Chứa chuỗi con. Dấu %, _ và \\ là chữ thường, không phải ký tự đại diện của LIKE.
                """
                { "field": "wardText", "op": "like", "value": { "lit": "phuong" } }""",
                """
                { "field": "wardText", "op": "like", "value": { "lit": "50% d" } }""",
                """
                { "field": "wardText", "op": "like", "value": { "lit": "khu_a" } }""",
                "{ \"field\": \"wardText\", \"op\": \"like\", \"value\": { \"lit\": \"u\\\\a\" } }",
                """
                { "field": "wardText", "op": "notLike", "value": { "lit": "_" } }""",

                // Khoảng giá trị, phủ định của nó thành any[lt, gt].
                """
                { "field": "createdAt", "op": "between",
                  "value": { "lit": ["2000-01-01T00:00:00Z", "2100-01-01T00:00:00Z"] } }""",
                """
                { "not": { "field": "createdAt", "op": "between",
                           "value": { "lit": ["2000-01-01T00:00:00Z", "2100-01-01T00:00:00Z"] } } }""",

                // Phạm vi toàn bộ và phạm vi rỗng.
                "{ \"all\": [] }",
                "{ \"any\": [] }");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("trees")
    @DisplayName("T4: SQL and the in-memory evaluator select exactly the same rows")
    void bothCompilersAgree(String json) {
        ScopePlan plan = compiler.compile(schools, Action.READ, codec.parse(json));

        // Người gọi thuộc một trường trong dữ liệu thử để điều kiện chia được các dòng.
        RowLevelPrincipal principal = principal(fixture.get(0).getId());

        assertEquals(
                inMemory(plan, principal),
                fromDatabase(plan, principal),
                "the two compilers disagree about " + json);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("trees")
    @DisplayName("T4: they still agree when a context key resolves to null")
    void bothCompilersAgreeWithNullContext(String json) {
        ScopePlan plan = compiler.compile(schools, Action.READ, codec.parse(json));

        // Người gọi không thuộc trường nào. So sánh với rỗng cho UNKNOWN và cả hai bên đều từ chối dòng.
        RowLevelPrincipal principal = principal(null);

        assertEquals(
                inMemory(plan, principal),
                fromDatabase(plan, principal),
                "the two compilers disagree about " + json + " when the context is null");
    }

    @org.junit.jupiter.api.Test
    @DisplayName("Three-valued logic in practice: not(ward = X) does not match a school with no ward")
    void notDoesNotMatchNull() {
        ScopePlan plan = compiler.compile(schools, Action.READ, codec.parse("""
                { "not": { "field": "wardText", "op": "eq", "value": { "lit": "Phuong 1" } } }"""));
        RowLevelPrincipal principal = principal(fixture.get(0).getId());

        School noWard = fixture.get(2);
        assertEquals(Tri.UNKNOWN, evaluator.evaluate(plan, noWard, principal));
        assertFalse(fromDatabase(plan, principal).contains(noWard.getId()),
                "a school with no ward must not be selected by a negated condition on the ward");

        // Viết thêm nhánh isNull thì dòng đó được chọn.
        ScopePlan spelledOut = compiler.compile(schools, Action.READ, codec.parse("""
                { "any": [
                    { "not": { "field": "wardText", "op": "eq", "value": { "lit": "Phuong 1" } } },
                    { "field": "wardText", "op": "isNull" }
                ]}"""));
        assertTrue(fromDatabase(spelledOut, principal).contains(noWard.getId()));
    }

    /** Các id CSDL trả về theo chính sách, chỉ tính trong dữ liệu thử. */
    private Set<Long> fromDatabase(ScopePlan plan, RowLevelPrincipal principal) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<School> root = query.from(School.class);

        query.select(root.get("id")).where(cb.and(
                root.get("id").in(fixture.stream().map(School::getId).toList()),
                predicates.toPredicate(plan, root, query, cb, principal)));

        return new LinkedHashSet<>(entityManager.createQuery(query).getResultList());
    }

    /** Các id phép xét trong bộ nhớ chấp nhận, trên cùng các dòng đó. */
    private Set<Long> inMemory(ScopePlan plan, RowLevelPrincipal principal) {
        Set<Long> accepted = new LinkedHashSet<>();
        for (School school : fixture) {
            if (evaluator.evaluate(plan, school, principal).isTrue()) {
                accepted.add(school.getId());
            }
        }
        return accepted;
    }

    private School school(String code, EducationLevel educationLevel, String ward) {
        School school = new School(department, "FIXTURE-" + code, "Fixture " + code);
        school.setEducationLevel(educationLevel);
        // Cần một cột vô hướng cho phép null nên dùng wardText, ward là khoá ngoại.
        school.setWardText(ward);
        entityManager.persist(school);
        return school;
    }

    private static RowLevelPrincipal principal(Long schoolId) {
        return new RowLevelPrincipal(1L, schoolId, null, null, Set.of("USER"), Set.of(1L));
    }
}
