package com.g123.sfems.module.school.voucher;

import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.springframework.data.jpa.domain.Specification;

/**
 * Các mảnh bộ lọc mọi danh sách phiếu đều cần: chữ, trạng thái, bước duyệt,
 * ngày. Mỗi loại phiếu ghép chúng với các trường riêng của nó.
 *
 * <p>Giá trị không đọc được (một trạng thái lạ, một ngày sai định dạng) là một
 * câu hỏi hợp lệ có câu trả lời rỗng, không phải lỗi 400: lỗi thì bảng trống
 * TRẮNG, rỗng thì bảng nói "không có phiếu nào".
 */
public final class VoucherSpecs {

    private VoucherSpecs() {
    }

    /**
     * Bộ lọc chung của mọi phiếu, hoặc {@code null} nếu trường lọc không phải
     * trường chung — để service từng loại phiếu xử lý tiếp.
     */
    public static <T> Specification<T> common(ListParams.Criterion criterion) {
        return switch (criterion.field()) {
            case "code" -> text("code", criterion);
            case "status" -> status(criterion);
            case "approvalStep" -> step(criterion);
            default -> null;
        };
    }

    public static <T> Specification<T> text(String attribute, ListParams.Criterion criterion) {
        String value = criterion.value();
        return switch (criterion.operator()) {
            case LIKE -> (root, query, cb) ->
                    ListParams.foldedLike(cb, root.get(attribute), value);
            case NE -> (root, query, cb) -> cb.notEqual(root.get(attribute), value);
            default -> (root, query, cb) -> cb.equal(root.get(attribute), value);
        };
    }

    public static <T> Specification<T> status(ListParams.Criterion criterion) {
        VoucherStatus status;
        try {
            status = VoucherStatus.valueOf(criterion.value().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return never();
        }
        return criterion.operator() == ListParams.Operator.NE
                ? (root, query, cb) -> cb.notEqual(root.get("status"), status)
                : (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static <T> Specification<T> step(ListParams.Criterion criterion) {
        ApprovalStep step;
        try {
            step = ApprovalStep.valueOf(criterion.value().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return never();
        }
        return (root, query, cb) -> cb.equal(root.get("approvalStep"), step);
    }

    public static <T> Specification<T> date(String attribute, ListParams.Criterion criterion) {
        LocalDate value;
        try {
            value = LocalDate.parse(criterion.value().trim());
        } catch (DateTimeParseException e) {
            return never();
        }
        return switch (criterion.operator()) {
            case GTE -> (root, query, cb) -> cb.greaterThanOrEqualTo(root.get(attribute), value);
            case LTE -> (root, query, cb) -> cb.lessThanOrEqualTo(root.get(attribute), value);
            case NE -> (root, query, cb) -> cb.notEqual(root.get(attribute), value);
            default -> (root, query, cb) -> cb.equal(root.get(attribute), value);
        };
    }

    public static <T> Specification<T> never() {
        return (root, query, cb) -> cb.disjunction();
    }

    /**
     * {@code schoolYear.id} của danh sách phiếu — năm học đang làm việc trên header; {@code null} khi không lọc. Đang xem
     * "Chờ tôi duyệt" thì bỏ qua: việc chờ duyệt của năm cũ không được khuất sau ô năm học.
     */
    public static Long schoolYearId(ListParams params) {
        if (awaitingMe(params)) {
            return null;
        }
        for (ListParams.Criterion c : params.filters()) {
            if (c.field().equals("schoolYear.id") && c.value() != null) {
                try {
                    return Long.valueOf(c.value().trim());
                } catch (NumberFormatException e) {
                    return -1L;
                }
            }
        }
        return null;
    }

    /** Ngày thuộc năm học: từ ngày khai giảng tới trước ngày khai giảng năm sau (tháng hè thuộc năm vừa qua). */
    public static Predicate inSchoolYear(CriteriaQuery<?> query, CriteriaBuilder cb, Expression<LocalDate> date, Long yearId) {
        Subquery<Long> year = query.subquery(Long.class);
        Root<SchoolYear> y = year.from(SchoolYear.class);
        Subquery<LocalDate> next = year.subquery(LocalDate.class);
        Root<SchoolYear> n = next.from(SchoolYear.class);
        next.select(cb.least(n.<LocalDate>get("startDate")))
                .where(cb.greaterThan(n.<LocalDate>get("startDate"), y.<LocalDate>get("startDate")));
        year.select(y.get("id")).where(cb.equal(y.get("id"), yearId),
                cb.greaterThanOrEqualTo(date, y.<LocalDate>get("startDate")),
                cb.lessThan(date, cb.coalesce(next, LocalDate.of(9999, 1, 1))));
        return cb.exists(year);
    }

    /** {@code ?awaiting=me}: chỉ phiếu đang chờ chính người gọi duyệt. */
    public static boolean awaitingMe(ListParams params) {
        return params.filters().stream()
                .anyMatch(c -> c.field().equals("awaiting") && "me".equalsIgnoreCase(c.value()));
    }
}
