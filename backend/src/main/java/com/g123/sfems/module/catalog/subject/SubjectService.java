package com.g123.sfems.module.catalog.subject;

import com.g123.sfems.module.organization.school.service.CallerSchoolLevel;

import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.domain.catalog.subject.Subject;
import com.g123.sfems.domain.catalog.subject.SubjectEducationLevel;
import com.g123.sfems.module.catalog.base.CatalogService;
import com.g123.sfems.module.catalog.educationlevel.service.EducationLevelService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/**
 * Môn học và danh sách cấp học dạy môn đó.
 * Danh sách cấp học sửa bằng so khớp: giữ dòng còn trong payload, gỡ dòng thừa, thêm dòng mới. Xoá hết rồi thêm lại sẽ
 * vấp unique index {@code (subject_id, education_level_id)} và làm mất id, thông tin người tạo của dòng cũ.
 */
@Service
public class SubjectService extends CatalogService<Subject, SubjectRequest, SubjectPatchRequest> {

    @Override
    protected boolean codeLocked() {
        return true;
    }

    private final EducationLevelService educationLevels;
    private final CallerSchoolLevel callerLevel;

    public SubjectService(
            SubjectRepository repository,
            RowLevelSecurity rowLevel,
            EducationLevelService educationLevels,
            CallerSchoolLevel callerLevel) {
        super(repository, rowLevel, Subject.class, Subject::new, "Môn học");
        this.educationLevels = educationLevels;
        this.callerLevel = callerLevel;
    }

    /** Mã môn ({@code code}) luôn bằng mã môn dạy học. Gán ở đây để ghi đè mã gửi lên hoặc mã do quy tắc cấp. */
    @Override
    protected void applyCreate(Subject item, SubjectRequest request) {
        String teachingCode = request.teachingCode().trim();
        item.setTeachingCode(teachingCode);
        item.setCode(teachingCode);
        if (request.educationLevels() != null) {
            syncLevels(item, request.educationLevels());
        }
    }

    @Override
    protected void applyUpdate(Subject item, SubjectPatchRequest request) {
        // code là bản sao của teachingCode nên sửa ô nào cũng là sửa mã môn dạy học.
        String teachingCode = request.teachingCode() != null
                ? request.teachingCode().trim()
                : request.code() != null ? request.code().trim() : null;
        if (teachingCode != null) {
            // Kiểm trước khi gán, vì truy vấn kiểm trùng làm Hibernate flush bản ghi đang sửa và mã trùng sẽ vấp
            // unique index trước khi kịp báo lỗi rõ ràng.
            if (!teachingCode.equals(item.getCode())) {
                findSameCode(item, teachingCode).ifPresent(existing -> {
                    if (!existing.getId().equals(item.getId())) {
                        throw new FieldValidationException("teachingCode",
                                "Mã môn dạy học %s đã có ở môn %s"
                                        .formatted(teachingCode, existing.getName()));
                    }
                });
            }
            item.setTeachingCode(teachingCode);
            item.setCode(teachingCode);
        }
        if (request.educationLevels() != null) {
            syncLevels(item, request.educationLevels());
        }
    }

    private void syncLevels(Subject item, List<SubjectLevelInput> inputs) {
        // Kiểm trước để báo đúng ô, không để unique index trả lỗi chung chung.
        Set<Long> seen = new HashSet<>();
        for (SubjectLevelInput input : inputs) {
            if (!seen.add(input.educationLevel().id())) {
                throw new FieldValidationException(
                        "educationLevels", "Một cấp học chỉ được chọn một lần");
            }
        }

        Map<Long, SubjectEducationLevel> existing = new HashMap<>();
        for (SubjectEducationLevel row : item.getEducationLevels()) {
            existing.put(row.getEducationLevel().getId(), row);
        }

        List<SubjectEducationLevel> keep = new ArrayList<>();
        for (SubjectLevelInput input : inputs) {
            Long levelId = input.educationLevel().id();
            SubjectEducationLevel row = existing.get(levelId);
            if (row == null) {
                EducationLevel level = educationLevels.get(levelId);
                row = new SubjectEducationLevel(item, level);
                item.getEducationLevels().add(row);
            }
            row.setSubjectType(input.subjectType());
            row.setSortOrder(input.sortOrder());
            keep.add(row);
        }
        // Phải sửa trên chính tập Hibernate đang theo dõi, không gán tập mới.
        item.getEducationLevels().retainAll(keep);
    }

    /**
     * Lọc {@code educationLevel.id}: môn được dạy ở cấp đó. Dùng {@code EXISTS} vì join vào collection sẽ nhân dòng và làm
     * sai {@code X-Total-Count}.
     */
    @Override
    protected Specification<Subject> extraFilters(ListParams params) {
        List<Specification<Subject>> specs = new ArrayList<>();
        // Tài khoản trường chỉ thấy môn có dạy ở cấp học trường mình và môn không gắn cấp nào (dùng chung).
        Long callerLevelId = callerLevel.educationLevelId();
        if (callerLevelId != null) {
            specs.add((root, query, cb) -> {
                var mine = query.subquery(Long.class);
                var link = mine.from(SubjectEducationLevel.class);
                mine.select(link.get("id")).where(
                        cb.equal(link.get("subject"), root),
                        cb.equal(link.get("educationLevel").get("id"), callerLevelId));
                var any = query.subquery(Long.class);
                var anyLink = any.from(SubjectEducationLevel.class);
                any.select(anyLink.get("id")).where(cb.equal(anyLink.get("subject"), root));
                return cb.or(cb.exists(mine), cb.not(cb.exists(any)));
            });
        }
        for (ListParams.Criterion criterion : params.filters()) {
            if (!criterion.field().equals("educationLevel.id")) {
                continue;
            }
            Long id;
            try {
                id = Long.valueOf(criterion.value().trim());
            } catch (NumberFormatException e) {
                specs.add((root, query, cb) -> cb.disjunction());
                continue;
            }
            specs.add((root, query, cb) -> {
                var sub = query.subquery(Long.class);
                var link = sub.from(SubjectEducationLevel.class);
                sub.select(link.get("id")).where(
                        cb.equal(link.get("subject"), root),
                        cb.equal(link.get("educationLevel").get("id"), id));
                return cb.exists(sub);
            });
        }
        return Specification.allOf(specs);
    }

    @Override
    protected boolean uniqueName() {
        return true;
    }
}
