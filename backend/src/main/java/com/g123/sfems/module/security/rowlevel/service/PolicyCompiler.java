package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.Op;
import com.g123.sfems.shared.security.rowlevel.PolicyValidationException;
import com.g123.sfems.shared.security.rowlevel.RowLevelContextProvider;
import com.g123.sfems.shared.security.rowlevel.ScopeTree;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Biên dịch cây điều kiện {@link ScopeTree} thành {@link ScopePlan}. Chạy khi lưu chính sách và khi nạp bộ nhớ đệm,
 * không chạy theo từng yêu cầu.
 *
 * <ol>
 *   <li>Tách {@code between} thành {@code all[gte, lte]}.</li>
 *   <li>Đẩy {@code not} xuống tận điều kiện lá, xem lý do ở {@link ScopePlan}.</li>
 *   <li>Đối chiếu cột và phép so với danh sách resource đã khai.</li>
 *   <li>Đổi giá trị sang đúng kiểu của cột và kiểm kiểu của khoá ngữ cảnh, để chính sách không bao giờ khớp bị từ chối
 *       ngay lúc lưu.</li>
 * </ol>
 */
@Component
public class PolicyCompiler {

    private final RowLevelRegistry registry;

    public PolicyCompiler(RowLevelRegistry registry) {
        this.registry = registry;
    }

    /**
     * Biên dịch điều kiện đọc của một chính sách.
     *
     * @throws PolicyValidationException kèm vị trí nút sai
     */
    public ScopePlan compile(RowLevelRegistry.Managed resource, Action action, ScopeTree tree) {
        return node(tree, resource, action, false, false, "scope");
    }

    /**
     * Biên dịch điều kiện sau khi ghi. Chỉ ở đây mới cấm các cột
     * {@link com.g123.sfems.shared.security.rowlevel.RowLevelPolicySet#notCheckSafe()}, vì dòng mới tạo chưa có giá trị ở các
     * cột đó cho tới khi lưu xong.
     */
    public ScopePlan compileCheck(RowLevelRegistry.Managed resource, Action action, ScopeTree tree) {
        return node(tree, resource, action, false, true, "checkScope");
    }

    /**
     * Biên dịch một nút.
     *
     * @param negated nút nằm trong số lẻ lần {@code not}. Truyền cờ này xuống nên kết quả không còn nút {@code not} nào
     */
    private ScopePlan node(
            ScopeTree tree,
            RowLevelRegistry.Managed resource,
            Action action,
            boolean negated,
            boolean checkClause,
            String at) {

        return switch (tree) {
            case ScopeTree.Not not -> node(not.node(), resource, action, !negated, checkClause, at + ".not");

            // De Morgan: dưới phép phủ định thì all thành any và any thành all.
            case ScopeTree.All all -> {
                List<ScopePlan> nodes = children(all.nodes(), resource, action, negated, checkClause, at + ".all");
                yield negated ? new ScopePlan.Any(nodes) : new ScopePlan.All(nodes);
            }
            case ScopeTree.Any any -> {
                List<ScopePlan> nodes = children(any.nodes(), resource, action, negated, checkClause, at + ".any");
                yield negated ? new ScopePlan.All(nodes) : new ScopePlan.Any(nodes);
            }

            case ScopeTree.Leaf leaf -> leaf(leaf, resource, action, negated, checkClause, at);
        };
    }

    private List<ScopePlan> children(
            List<ScopeTree> nodes,
            RowLevelRegistry.Managed resource,
            Action action,
            boolean negated,
            boolean checkClause,
            String at) {

        List<ScopePlan> compiled = new ArrayList<>(nodes.size());
        for (int i = 0; i < nodes.size(); i++) {
            compiled.add(node(nodes.get(i), resource, action, negated, checkClause, "%s[%d]".formatted(at, i)));
        }
        return compiled;
    }

