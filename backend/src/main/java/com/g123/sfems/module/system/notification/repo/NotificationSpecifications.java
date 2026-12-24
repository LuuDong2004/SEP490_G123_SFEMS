package com.g123.sfems.module.system.notification.repo;

import com.g123.sfems.domain.system.notification.Notification;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.shared.web.ListParams;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/**
 * Đổi tham số lọc trên URL thành điều kiện JPA, bỏ qua trường không biết. Không nhận bộ lọc người nhận, vì
 * {@code NotificationService} luôn tự giới hạn theo người gọi.
 */
public final class NotificationSpecifications {

    private NotificationSpecifications() {
    }

    public static Specification<Notification> from(ListParams params) {
        List<Specification<Notification>> specs = new ArrayList<>();

        for (ListParams.Criterion criterion : params.filters()) {
            Specification<Notification> spec = switch (criterion.field()) {
                case "id" -> idSpec(criterion);
                case "level" -> levelSpec(criterion);
                case "read" -> readSpec(criterion);
                case "title" -> titleSpec(criterion);
                default -> null;
            };
            if (spec != null) {
                specs.add(spec);
            }
        }

        // `q` là ô tìm nhanh trên cả tiêu đề và nội dung.
        params.search().ifPresent(term -> specs.add((root, query, cb) -> cb.or(
                ListParams.foldedLike(cb, root.get("title"), term),
                ListParams.foldedLike(cb, root.get("body"), term))));

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            specs.add((root, query, cb) -> root.get("id").in(ids));
        }

        return Specification.allOf(specs);
    }

    private static Specification<Notification> idSpec(ListParams.Criterion criterion) {
        Long id = parseId(criterion.value());
        if (id == null) {
            return (root, query, cb) -> cb.disjunction();
        }
        return switch (criterion.operator()) {
            case EQ, LIKE -> (root, query, cb) -> cb.equal(root.get("id"), id);
            case NE -> (root, query, cb) -> cb.notEqual(root.get("id"), id);
            case GTE -> (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("id"), id);
            case LTE -> (root, query, cb) -> cb.lessThanOrEqualTo(root.get("id"), id);
        };
    }

    private static Specification<Notification> levelSpec(ListParams.Criterion criterion) {
        NotificationLevel level;
        try {
            level = NotificationLevel.valueOf(criterion.value().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            // Mức không tồn tại thì không khớp dòng nào. Bỏ qua bộ lọc sẽ trả về nhiều hơn người dùng yêu cầu.
            return (root, query, cb) -> cb.disjunction();
        }
        return switch (criterion.operator()) {
            case NE -> (root, query, cb) -> cb.notEqual(root.get("level"), level);
            default -> (root, query, cb) -> cb.equal(root.get("level"), level);
        };
    }

    /** Bộ lọc {@code read} là đúng/sai, còn cột lưu là thời điểm đọc. */
    private static Specification<Notification> readSpec(ListParams.Criterion criterion) {
        boolean read = Boolean.parseBoolean(criterion.value().trim());
        boolean wanted = criterion.operator() == ListParams.Operator.NE ? !read : read;
        return wanted
                ? (root, query, cb) -> cb.isNotNull(root.get("readAt"))
                : (root, query, cb) -> cb.isNull(root.get("readAt"));
    }

    private static Specification<Notification> titleSpec(ListParams.Criterion criterion) {
        String value = criterion.value();
        return switch (criterion.operator()) {
            case LIKE -> (root, query, cb) ->
                    ListParams.foldedLike(cb, root.get("title"), value);
            case NE -> (root, query, cb) -> cb.notEqual(root.get("title"), value);
            default -> (root, query, cb) -> cb.equal(root.get("title"), value);
        };
    }

    private static Long parseId(String value) {
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
