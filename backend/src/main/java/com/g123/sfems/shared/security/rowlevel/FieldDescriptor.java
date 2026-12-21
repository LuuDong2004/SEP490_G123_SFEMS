package com.g123.sfems.shared.security.rowlevel;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Một trường mà chính sách được dùng, khai ở {@link RowLevelPolicySet#fields()}, tách khỏi entity để cột mới không tự
 * động dùng được trong chính sách.
 * {@code type} để kiểm và ép kiểu giá trị khi lưu chính sách, {@code nullable} quyết định {@code isNull} có hợp lệ không,
 * {@code kind} quyết định dạng SQL sinh ra.
 *
 * <p>Tham chiếu {@code reference("department", Department.class)} viết trong chính sách là {@code department.id}. Chỉ so
 * được theo id, điều kiện phức tạp hơn thì viết bằng {@code Specification} trong code.
 */
public record FieldDescriptor(
        String path,
        Class<?> type,
        boolean nullable,
        Kind kind,
        Set<Op> operators) {

    public enum Kind {
        /** Cột của chính entity. */
        COLUMN,
        /** Quan hệ to-one, viết là {@code name.id}, sinh ra {@code EXISTS}. */
        REFERENCE,
        /** Khoá chính của entity. */
        ID
    }

    public FieldDescriptor {
        operators = Set.copyOf(operators);
    }

    /** Tên thuộc tính trên entity. */
    public String attribute() {
        return path;
    }

    /** Cách viết trong chính sách: {@code status} hoặc {@code department.id}. */
    public String policyPath() {
        return kind == Kind.REFERENCE ? path + ".id" : path;
    }

    /** Kiểu mà giá trị được ép về, tham chiếu so theo id nên là {@code Long}. */
    public Class<?> comparableType() {
        return kind == Kind.REFERENCE ? Long.class : type;
    }

    /** Cột cho phép rỗng. */
    public static FieldDescriptor column(String path, Class<?> type) {
        return column(path, type, true);
    }

    public static FieldDescriptor column(String path, Class<?> type, boolean nullable) {
        return new FieldDescriptor(path, type, nullable, Kind.COLUMN, operatorsFor(type, nullable));
    }

    /**
     * Quan hệ to-one. Luôn coi là cho phép rỗng, để chính sách vẫn đúng nếu sau này cột khoá ngoại bỏ {@code NOT NULL}.
     */
    public static FieldDescriptor reference(String path, Class<?> target) {
        return new FieldDescriptor(path, target, true, Kind.REFERENCE, operatorsFor(Long.class, true));
    }

    /** Khoá chính, không bao giờ rỗng. */
    public static FieldDescriptor id(String path) {
        return new FieldDescriptor(path, Long.class, false, Kind.ID, operatorsFor(Long.class, false));
    }

    /** Các phép so hợp lệ với một kiểu. Không cho so lớn / nhỏ trên enum, vì database sẽ so theo tên chữ cái. */
    private static Set<Op> operatorsFor(Class<?> type, boolean nullable) {
        EnumSet<Op> ops = EnumSet.of(Op.EQ, Op.NE, Op.IN, Op.NOT_IN);

        if (CharSequence.class.isAssignableFrom(type)) {
            ops.add(Op.LIKE);
            ops.add(Op.NOT_LIKE);
        }
        if (isOrdered(type)) {
            ops.add(Op.LT);
            ops.add(Op.LTE);
            ops.add(Op.GT);
            ops.add(Op.GTE);
            ops.add(Op.BETWEEN);
        }
        if (nullable) {
            ops.add(Op.IS_NULL);
            ops.add(Op.IS_NOT_NULL);
        }
        return Set.copyOf(ops);
    }

    private static boolean isOrdered(Class<?> type) {
        return Number.class.isAssignableFrom(type)
                || type == LocalDate.class
                || type == LocalDateTime.class
                || type == Instant.class;
    }
}
