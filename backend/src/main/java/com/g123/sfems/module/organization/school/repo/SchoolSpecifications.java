package com.g123.sfems.module.organization.school.repo;

import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.criteria.JoinType;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/**
 * Dịch query string thành {@link Specification} cho trường.
 * Lọc theo tham chiếu phải dùng LEFT join, INNER join sẽ bỏ mất trường chưa gán cấp học hoặc cơ quan quản lý.
 */
public final class SchoolSpecifications {

    private SchoolSpecifications() {
    }

    public static Specification<School> from(ListParams params) {
        List<Specification<School>> specs = new ArrayList<>();

        for (ListParams.Criterion criterion : params.filters()) {
            Specification<School> spec = switch (criterion.field()) {
                case "id" -> idSpec(criterion);
                case "code" -> textSpec("code", criterion);
                case "name" -> textSpec("name", criterion);
                case "shortCode" -> textSpec("shortCode", criterion);
                case "moetCode" -> textSpec("moetCode", criterion);
                case "ward", "ward.id", "wardId" -> referenceSpec("ward", criterion);
                case "wardText" -> textSpec("wardText", criterion);
                case "district" -> textSpec("district", criterion);
                case "address" -> textSpec("address", criterion);
                case "status" -> statusSpec(criterion);
                case "departmentOfEducation.id", "departmentOfEducationId" ->
                        referenceSpec("departmentOfEducation", criterion);
                case "educationLevel.id", "educationLevelId" ->
                        referenceSpec("educationLevel", criterion);
                default -> null;
            };
            if (spec != null) {
                specs.add(spec);
            }
        }

        params.search().ifPresent(term -> specs.add((root, query, cb) -> {
            // Không phân biệt dấu: gõ "binh an" ra "Bình An".
            var byText = cb.or(
                    ListParams.foldedLike(cb, root.get("code"), term),
                    ListParams.foldedLike(cb, root.get("name"), term),
                    // LEFT join để trường chưa gán phường vẫn tìm được theo mã, tên.
                    ListParams.foldedLike(cb,
                            root.join("ward", jakarta.persistence.criteria.JoinType.LEFT).get("name"), term),
                    ListParams.foldedLike(cb, root.get("wardText"), term));
            Long id = parseLong(term);
            return id == null ? byText : cb.or(byText, cb.equal(root.get("id"), id));
        }));

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            specs.add((root, query, cb) -> root.get("id").in(ids));
        }

        return Specification.allOf(specs);
    }

    private static Specification<School> referenceSpec(
            String attribute, ListParams.Criterion criterion) {
        // Giá trị "null" là lọc các trường chưa gán, ví dụ nhánh "Chưa xác định" của cây cơ quan quản lý.
        if ("null".equalsIgnoreCase(criterion.value())) {
            return switch (criterion.operator()) {
                case NE -> (root, query, cb) -> cb.isNotNull(root.get(attribute));
                default -> (root, query, cb) -> cb.isNull(root.get(attribute));
            };
        }
        Long id = parseLong(criterion.value());
        if (id == null) {
            return never();
        }
        return switch (criterion.operator()) {
            case NE -> (root, query, cb) ->
                    cb.notEqual(root.join(attribute, JoinType.LEFT).get("id"), id);
            default -> (root, query, cb) ->
                    cb.equal(root.join(attribute, JoinType.LEFT).get("id"), id);
        };
    }

    private static Specification<School> idSpec(ListParams.Criterion criterion) {
        Long id = parseLong(criterion.value());
        if (id == null) {
            return never();
        }
        return switch (criterion.operator()) {
            case EQ, LIKE -> (root, query, cb) -> cb.equal(root.get("id"), id);
            case NE -> (root, query, cb) -> cb.notEqual(root.get("id"), id);
            case GTE -> (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("id"), id);
            case LTE -> (root, query, cb) -> cb.lessThanOrEqualTo(root.get("id"), id);
        };
    }

    private static Specification<School> textSpec(String attribute, ListParams.Criterion criterion) {
        String value = criterion.value();
        return switch (criterion.operator()) {
            case LIKE -> (root, query, cb) ->
                    ListParams.foldedLike(cb, root.get(attribute), value);
            case NE -> (root, query, cb) -> cb.notEqual(root.get(attribute), value);
            default -> (root, query, cb) -> cb.equal(root.get(attribute), value);
        };
    }

    private static Specification<School> statusSpec(ListParams.Criterion criterion) {
        OrgStatus status;
        try {
            status = OrgStatus.from(criterion.value());
        } catch (IllegalArgumentException e) {
            return never();
        }
        if (status == null) {
            return null;
        }
        return criterion.operator() == ListParams.Operator.NE
                ? (root, query, cb) -> cb.notEqual(root.get("status"), status)
                : (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    /** Điều kiện không dòng nào thoả. */
    private static Specification<School> never() {
        return (root, query, cb) -> cb.disjunction();
    }

    private static Long parseLong(String value) {
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
