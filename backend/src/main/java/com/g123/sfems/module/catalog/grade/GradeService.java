package com.g123.sfems.module.catalog.grade;

import com.g123.sfems.module.organization.school.service.CallerSchoolLevel;

import com.g123.sfems.domain.catalog.grade.Grade;
import com.g123.sfems.module.catalog.base.CatalogService;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.educationlevel.service.EducationLevelService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/** Khối lớp. Phần chung ở {@link CatalogService}, lớp này gán mã dạy học và cấp học. */
@Service
public class GradeService extends CatalogService<Grade, GradeRequest, GradePatchRequest> {

    @Override
    protected boolean codeLocked() {
        return true;
    }

    private final EducationLevelService educationLevels;
    private final CallerSchoolLevel callerLevel;
    private final GradeRepository grades;

    public GradeService(
            GradeRepository repository,
            RowLevelSecurity rowLevel,
            EducationLevelService educationLevels,
            CallerSchoolLevel callerLevel) {
        super(repository, rowLevel, Grade.class, Grade::new, "Khối lớp");
        this.educationLevels = educationLevels;
        this.callerLevel = callerLevel;
        this.grades = repository;
    }

    @Override
    protected void applyCreate(Grade item, GradeRequest request) {
        item.setTeachingCode(blankToNull(request.teachingCode()));
        IdRef level = request.educationLevel();
        // Bắt buộc có cấp học, vì trường chỉ thấy khối lớp đúng cấp của mình.
        if (level == null || level.id() == null) {
            throw new FieldValidationException("educationLevel", "Vui lòng chọn cấp học");
        }
        item.setEducationLevel(educationLevels.get(level.id()));
        requireNameFreeInLevel(item, null);
    }

    @Override
    protected void applyUpdate(Grade item, GradePatchRequest request) {
        if (request.teachingCode() != null) {
            item.setTeachingCode(blankToNull(request.teachingCode()));
        }
        // Không gửi là để nguyên. Gửi id null thì báo lỗi vì cấp học bắt buộc.
        IdRef level = request.educationLevel();
        if (level != null) {
            if (level.id() == null) {
                throw new FieldValidationException("educationLevel", "Vui lòng chọn cấp học");
            }
            item.setEducationLevel(educationLevels.get(level.id()));
        }
        if (request.name() != null || level != null) {
            requireNameFreeInLevel(item, item.getId());
        }
    }

    /** Tên khối không được trùng trong cùng một cấp học. */
    private void requireNameFreeInLevel(Grade item, Long selfId) {
        if (item.getEducationLevel() == null || item.getName() == null) {
            return;
        }
        // Câu báo theo MSG106, kèm mã của khối đã có.
        entityManager().createQuery("SELECT g.code FROM Grade g WHERE g.educationLevel.id = :lv"
                        + " AND lower(g.name) = lower(:name) AND g.id <> :self", String.class)
                .setParameter("lv", item.getEducationLevel().getId()).setParameter("name", item.getName())
                .setParameter("self", selfId == null ? -1L : selfId).setMaxResults(1).getResultList().stream()
                .findFirst().ifPresent(code -> {
                    throw new FieldValidationException("name",
                            "Khối lớp tên \"%s\" đã có (mã %s) — đặt tên khác hoặc dùng lại mục đó"
                                    .formatted(item.getName(), code));
                });
    }

    @Override
    protected Specification<Grade> extraFilters(ListParams params) {
        Specification<Grade> byParam = CatalogSpecifications.referenceFilter(params, "educationLevel");
        // Tài khoản trường chỉ thấy khối lớp của cấp học trường mình.
        Long levelId = callerLevel.educationLevelId();
        return levelId == null ? byParam
                : byParam.and((root, q, cb) -> cb.equal(root.get("educationLevel").get("id"), levelId));
    }
}