    private ScopePlan leaf(
            ScopeTree.Leaf leaf,
            RowLevelRegistry.Managed resource,
            Action action,
            boolean negated,
            boolean checkClause,
            String at) {

        FieldDescriptor field = resource.fields().get(leaf.field());
        if (field == null) {
            throw new PolicyValidationException(at + ".field", """
                    "%s" is not a field %s policies may use. Available: %s"""
                    .formatted(leaf.field(), resource.resource(), String.join(", ", resource.fields().keySet())));
        }

        // Cột này chỉ có giá trị sau khi lưu, nên chính sách ghi dùng nó sẽ từ chối mọi dòng mới. Báo lỗi ngay ở đây.
        if (checkClause && action == Action.WRITE
                && resource.policySet().notCheckSafe().contains(field.attribute())) {
            throw new PolicyValidationException(at + ".field", """
                    "%s" cannot be used in a write policy: its value only exists once the row has been \
                    saved, so the check would refuse every new record"""
                    .formatted(leaf.field()));
        }

        if (!field.operators().contains(leaf.op())) {
            throw new PolicyValidationException(at + ".op", """
                    "%s" does not support %s. Available: %s"""
                    .formatted(leaf.field(), leaf.op().code(), operatorNames(field)));
        }

        // Tách trước khi phủ định để not(between) thành any[lt, gt].
        if (leaf.op() == Op.BETWEEN) {
            return between(leaf, field, negated, at);
        }

        Op op = negated ? leaf.op().negate() : leaf.op();
        return new ScopePlan.Leaf(field, op, operand(leaf.value(), field, op, at + ".value"));
    }

    private ScopePlan between(ScopeTree.Leaf leaf, FieldDescriptor field, boolean negated, String at) {
        List<?> bounds = bounds(leaf.value(), at + ".value");

        ScopePlan lower = new ScopePlan.Leaf(
                field,
                negated ? Op.LT : Op.GTE,
                new ScopePlan.Operand.Literal(coerce(bounds.get(0), field, at + ".value[0]")));
        ScopePlan upper = new ScopePlan.Leaf(
                field,
                negated ? Op.GT : Op.LTE,
                new ScopePlan.Operand.Literal(coerce(bounds.get(1), field, at + ".value[1]")));

        return negated ? new ScopePlan.Any(List.of(lower, upper)) : new ScopePlan.All(List.of(lower, upper));
    }

    private List<?> bounds(ScopeTree.Value value, String at) {
        if (!(value instanceof ScopeTree.Value.Lit lit) || !(lit.value() instanceof List<?> list)) {
            throw new PolicyValidationException(at, "between needs two literal bounds");
        }
        if (list.size() != 2) {
            throw new PolicyValidationException(at, "between needs exactly two bounds, not " + list.size());
        }
        return list;
    }

    private ScopePlan.Operand operand(ScopeTree.Value value, FieldDescriptor field, Op op, String at) {
        if (op.isNullary()) {
            return new ScopePlan.Operand.None();
        }
        if (value == null) {
            throw new PolicyValidationException(at, "%s needs a value".formatted(op.code()));
        }

        return switch (value) {
            case ScopeTree.Value.Ctx ctx -> context(ctx, field, op, at);
            case ScopeTree.Value.Lit lit -> literal(lit, field, op, at);
        };
    }

    private ScopePlan.Operand context(ScopeTree.Value.Ctx ctx, FieldDescriptor field, Op op, String at) {
        RowLevelContextProvider provider = registry.contextProvider(ctx.key())
                .orElseThrow(() -> new PolicyValidationException(at + ".ctx", """
                        "%s" is not a registered context key. Available: %s"""
                        .formatted(ctx.key(), String.join(", ", keys()))));

        // Kiểm kiểu khi lưu. Để tới lúc chạy thì điều kiện không bao giờ khớp mà không có lỗi nào.
        if (!compatible(provider.type(), field.comparableType())) {
            throw new PolicyValidationException(at + ".ctx", """
                    "%s" yields %s, which cannot be compared with %s (%s)"""
                    .formatted(ctx.key(), provider.type().getSimpleName(),
                            field.policyPath(), field.comparableType().getSimpleName()));
        }
        if (op.isSetValued() != provider.isCollection()) {
            throw new PolicyValidationException(at + ".ctx", provider.isCollection()
                    ? "\"%s\" is a set, so it needs in or notIn".formatted(ctx.key())
                    : "\"%s\" is a single value, so it cannot be used with %s".formatted(ctx.key(), op.code()));
        }
        return new ScopePlan.Operand.Context(provider);
    }

