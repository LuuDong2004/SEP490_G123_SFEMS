package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.Op;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.shared.security.rowlevel.Tri;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.stereotype.Component;

/**
 * Tính điều kiện của chính sách trên một đối tượng đã nạp, không chạy câu SQL nào. Phải cho cùng kết quả với
 * {@link PredicateCompiler}.
 *
 * <p>Dùng để kiểm trạng thái sau khi ghi, tính cờ {@code _can} của từng dòng và che dữ liệu lồng trong phản hồi.
 * Không dùng để lọc danh sách, vì phân trang sẽ sai và tốn một lần nạp mỗi dòng.
 *
 * <p>Theo logic ba giá trị của {@link Tri} giống SQL. Chỉ {@link Tri#TRUE} mới được chấp nhận.
 */
@Component
public class EntityEvaluator {

    public Tri evaluate(ScopePlan plan, Object entity, RowLevelPrincipal principal) {
        return switch (plan) {
            case ScopePlan.All all -> {
                Tri result = Tri.TRUE;
                for (ScopePlan node : all.nodes()) {
                    result = result.and(evaluate(node, entity, principal));
                    if (result == Tri.FALSE) {
                        yield Tri.FALSE;
                    }
                }
                yield result;
            }
            case ScopePlan.Any any -> {
                Tri result = Tri.FALSE;
                for (ScopePlan node : any.nodes()) {
                    result = result.or(evaluate(node, entity, principal));
                    if (result == Tri.TRUE) {
                        yield Tri.TRUE;
                    }
                }
                yield result;
            }
            case ScopePlan.Leaf leaf -> leaf(leaf, entity, principal);
        };
    }

    /** Điều kiện con đầu tiên không thoả, để câu báo từ chối nêu đúng ô cần sửa. */
    public Optional<ScopePlan.Leaf> firstFailure(ScopePlan plan, Object entity, RowLevelPrincipal principal) {
        // Nút này thoả thì không có gì để báo. Phải kiểm trước khi đi xuống để không nêu tên một nhánh của `any`
        // trong khi nhánh bên cạnh đã thoả.
        if (evaluate(plan, entity, principal).isTrue()) {
            return Optional.empty();
        }

        return switch (plan) {
            case ScopePlan.Leaf leaf -> Optional.of(leaf);
            case ScopePlan.All all -> first(all.nodes(), entity, principal);
            case ScopePlan.Any any -> first(any.nodes(), entity, principal);
        };
    }

    private Optional<ScopePlan.Leaf> first(List<ScopePlan> nodes, Object entity, RowLevelPrincipal principal) {
        for (ScopePlan node : nodes) {
            Optional<ScopePlan.Leaf> failure = firstFailure(node, entity, principal);
            if (failure.isPresent()) {
                return failure;
            }
        }
        return Optional.empty();
    }

    private Tri leaf(ScopePlan.Leaf leaf, Object entity, RowLevelPrincipal principal) {
        Object actual = read(entity, leaf.field());

        // Hai phép này hỏi chính giá trị null nên không bao giờ ra UNKNOWN.
        if (leaf.op() == Op.IS_NULL) {
            return Tri.of(actual == null);
        }
        if (leaf.op() == Op.IS_NOT_NULL) {
            return Tri.of(actual != null);
        }

        // Giá trị null thì không so được với gì. Phải kiểm trước các luật về tập rỗng bên dưới.
        if (actual == null) {
            return Tri.UNKNOWN;
        }

        Object expected = operand(leaf, principal);
        if (expected == null) {
            return Tri.UNKNOWN;
        }

        return switch (leaf.op()) {
            case EQ -> Tri.of(equals(actual, expected));
            case NE -> Tri.of(!equals(actual, expected));
            case IN -> contains(expected, actual);
            case NOT_IN -> contains(expected, actual).negate();
            case LT -> compare(actual, expected, result -> result < 0);
            case LTE -> compare(actual, expected, result -> result <= 0);
            case GT -> compare(actual, expected, result -> result > 0);
            case GTE -> compare(actual, expected, result -> result >= 0);
            case LIKE -> Tri.of(like(actual, expected));
            case NOT_LIKE -> Tri.of(!like(actual, expected));
            // BETWEEN đã được trình biên dịch tách ra, hai phép hỏi null đã xử lý ở trên.
            case BETWEEN, IS_NULL, IS_NOT_NULL -> throw new IllegalStateException(
                    "Unhandled operator " + leaf.op());
        };
    }

    /** Giá trị mà điều kiện hỏi tới. Cột liên kết thì lấy id của đối tượng liên kết, liên kết null trả về null. */
    private Object read(Object entity, FieldDescriptor field) {
        BeanWrapper wrapper = PropertyAccessorFactory.forBeanPropertyAccess(entity);
        Object value = wrapper.getPropertyValue(field.attribute());

        if (field.kind() != FieldDescriptor.Kind.REFERENCE || value == null) {
            return value;
        }
        return PropertyAccessorFactory.forBeanPropertyAccess(value).getPropertyValue("id");
    }

    private Object operand(ScopePlan.Leaf leaf, RowLevelPrincipal principal) {
        return switch (leaf.operand()) {
            case ScopePlan.Operand.None ignored -> null;
            case ScopePlan.Operand.Literal literal -> literal.value();
            case ScopePlan.Operand.Literals literals -> literals.values();
            case ScopePlan.Operand.Context context -> context.provider().resolve(principal);
        };
    }

    /** Kiểm thuộc tập. Tập rỗng thì {@code in} sai và {@code notIn} đúng, giống bên SQL. Cột null đã bị loại ở trên. */
    private Tri contains(Object expected, Object actual) {
        Collection<?> values = expected instanceof Collection<?> collection ? collection : List.of(expected);
        if (values.isEmpty()) {
            return Tri.FALSE;
        }
        for (Object candidate : values) {
            if (equals(actual, candidate)) {
                return Tri.TRUE;
            }
        }
        return Tri.FALSE;
    }

    /** So bằng không phụ thuộc kiểu số, vì {@code Long} và {@code Integer} cùng giá trị vẫn bằng nhau trong SQL. */
    private boolean equals(Object left, Object right) {
        if (left instanceof Number a && right instanceof Number b) {
            return decimal(a).compareTo(decimal(b)) == 0;
        }
        return Objects.equals(left, right);
    }

    private Tri compare(Object actual, Object expected, java.util.function.IntPredicate accept) {
        if (actual instanceof Number a && expected instanceof Number b) {
            return Tri.of(accept.test(decimal(a).compareTo(decimal(b))));
        }
        if (actual instanceof Comparable<?> && actual.getClass().isInstance(expected)) {
            @SuppressWarnings("unchecked")
            Comparable<Object> comparable = (Comparable<Object>) actual;
            return Tri.of(accept.test(comparable.compareTo(expected)));
        }
        // Hai giá trị không so thứ tự được thì trả UNKNOWN, tức là từ chối.
        return Tri.UNKNOWN;
    }

    private boolean like(Object actual, Object expected) {
        return actual.toString().toLowerCase(Locale.ROOT)
                .contains(expected.toString().toLowerCase(Locale.ROOT));
    }

    private static BigDecimal decimal(Number number) {
        return number instanceof BigDecimal value ? value : new BigDecimal(number.toString());
    }
}
