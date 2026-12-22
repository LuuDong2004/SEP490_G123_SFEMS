package com.g123.sfems.module.catalog.educationlevel.service;

import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.module.catalog.coderule.CodeGenerator;
import com.g123.sfems.module.catalog.educationlevel.api.dto.EducationLevelPatchRequest;
import com.g123.sfems.module.catalog.educationlevel.api.dto.EducationLevelRequest;
import com.g123.sfems.module.catalog.educationlevel.repo.EducationLevelRepository;
import com.g123.sfems.module.catalog.educationlevel.repo.EducationLevelSpecifications;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.web.ListParams;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nghiệp vụ cấp học. Feature khác lấy một cấp học qua {@link #get(Long)} để id lạ ra đúng lỗi 404. */
@Service
@Transactional(readOnly = true)
public class EducationLevelService {

    /** Thuộc tính được phép sắp xếp, ngoài danh sách thì bỏ qua. */
    private static final Set<String> SORTABLE =
            Set.of("id", "code", "name", "shortName", "sortOrder", "active", "createdAt", "updatedAt");

    /**
     * Xếp theo {@code sortOrder} trước vì xếp theo tên thì "THCS" đứng trước "Tiểu học".
     * {@code id} đứng cuối để thứ tự ổn định giữa các trang.
     */
    private static final Sort DEFAULT_SORT =
            Sort.by(Sort.Order.asc("sortOrder"), Sort.Order.asc("name"), Sort.Order.asc("id"));

    private final EducationLevelRepository repository;

    private final RowLevelSecurity rowLevel;

    private final CodeGenerator codeGenerator;

    public EducationLevelService(
            EducationLevelRepository repository,
            RowLevelSecurity rowLevel,
            CodeGenerator codeGenerator) {
        this.repository = repository;
        this.rowLevel = rowLevel;
        this.codeGenerator = codeGenerator;
    }

    public Page<EducationLevel> list(ListParams params) {
        return repository.findAll(
                // Phạm vi dòng ghép AND với bộ lọc nên query string không nới rộng được.
                rowLevel.scope(EducationLevel.class, Action.READ)
                        .and(EducationLevelSpecifications.from(params)),
                params.pageable(SORTABLE, DEFAULT_SORT));
    }

    public EducationLevel get(Long id) {
        return repository.findOne(rowLevel.byId(EducationLevel.class, Action.READ, id))
                .orElseThrow(() -> new ResourceNotFoundException("EducationLevel", id));
    }

    public List<EducationLevel> getMany(List<Long> ids) {
        return repository.findAll(rowLevel.byIds(EducationLevel.class, Action.READ, ids));
    }

    @Transactional
    public EducationLevel create(EducationLevelRequest request) {
        String code = codeGenerator.resolveOnCreate("education_levels", request.code().trim());
        requireCodeAvailable(code, null);
        requireNameAvailable(request.name().trim(), null);

        EducationLevel level = new EducationLevel(code, request.name().trim());
        level.setShortName(trimToNull(request.shortName()));
        level.setSortOrder(request.sortOrder());
        level.setActive(request.active());
        level.setNote(trimToNull(request.note()));

        EducationLevel saved = repository.persist(level);
        // Flush trước để có id và thời điểm tạo, rồi mới kiểm phân quyền dòng trên bản ghi đầy đủ.
        repository.flush();
        rowLevel.checkWritable(saved);
        return saved;
    }

    @Transactional
    public EducationLevel update(Long id, EducationLevelPatchRequest request) {
        // Kiểm quyền trên trạng thái hiện tại. Ngoài phạm vi trả 404 như không tồn tại.
        EducationLevel level = repository
                .findOne(rowLevel.byId(EducationLevel.class, Action.WRITE, id))
                .orElseThrow(() -> new ResourceNotFoundException("EducationLevel", id));

        if (request.code() != null) {
            String code = request.code().trim();
            if (!code.equalsIgnoreCase(level.getCode())) {
                throw new FieldValidationException("code", "Mã không sửa được sau khi tạo — dữ liệu khác đang dùng mã này");
            }
            requireCodeAvailable(code, level.getId());
            level.setCode(code);
        }
        if (request.name() != null) {
            if (!request.name().trim().equalsIgnoreCase(level.getName())) {
                requireNameAvailable(request.name().trim(), level.getId());
            }
            level.setName(request.name().trim());
        }
        if (request.shortName() != null) {
            level.setShortName(trimToNull(request.shortName()));
        }
        if (request.sortOrder() != null) {
            level.setSortOrder(request.sortOrder());
        }
        if (request.active() != null) {
            level.setActive(request.active());
        }
        if (request.note() != null) {
            level.setNote(trimToNull(request.note()));
        }

        // Kiểm quyền lại trên trạng thái sau khi sửa.
        rowLevel.checkWritable(level);
        return repository.persist(level);
    }

    /** Xoá một cấp học. Cấp học còn trường trỏ tới thì khoá ngoại từ chối (409), khi đó nên ngưng dùng thay cho xoá. */
    @Transactional
    public EducationLevel delete(Long id) {
        // Dùng quyền DELETE riêng, vì có người thấy được dòng nhưng không được xoá.
        EducationLevel level = repository
                .findOne(rowLevel.byId(EducationLevel.class, Action.DELETE, id))
                .orElseThrow(() -> new ResourceNotFoundException("EducationLevel", id));
        repository.remove(level);
        // Trả về bản ghi vừa xoá vì frontend đọc body của DELETE.
        return level;
    }

    /** Từ chối mã trùng, có quy tắc sinh mã thì báo kèm mã kế tiếp (MSG106). */
    private void requireCodeAvailable(String code, Long selfId) {
        repository.findByCodeIgnoreCase(code).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                Optional<String> next = codeGenerator.peek("education_levels");
                if (next.isPresent()) {
                    throw new FieldValidationException("code",
                            "Cấp học có mã %s đã tồn tại — mã kế tiếp còn trống là %s".formatted(code, next.get()));
                }
                throw new ConflictException("Cấp học có mã %s đã tồn tại".formatted(code));
            }
        });
    }

    /** Từ chối tên trùng (MSG106). */
    private void requireNameAvailable(String name, Long selfId) {
        repository.findFirstByNameIgnoreCase(name).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                throw new FieldValidationException("name",
                        "Cấp học tên \"%s\" đã có (mã %s) — đặt tên khác hoặc dùng lại mục đó"
                                .formatted(existing.getName(), existing.getCode()));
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
