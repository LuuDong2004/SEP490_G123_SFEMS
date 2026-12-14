package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.Op;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Biên dịch {@link ScopePlan} thành mệnh đề {@code WHERE} của câu truy vấn đang chạy.
 *
 * <p>Điều kiện trên bảng liên kết viết bằng {@code EXISTS}, không sinh join. Nhờ vậy không mất dòng có khoá ngoại null vì
 * inner join, không nhân dòng nên {@code X-Total-Count} đúng, và cùng cách tính với {@link EntityEvaluator}.
 */
@Component
public class PredicateCompiler {

    private static final char ESCAPE = '\\';

    /** @param query cần để dựng truy vấn con, thiếu thì báo lỗi rõ khi gặp điều kiện trên bảng liên kết */
    public Predicate toPredicate(
            ScopePlan plan,
            Root<?> root,
            CriteriaQuery<?> query,
            CriteriaBuilder cb,
            RowLevelPrincipal principal) {

        return switch (plan) {
            case ScopePlan.All all -> all.nodes().isEmpty()
                    ? cb.conjunction()
                    : cb.and(compile(all.nodes(), root, query, cb, principal));
            case ScopePlan.Any any -> any.nodes().isEmpty()
                    ? cb.disjunction()
                    : cb.or(compile(any.nodes(), root, query, cb, principal));
            case ScopePlan.Leaf leaf -> leaf(leaf, root, query, cb, principal);
        };
    }

    private Predicate[] compile(
            List<ScopePlan> nodes,
            Root<?> root,
            CriteriaQuery<?> query,
            CriteriaBuilder cb,
            RowLevelPrincipal principal) {

        List<Predicate> predicates = new ArrayList<>(nodes.size());
        for (ScopePlan node : nodes) {
            predicates.add(toPredicate(node, root, query, cb, principal));
        }
        return predicates.toArray(Predicate[]::new);
    }

    private Predicate leaf(
            ScopePlan.Leaf leaf,
            Root<?> root,
            CriteriaQuery<?> query,
            CriteriaBuilder cb,
            RowLevelPrincipal principal) {

        FieldDescriptor field = leaf.field();

        if (field.kind() != FieldDescriptor.Kind.REFERENCE) {
            return comparison(cb, root.get(field.attribute()), leaf.op(), value(leaf, principal));
        }

        // "department.id is null" hỏi chính khoá ngoại nên phải kiểm ở bảng gốc. EXISTS không bao giờ tìm được dòng có
        // id null.
        if (leaf.op() == Op.IS_NULL) {
            return cb.isNull(root.get(field.attribute()));
        }
        if (leaf.op() == Op.IS_NOT_NULL) {
            return cb.isNotNull(root.get(field.attribute()));
        }

        if (query == null) {
            throw new IllegalStateException(
                    "A row-level policy on the \"%s\" association needs a query to correlate a subquery against"
                            .formatted(field.attribute()));
        }

        Subquery<Integer> subquery = query.subquery(Integer.class);
        Root<?> target = subquery.from(field.type());
        subquery.select(cb.literal(1)).where(
                cb.equal(target, root.get(field.attribute())),
                comparison(cb, target.get("id"), leaf.op(), value(leaf, principal)));

        return cb.exists(subquery);
    }

    /**
     * Một phép so trong SQL. So với null ra {@code NULL} và {@code WHERE} bỏ dòng đó, đúng luật UNKNOWN là từ chối.
     * Riêng tập rỗng phải viết tay vì SQL không có {@code x IN ()}.
     */
    private Predicate comparison(CriteriaBuilder cb, Path<?> path, Op op, Object value) {
        if (op == Op.IS_NULL) {
            return cb.isNull(path);
        }
        if (op == Op.IS_NOT_NULL) {
            return cb.isNotNull(path);
        }

        // Khoá ngữ cảnh không có giá trị, ví dụ tài khoản không thuộc trường nào, thì từ chối.
        if (value == null) {
            return cb.disjunction();
        }

        if (op == Op.IN || op == Op.NOT_IN) {
            Collection<?> values = collection(value);
            if (values.isEmpty()) {
                // `in` tập rỗng không khớp dòng nào. `notIn` tập rỗng khớp mọi dòng, trừ dòng có cột null.
                return op == Op.IN ? cb.disjunction() : cb.isNotNull(path);
            }
            Predicate in = path.in(values);
            return op == Op.IN ? in : cb.not(in);
        }

        return switch (op) {
            case EQ -> cb.equal(path, value);
            case NE -> cb.notEqual(path, value);
            case LT -> cb.lessThan(comparablePath(path), comparable(value));
            case LTE -> cb.lessThanOrEqualTo(comparablePath(path), comparable(value));
            case GT -> cb.greaterThan(comparablePath(path), comparable(value));
            case GTE -> cb.greaterThanOrEqualTo(comparablePath(path), comparable(value));
            case LIKE -> cb.like(lower(cb, path), pattern(value), ESCAPE);
            case NOT_LIKE -> cb.notLike(lower(cb, path), pattern(value), ESCAPE);
            // BETWEEN đã được trình biên dịch tách ra, các phép còn lại đã xử lý ở trên.
            default -> throw new IllegalStateException("Unhandled operator " + op);
        };
    }

    /** Vế phải của phép so: hằng số, tập hằng số hoặc giá trị của khoá ngữ cảnh. */
    private Object value(ScopePlan.Leaf leaf, RowLevelPrincipal principal) {
        return switch (leaf.operand()) {
            case ScopePlan.Operand.None ignored -> null;
            case ScopePlan.Operand.Literal literal -> literal.value();
            case ScopePlan.Operand.Literals literals -> literals.values();
            case ScopePlan.Operand.Context context -> context.provider().resolve(principal);
        };
    }

    private static Collection<?> collection(Object value) {
        return value instanceof Collection<?> values ? values : List.of(value);
    }

    private static Expression<String> lower(CriteriaBuilder cb, Path<?> path) {
        return cb.lower(path.as(String.class));
    }

    /** Mẫu "chứa chuỗi con". Ký tự đại diện trong giá trị được thoát để khớp từng chữ như {@link EntityEvaluator}. */
    private static String pattern(Object value) {
        String text = value.toString().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + text + "%";
    }

    @SuppressWarnings("unchecked")
    private static Expression<Comparable<Object>> comparablePath(Path<?> path) {
        return (Expression<Comparable<Object>>) path;
    }

    @SuppressWarnings("unchecked")
    private static Comparable<Object> comparable(Object value) {
        return (Comparable<Object>) value;
    }
}
