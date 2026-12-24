package com.g123.sfems.shared.security.rowlevel;

import java.util.List;

/**
 * Điều kiện của chính sách phân quyền dòng như lưu trong database.
 *
 * <pre>
 * Node  := { "all": [Node...] }          // AND
 * | { "any": [Node...] }          // OR
 * | { "not": Node }
 * | Leaf
 * Leaf  := { "field": path, "op": operator, "value": Value? }
 * Value := { "lit": &lt;JSON constant&gt; } | { "ctx": &lt;registered key&gt; }
 * </pre>
 *
 * <p>{@code {"all": []}} luôn đúng, tức toàn bộ dữ liệu.
 * {@code PolicyCompiler} kiểm tra và đổi cây này thành {@code ScopePlan} trước khi dùng.
 */
public sealed interface ScopeTree {

    /** AND, rỗng là luôn đúng. */
    record All(List<ScopeTree> nodes) implements ScopeTree {
        public All {
            nodes = List.copyOf(nodes);
        }
    }

    /** OR, rỗng là không dòng nào. */
    record Any(List<ScopeTree> nodes) implements ScopeTree {
        public Any {
            nodes = List.copyOf(nodes);
        }
    }

    /** Phủ định, bộ biên dịch sẽ đẩy xuống từng điều kiện lá. */
    record Not(ScopeTree node) implements ScopeTree {
    }

    /**
     * Một phép so.
     *
     * @param value {@code null} với {@code isNull} và {@code isNotNull}
     */
    record Leaf(String field, Op op, Value value) implements ScopeTree {
    }

    /** Vế phải của phép so. */
    sealed interface Value {

        /** Giá trị cố định, được ép về kiểu của trường khi lưu chính sách. */
        record Lit(Object value) implements Value {
        }

        /** Khoá ngữ cảnh, lấy giá trị theo từng request từ {@link RowLevelPrincipal}. */
        record Ctx(String key) implements Value {
        }
    }

    /** Cây rỗng, luôn đúng. */
    static ScopeTree unrestricted() {
        return new All(List.of());
    }
}