    private ScopePlan.Operand literal(ScopeTree.Value.Lit lit, FieldDescriptor field, Op op, String at) {
        if (op.isSetValued()) {
            if (!(lit.value() instanceof List<?> list)) {
                throw new PolicyValidationException(at, "%s needs a list of values".formatted(op.code()));
            }
            List<Object> values = new ArrayList<>(list.size());
            for (int i = 0; i < list.size(); i++) {
                values.add(coerce(list.get(i), field, "%s[%d]".formatted(at, i)));
            }
            // Tập rỗng là hợp lệ: `in` không khớp dòng nào, `notIn` khớp mọi dòng có giá trị.
            return new ScopePlan.Operand.Literals(List.copyOf(values));
        }
        if (lit.value() instanceof List<?>) {
            throw new PolicyValidationException(at, "%s takes a single value".formatted(op.code()));
        }
        return new ScopePlan.Operand.Literal(coerce(lit.value(), field, at));
    }

    /** Đổi giá trị JSON sang đúng kiểu của cột. Không đổi được thì báo lỗi khi lưu chính sách. */
    private Object coerce(Object value, FieldDescriptor field, String at) {
        Class<?> type = field.comparableType();
        if (value == null) {
            throw new PolicyValidationException(at, "a literal cannot be null; use isNull instead");
        }

        try {
            if (type == Long.class || type == long.class) {
                return value instanceof Number number ? number.longValue() : Long.valueOf(value.toString().trim());
            }
            if (type == Integer.class || type == int.class) {
                return value instanceof Number number ? number.intValue() : Integer.valueOf(value.toString().trim());
            }
            if (type == Double.class || type == double.class) {
                return value instanceof Number number ? number.doubleValue() : Double.valueOf(value.toString().trim());
            }
            if (type == BigDecimal.class) {
                return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString().trim());
            }
            if (type == Boolean.class || type == boolean.class) {
                return value instanceof Boolean bool ? bool : Boolean.valueOf(value.toString().trim());
            }
            if (type == String.class) {
                return value.toString();
            }
            if (type.isEnum()) {
                return enumValue(type, value.toString().trim(), at);
            }
            if (type == LocalDate.class) {
                return LocalDate.parse(value.toString().trim());
            }
            if (type == LocalDateTime.class) {
                return LocalDateTime.parse(value.toString().trim());
            }
            if (type == Instant.class) {
                return Instant.parse(value.toString().trim());
            }
        } catch (NumberFormatException | DateTimeParseException e) {
            throw new PolicyValidationException(at, """
                    "%s" is not a valid %s for %s"""
                    .formatted(value, type.getSimpleName(), field.policyPath()));
        }

        throw new PolicyValidationException(at, """
                %s has the type %s, which policies cannot compare against"""
                .formatted(field.policyPath(), type.getSimpleName()));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object enumValue(Class<?> type, String value, String at) {
        try {
            return Enum.valueOf((Class<? extends Enum>) type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            List<String> names = new ArrayList<>();
            for (Object constant : type.getEnumConstants()) {
                names.add(((Enum<?>) constant).name());
            }
            throw new PolicyValidationException(at, """
                    "%s" is not one of %s""".formatted(value, String.join(", ", names)));
        }
    }

    /** Các kiểu số coi là tương thích với nhau, kiểu khác phải khớp. */
    private boolean compatible(Class<?> provided, Class<?> expected) {
        if (expected.isAssignableFrom(provided) || provided.isAssignableFrom(expected)) {
            return true;
        }
        return Number.class.isAssignableFrom(provided) && Number.class.isAssignableFrom(expected);
    }

    private List<String> keys() {
        return registry.contextProviders().stream().map(RowLevelContextProvider::key).toList();
    }

    private static String operatorNames(FieldDescriptor field) {
        return field.operators().stream().map(Op::code).sorted().reduce((a, b) -> a + ", " + b).orElse("none");
    }
}
