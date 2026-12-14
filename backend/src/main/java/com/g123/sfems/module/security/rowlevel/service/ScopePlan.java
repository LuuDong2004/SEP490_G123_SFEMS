package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.Op;
import com.g123.sfems.shared.security.rowlevel.RowLevelContextProvider;
import com.g123.sfems.shared.security.rowlevel.ScopeTree;
import java.util.List;
import java.util.stream.Collectors;

/**
 * {@link ScopeTree} sau khi {@code PolicyCompiler} xử lý: cột đã đối chiếu, giá trị đã đúng kiểu, không còn nút {@code not}.
 *
 * <p>Phải đẩy {@code not} vào trong vì điều kiện trên liên kết biên dịch thành {@code EXISTS}, mà {@code EXISTS} không bao giờ
 * ra UNKNOWN. Nếu để {@code not} ở ngoài:
 * <pre>
 *   NOT EXISTS (SELECT 1 FROM departments d WHERE d.id = t.department_id AND d.id = ?)
 * </pre>
 * thì dòng có {@code department_id} null lại được chấp nhận, trong khi luật ba giá trị phải từ chối. Đẩy vào trong thì đúng:
 * <pre>
 *   EXISTS (SELECT 1 FROM departments d WHERE d.id = t.department_id AND d.id &lt;&gt; ?)
 * </pre>
 */
public sealed interface ScopePlan {

    /** Và. Rỗng là đúng, tức là thấy hết. */
    record All(List<ScopePlan> nodes) implements ScopePlan {
        public All {
            nodes = List.copyOf(nodes);
        }
    }

    /** Hoặc. Rỗng là sai, tức là không thấy dòng nào. */
    record Any(List<ScopePlan> nodes) implements ScopePlan {
        public Any {
            nodes = List.copyOf(nodes);
        }
    }

    /** Một phép so. */
    record Leaf(FieldDescriptor field, Op op, Operand operand) implements ScopePlan {
    }

    /** Vế phải của phép so. */
    sealed interface Operand {

        /** Một hằng số, đã đúng kiểu của cột. */
        record Literal(Object value) implements Operand {
        }

        /** Tập hằng số, cho {@code in} và {@code notIn}. */
        record Literals(List<Object> values) implements Operand {
        }

        /** Khoá ngữ cảnh, gắn với bean trả giá trị. */
        record Context(RowLevelContextProvider provider) implements Operand {
        }

        /** Không có vế phải, cho {@code isNull} và {@code isNotNull}. */
        record None() implements Operand {
        }
    }

    /** Thấy mọi dòng. */
    static ScopePlan unrestricted() {
        return new All(List.of());
    }

    /** Không thấy dòng nào. */
    static ScopePlan nothing() {
        return new Any(List.of());
    }

    /** Điều kiện này chấp nhận mọi dòng mà không cần xét. */
    default boolean isUnrestricted() {
        return this instanceof All all && all.nodes().isEmpty();
    }

    /** Dạng dễ đọc cho {@code /explain}. Lấy từ bản đã biên dịch nên đúng với điều kiện thật sự chạy. */
    default String describe() {
        return switch (this) {
            case All all -> all.nodes().isEmpty()
                    ? "everything"
                    : all.nodes().stream().map(ScopePlan::describe)
                            .collect(Collectors.joining(" AND ", "(", ")"));
            case Any any -> any.nodes().isEmpty()
                    ? "nothing"
                    : any.nodes().stream().map(ScopePlan::describe)
                            .collect(Collectors.joining(" OR ", "(", ")"));
            case Leaf leaf -> "%s %s%s".formatted(
                    leaf.field().policyPath(),
                    leaf.op().code(),
                    switch (leaf.operand()) {
                        case Operand.None ignored -> "";
                        case Operand.Literal literal -> " " + literal.value();
                        case Operand.Literals literals -> " " + literals.values();
                        case Operand.Context context -> " " + context.provider().key();
                    });
        };
    }
}
