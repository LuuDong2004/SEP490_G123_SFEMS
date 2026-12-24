package com.g123.sfems.module.organization.departmentofeducation.service;

import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.module.organization.departmentofeducation.api.dto.DepartmentOfEducationPatchRequest;
import com.g123.sfems.module.organization.departmentofeducation.api.dto.DepartmentOfEducationRequest;
import com.g123.sfems.module.organization.departmentofeducation.repo.DepartmentOfEducationRepository;
import com.g123.sfems.module.organization.departmentofeducation.repo.DepartmentOfEducationSpecifications;
import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.web.ListParams;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghiệp vụ cơ quan quản lý (Sở, UBND). Feature khác lấy một cơ quan qua {@link #get(Long)} để id lạ ra đúng lỗi 404.
 */
@Service
@Transactional(readOnly = true)
public class DepartmentOfEducationService {

    private static final Set<String> SORTABLE =
            Set.of("id", "code", "name", "province", "type", "status", "createdAt", "updatedAt");

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));

    private final DepartmentOfEducationRepository repository;
    private final RowLevelSecurity rowLevel;
    private final ManagedSchoolsCache managedSchools;

    public DepartmentOfEducationService(
            DepartmentOfEducationRepository repository, RowLevelSecurity rowLevel,
            ManagedSchoolsCache managedSchools) {
        this.repository = repository;
        this.rowLevel = rowLevel;
        this.managedSchools = managedSchools;
    }

    public Page<DepartmentOfEducation> list(ListParams params) {
        return repository.findAll(
                // Phạm vi dòng ghép AND với bộ lọc nên query string không nới rộng được.
                rowLevel.scope(DepartmentOfEducation.class, Action.READ)
                        .and(DepartmentOfEducationSpecifications.from(params)),
                params.pageable(SORTABLE, DEFAULT_SORT));
    }

    public DepartmentOfEducation get(Long id) {
        return repository.findOne(rowLevel.byId(DepartmentOfEducation.class, Action.READ, id))
                .orElseThrow(() -> new ResourceNotFoundException("DepartmentOfEducation", id));
    }

    public List<DepartmentOfEducation> getMany(List<Long> ids) {
        return repository.findAll(rowLevel.byIds(DepartmentOfEducation.class, Action.READ, ids));
    }

    @Transactional
    public DepartmentOfEducation create(DepartmentOfEducationRequest request) {
        String code = request.code().trim();
        requireCodeAvailable(code, null);
        requireNameAvailable(request.name().trim(), null);

        DepartmentOfEducation department =
                new DepartmentOfEducation(code, request.name().trim(), request.type());
        department.setProvince(trimToNull(request.province()));
        department.setAddress(trimToNull(request.address()));
        department.setStatus(request.status());

        DepartmentOfEducation saved = repository.persist(department);
        // Flush trước để có id và thời điểm tạo, rồi mới kiểm phân quyền dòng trên bản ghi đầy đủ.
        repository.flush();
        rowLevel.checkWritable(saved);
        // VisibleSchools lấy loại cơ quan từ cache nên phải xoá cache.
        managedSchools.invalidateAfterCommit();
        return saved;
    }

    @Transactional
    public DepartmentOfEducation update(Long id, DepartmentOfEducationPatchRequest request) {
        DepartmentOfEducation department = repository
                .findOne(rowLevel.byId(DepartmentOfEducation.class, Action.WRITE, id))
                .orElseThrow(() -> new ResourceNotFoundException("DepartmentOfEducation", id));

        if (request.code() != null) {
            String code = request.code().trim();
            requireCodeAvailable(code, department.getId());
            department.setCode(code);
        }
        if (request.name() != null) {
            requireNameAvailable(request.name().trim(), department.getId());
            department.setName(request.name().trim());
        }
        if (request.province() != null) {
            department.setProvince(trimToNull(request.province()));
        }
        if (request.address() != null) {
            department.setAddress(trimToNull(request.address()));
        }
        if (request.status() != null) {
            department.setStatus(request.status());
        }

        if (request.type() != null) {
            department.setType(request.type());
            managedSchools.invalidateAfterCommit();
        }

        rowLevel.checkWritable(department);
        return repository.persist(department);
    }

    /** Xoá một cơ quan. Cơ quan còn trường trực thuộc thì khoá ngoại từ chối (409). */
    @Transactional
    public DepartmentOfEducation delete(Long id) {
        DepartmentOfEducation department = repository
                .findOne(rowLevel.byId(DepartmentOfEducation.class, Action.DELETE, id))
                .orElseThrow(() -> new ResourceNotFoundException("DepartmentOfEducation", id));
        repository.remove(department);
        managedSchools.invalidateAfterCommit();
        return department;
    }

    /** Hai cơ quan trùng tên thì ô chọn cơ quan quản lý không phân biệt được. */
    private void requireNameAvailable(String name, Long selfId) {
        for (DepartmentOfEducation existing : repository.findByNameIgnoreCase(name)) {
            if (!existing.getId().equals(selfId)) {
                throw new FieldValidationException("name",
                        "Đã có cơ quan tên \"%s\" (mã %s)".formatted(existing.getName(), existing.getCode()));
            }
        }
    }

    private void requireCodeAvailable(String code, Long selfId) {
        repository.findByCodeIgnoreCase(code).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                throw new FieldValidationException("code", "Sở/Phòng GD có mã %s đã tồn tại".formatted(code));
            }
        });
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
