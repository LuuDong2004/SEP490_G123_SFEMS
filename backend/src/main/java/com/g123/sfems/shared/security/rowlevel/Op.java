package com.g123.sfems.shared.security.rowlevel;

import java.util.Locale;
import java.util.Map;

/**
 * Các phép so mà chính sách phân quyền dòng dùng được. {@link #negate()} để {@code PolicyCompiler} đẩy {@code not} xuống
 * từng điều kiện lá, lý do xem {@code ScopePlan}.
 */
public enum Op {

    EQ("eq", 1),
    NE("ne", 1),
    IN("in", -1),
    NOT_IN("notIn", -1),
    LT("lt", 1),
    LTE("lte", 1),
    GT("gt", 1),
    GTE("gte", 1),
    /** Bộ biên dịch đổi thành {@code all[gte, lte]} nên các bước sau không gặp giá trị này. */
    BETWEEN("between", 2),
    LIKE("like", 1),
    NOT_LIKE("notLike", 1),
    IS_NULL("isNull", 0),
    IS_NOT_NULL("isNotNull", 0);

    private static final Map<Op, Op> NEGATIONS = Map.ofEntries(
            Map.entry(EQ, NE),
            Map.entry(NE, EQ),
            Map.entry(IN, NOT_IN),
            Map.entry(NOT_IN, IN),
            Map.entry(LT, GTE),
            Map.entry(GTE, LT),
            Map.entry(LTE, GT),
            Map.entry(GT, LTE),
            Map.entry(LIKE, NOT_LIKE),
            Map.entry(NOT_LIKE, LIKE),
            Map.entry(IS_NULL, IS_NOT_NULL),
            Map.entry(IS_NOT_NULL, IS_NULL));

    private final String code;
    private final int arity;

    Op(String code, int arity) {
        this.code = code;
        this.arity = arity;
    }

    /** Dạng viết trong JSON của chính sách. */
    public String code() {
        return code;
    }

    /** Số toán hạng, {@code -1} là một tập có kích thước bất kỳ. */
    public int arity() {
        return arity;
    }

    /** Phép so không có {@code value}. */
    public boolean isNullary() {
        return arity == 0;
    }

    public boolean isSetValued() {
        return arity < 0;
    }

    /**
     * Phép so ngược lại.
     *
     * @throws IllegalStateException với {@link #BETWEEN}, vì bộ biên dịch phải đổi nó từ trước
     */
    public Op negate() {
        Op negated = NEGATIONS.get(this);
        if (negated == null) {
            throw new IllegalStateException(
                    "between must be expanded to all[gte, lte] before a not can be pushed into it");
        }
        return negated;
    }

    /** Đọc từ dạng JSON, chỉ chữ cái đầu không phân biệt hoa thường: {@code notIn}, không phải {@code notin}. */
    public static Op from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("An operator is required");
        }
        String trimmed = value.trim();
        for (Op candidate : values()) {
            if (candidate.code.equalsIgnoreCase(trimmed)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException(
                "Unknown operator \"%s\"".formatted(trimmed.toLowerCase(Locale.ROOT)));
    }
}
