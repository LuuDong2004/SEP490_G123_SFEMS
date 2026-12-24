package com.g123.sfems.module.school.intake;

import jakarta.persistence.criteria.JoinType;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.module.school.voucher.VoucherSpecs;
import com.g123.sfems.shared.web.ListParams;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/** Bộ lọc danh sách phiếu ghi tăng. Tham số lạ thì bỏ qua, không báo lỗi. */
final class EquipmentIntakeSpecifications {

    private EquipmentIntakeSpecifications() {
    }

    static Specification<EquipmentIntake> from(ListParams params) {
        List<Specification<EquipmentIntake>> specs = new ArrayList<>();

        for (ListParams.Criterion criterion : params.filters()) {
            Specification<EquipmentIntake> spec = VoucherSpecs.common(criterion);
            if (spec == null) {
                spec = switch (criterion.field()) {
                    case "documentNo" -> VoucherSpecs.text("documentNo", criterion);
                    case "supplier" -> VoucherSpecs.text("supplier", criterion);
                    case "intakeDate" -> VoucherSpecs.date("intakeDate", criterion);
                    default -> null;
                };
            }
            if (spec != null) {
                specs.add(spec);
            }
        }

        // Phiếu cũ chưa gắn năm học thì lọc theo ngày ghi tăng.
        Long yearId = VoucherSpecs.schoolYearId(params);
        if (yearId != null) {
            specs.add((root, query, cb) -> {
                var year = root.join("schoolYear", JoinType.LEFT);
                return cb.or(cb.equal(year.get("id"), yearId),
                        cb.and(cb.isNull(year.get("id")), VoucherSpecs.inSchoolYear(query, cb, root.get("intakeDate"), yearId)));
            });
        }

        params.search().ifPresent(term -> specs.add((root, query, cb) -> {
            return cb.or(
                    ListParams.foldedLike(cb, root.get("code"), term),
                    ListParams.foldedLike(cb, root.get("documentNo"), term),
                    ListParams.foldedLike(cb, root.get("supplier"), term));
        }));

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            specs.add((root, query, cb) -> root.get("id").in(ids));
        }

        return Specification.allOf(specs);
    }
}
