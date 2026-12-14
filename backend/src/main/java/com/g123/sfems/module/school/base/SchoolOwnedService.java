package com.g123.sfems.module.school.base;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.base.SchoolOwnedEntity;
import com.g123.sfems.module.catalog.base.CatalogService;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.coderule.SchoolCodeService;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;

/**
 * Logic chung của dữ liệu thuộc trường. Trường lấy từ {@code school.id}, không gửi thì lấy trường của tài khoản.
 * Không đổi trường sau khi tạo. Mã duy nhất trong trường, không phải cả bảng.
 * Việc chỉ thấy và sửa dữ liệu trường mình do phân quyền dòng chặn, không nằm ở đây.
 */
public abstract class SchoolOwnedService<
                T extends SchoolOwnedEntity, C extends SchoolOwnedInput, P extends SchoolOwnedInput>
        extends CatalogService<T, C, P> {

    private final SchoolOwnedRepository<T> repository;
    private final SchoolService schools;
    private final RowLevelPrincipalResolver principals;
    private SchoolCodeService schoolCodes;

    protected SchoolOwnedService(
            SchoolOwnedRepository<T> repository,
            RowLevelSecurity rowLevel,
            Class<T> type,
            Supplier<T> factory,
            String label,
            SchoolService schools,
            RowLevelPrincipalResolver principals) {
        super(repository, rowLevel, type, factory, label);
        this.repository = repository;
        this.schools = schools;
        this.principals = principals;
    }

    /** Dữ liệu thuộc trường không dùng quy tắc sinh mã của danh mục chung. */
    @Override
    protected String codeTarget() {
        return null;
    }

    /** Tiêm qua setter để lớp con không phải khai thêm tham số constructor. */
    @Autowired
    void setSchoolCodes(SchoolCodeService schoolCodes) {
        this.schoolCodes = schoolCodes;
    }

    @Override
    protected final void applyCreate(T item, C request) {
        item.setSchool(resolveSchool(request.school()));
        applyCreateOwned(item, request);
        // Cấp mã sau khi lớp con gán dữ liệu vì mã có thể phụ thuộc vào chúng, và trước bước kiểm trùng mã của lớp cha.
        item.setCode(schoolCodes.resolveOnCreate(item, item.getCode()));
    }

    @Override
    protected final void applyUpdate(T item, P request) {
        IdRef school = request.school();
        if (school != null && school.id() != null && !school.id().equals(item.getSchool().getId())) {
            throw new FieldValidationException("school", "Không đổi được trường sau khi tạo");
        }
        applyUpdateOwned(item, request);
    }

    /** Lọc theo {@code school.id} và bộ lọc riêng của lớp con. */
    @Override
    protected final Specification<T> extraFilters(ListParams params) {
        return CatalogSpecifications.<T>referenceFilter(params, "school").and(ownedFilters(params));
    }

    @Override
    protected Optional<T> findSameCode(T item, String code) {
        return repository.findBySchoolIdAndCodeIgnoreCase(item.getSchool().getId(), code);
    }

    /** Gán các ô riêng của lớp con khi tạo. Lúc này trường sở hữu đã được gán. */
    protected void applyCreateOwned(T item, C request) {
    }

    /** Gán các ô riêng của lớp con khi sửa. Ô null là giữ nguyên. */
    protected void applyUpdateOwned(T item, P request) {
    }

    protected Specification<T> ownedFilters(ListParams params) {
        return Specification.unrestricted();
    }

    /** Báo lỗi nếu bản ghi được tham chiếu không cùng trường. */
    protected static void requireSameSchool(SchoolOwnedEntity item, SchoolOwnedEntity other, String field) {
        if (other != null && !other.getSchool().getId().equals(item.getSchool().getId())) {
            throw new FieldValidationException(field, "Phải thuộc cùng trường");
        }
    }

    private School resolveSchool(IdRef ref) {
        if (ref != null && ref.id() != null) {
            return schools.get(ref.id());
        }
        Long own = principals.current().map(RowLevelPrincipal::schoolId).orElse(null);
        if (own == null) {
            throw new FieldValidationException("school", "Vui lòng chọn trường");
        }
        return schools.get(own);
    }
}
