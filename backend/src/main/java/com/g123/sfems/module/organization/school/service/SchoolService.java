package com.g123.sfems.module.organization.school.service;

import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.module.catalog.coderule.CodeGenerator;
import com.g123.sfems.module.catalog.ward.WardService;
import com.g123.sfems.module.catalog.educationlevel.service.EducationLevelService;
import com.g123.sfems.module.organization.departmentofeducation.service.DepartmentOfEducationService;
import com.g123.sfems.module.organization.school.api.dto.SchoolPatchRequest;
import com.g123.sfems.module.organization.school.api.dto.SchoolRequest;
import com.g123.sfems.module.organization.school.repo.SchoolRepository;
import com.g123.sfems.module.organization.school.repo.SchoolSpecifications;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.math.BigDecimal;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.AuthoritiesChanged;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.web.ListParams;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nghiệp vụ trường. Cơ quan quản lý, cấp học, phường lấy qua service của từng feature để id lạ ra đúng lỗi 404. */
@Service
@Transactional(readOnly = true)
public class SchoolService {

    private static final Set<String> SORTABLE =
            Set.of("id", "code", "shortCode", "moetCode", "name", "status", "createdAt", "updatedAt");

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));

    private final SchoolRepository repository;
    private final DepartmentOfEducationService departments;
    private final EducationLevelService educationLevels;
    private final WardService wards;
    private final RowLevelSecurity rowLevel;
    private final ManagedSchoolsCache managedSchools;
    private final ApplicationEventPublisher events;
    private CodeGenerator codes;
    private JdbcTemplate jdbc;

    /** Tiêm qua setter, dùng để cấp mã trường. */
    @Autowired
    void setCodeGenerator(CodeGenerator codes) {
        this.codes = codes;
    }

    /** Tiêm qua setter, dùng để biết trường đã có thiết bị chưa. */
    @Autowired
    void setJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** MSG khi đổi mã hai ký tự của trường đã có thiết bị. */
    public static final String SHORT_CODE_LOCKED =
            "Trường đã có thiết bị nên không đổi được mã hai ký tự (mã này đã nằm trong mã thiết bị)";

    /** Trường đã có thiết bị trên hệ thống, kể cả thiết bị đã ghi giảm. */
    public boolean hasEquipment(Long schoolId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM equipment WHERE school_id = ?)", Boolean.class, schoolId));
    }

    public SchoolService(
            SchoolRepository repository,
            DepartmentOfEducationService departments,
            EducationLevelService educationLevels,
            WardService wards,
            RowLevelSecurity rowLevel,
            ManagedSchoolsCache managedSchools,
            ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
        this.managedSchools = managedSchools;
        this.departments = departments;
        this.educationLevels = educationLevels;
        this.wards = wards;
        this.rowLevel = rowLevel;
    }

    public Page<School> list(ListParams params) {
        return repository.findAll(
                rowLevel.scope(School.class, Action.READ)
                        .and(SchoolSpecifications.from(params)),
                params.pageable(SORTABLE, DEFAULT_SORT));
    }

    public School get(Long id) {
        return repository.findOne(rowLevel.byId(School.class, Action.READ, id))
                .orElseThrow(() -> new ResourceNotFoundException("School", id));
    }

    /**
     * Trường tự sửa địa chỉ và mã định danh Bộ của mình, {@code null} là để nguyên, chuỗi rỗng là xoá.
     * Không kiểm phạm vi ghi của {@code schools} nên nơi gọi phải lấy {@code schoolId} từ tài khoản đăng nhập.
     */
    @Transactional
    public void updateOwnProfile(Long schoolId, String address, String moetCode) {
        School school = get(schoolId);
        if (address != null) {
            school.setAddress(trimToNull(address));
        }
        if (moetCode != null) {
            school.setMoetCode(requireMoetCodeAvailable(trimToNull(moetCode), school.getId()));
        }
    }

    /** Trường mà người gọi được sửa, ngoài phạm vi ghi thì báo 404. */
    public School getWritable(Long id) {
        return repository.findOne(rowLevel.byId(School.class, Action.WRITE, id))
                .orElseThrow(() -> new ResourceNotFoundException("School", id));
    }

    public List<School> getMany(List<Long> ids) {
        return repository.findAll(rowLevel.byIds(School.class, Action.READ, ids));
    }

    /** Diện tích xây dựng không được lớn hơn diện tích đất. Một trong hai ô trống thì không so. */
    public static void requireAreasFit(BigDecimal landArea, BigDecimal constructionArea) {
        if (landArea != null && constructionArea != null && constructionArea.compareTo(landArea) > 0) {
            throw new FieldValidationException("constructionArea", "Diện tích xây dựng không được lớn hơn diện tích đất");
        }
    }

    @Transactional
    public School create(SchoolRequest request) {
        // Kiểm ô bắt buộc trước khi giữ mã, để nhập thiếu không làm tốn số của quy tắc sinh mã.
        // Không tự gán Sở vì Sở không quản lý trực tiếp TH, THCS.
        if (request.departmentOfEducation() == null || request.departmentOfEducation().id() == null) {
            throw new FieldValidationException("departmentOfEducation", "Vui lòng chọn cơ quan quản lý");
        }
        // Khối lớp, danh mục tối thiểu và chuẩn CSVC của trường đều lọc theo cấp học.
        if (request.educationLevel() == null || request.educationLevel().id() == null) {
            throw new FieldValidationException("educationLevel", "Vui lòng chọn cấp học");
        }
        String requested = request.code() == null ? "" : request.code().trim();
        String code = requested.isEmpty()
                ? codes.reserveFree("schools").orElseGet(this::fallbackCode)
                : codes.resolveOnCreate("schools", requested);
        requireCodeAvailable(code, null);

        DepartmentOfEducation department = departments.get(request.departmentOfEducation().id());

        School school = new School(department, code, request.name().trim());
        school.setEducationLevel(educationLevels.get(request.educationLevel().id()));
        String shortCode = SchoolShortCodes.normalize(trimToNull(request.shortCode()));
        if (shortCode != null) {
            requireShortCodeAvailable(shortCode, null);
        }
        school.setShortCode(shortCode == null ? nextShortCode() : shortCode);
        school.setMoetCode(requireMoetCodeAvailable(trimToNull(request.moetCode()), null));
        if (request.ward() != null && request.ward().id() != null) {
            school.setWard(wards.get(request.ward().id()));
        }
        school.setAddress(trimToNull(request.address()));
        school.setPrimaryColor(trimToNull(request.primaryColor()));
        school.setLandArea(request.landArea());
        school.setConstructionArea(request.constructionArea());
        requireAreasFit(school.getLandArea(), school.getConstructionArea());
        school.setStatus(request.status());

        School saved = repository.persist(school);
        managedSchools.invalidateAfterCommit();
        repository.flush();
        rowLevel.checkWritable(saved);
        return saved;
    }

    /** Mã hai ký tự kế tiếp còn trống. Mã này nằm trong mã thiết bị nên chỉ cấp một lần lúc tạo trường. */
    private String nextShortCode() {
        return SchoolShortCodes.next(new HashSet<>(repository.findAllShortCodes()));
    }

    /** Hai trường cùng mã hai ký tự sẽ sinh trùng mã thiết bị. */
    private void requireShortCodeAvailable(String shortCode, Long selfId) {
        for (School existing : repository.findByShortCode(shortCode)) {
            if (!existing.getId().equals(selfId)) {
                throw new ConflictException("Mã hai ký tự %s đang là của %s".formatted(shortCode, existing.getName()));
            }
        }
    }

    /** Mã dự phòng khi quy tắc sinh mã trường bị tắt: số TR0001 trở đi đầu tiên còn trống. */
    private String fallbackCode() {
        int n = 1;
        while (repository.findByCodeIgnoreCase(String.format("TR%04d", n)).isPresent()) {
            n++;
        }
        return String.format("TR%04d", n);
    }

    @Transactional
    public School update(Long id, SchoolPatchRequest request) {
        School school = repository.findOne(rowLevel.byId(School.class, Action.WRITE, id))
                .orElseThrow(() -> new ResourceNotFoundException("School", id));

        if (request.code() != null) {
            String code = request.code().trim();
            requireCodeAvailable(code, school.getId());
            school.setCode(code);
        }
        if (request.name() != null) {
            school.setName(request.name().trim());
        }
        if (request.departmentOfEducation() != null) {
            if (request.departmentOfEducation().id() == null) {
                throw new FieldValidationException("departmentOfEducation", "Vui lòng chọn cơ quan quản lý");
            }
            school.setDepartmentOfEducation(
                    departments.get(request.departmentOfEducation().id()));
            // Người dùng đã tự chọn nên bỏ nhãn nguồn suy luận cũ.
            school.setDepartmentSource(null);
        }
        if (request.educationLevel() != null) {
            if (request.educationLevel().id() == null) {
                throw new FieldValidationException("educationLevel", "Vui lòng chọn cấp học");
            }
            school.setEducationLevel(educationLevels.get(request.educationLevel().id()));
        }
        if (request.shortCode() != null) {
            String shortCode = SchoolShortCodes.normalize(trimToNull(request.shortCode()));
            // Mã hai ký tự là phần TR của mã thiết bị nên khi sửa không được để trống (MSG109).
            if (shortCode == null) {
                throw new FieldValidationException("shortCode", "Mã hai ký tự phải đúng 2 ký tự chữ hoặc số");
            }
            // Mã hai ký tự là phần TR của mã thiết bị đã cấp nên trường có thiết bị thì khoá.
            if (!shortCode.equalsIgnoreCase(school.getShortCode()) && hasEquipment(school.getId())) {
                throw new FieldValidationException("shortCode", SHORT_CODE_LOCKED);
            }
            requireShortCodeAvailable(shortCode, school.getId());
            school.setShortCode(shortCode);
        }
        if (request.moetCode() != null) {
            school.setMoetCode(requireMoetCodeAvailable(trimToNull(request.moetCode()), school.getId()));
        }
        if (request.ward() != null) {
            Long wardId = request.ward().id();
            school.setWard(wardId == null ? null : wards.get(wardId));
        }
        if (request.address() != null) {
            school.setAddress(trimToNull(request.address()));
        }
        if (request.primaryColor() != null) {
            school.setPrimaryColor(trimToNull(request.primaryColor()));
        }
        if (request.landArea() != null) {
            school.setLandArea(request.landArea());
        }
        if (request.constructionArea() != null) {
            school.setConstructionArea(request.constructionArea());
        }
        if (request.landArea() != null || request.constructionArea() != null) {
            requireAreasFit(school.getLandArea(), school.getConstructionArea());
        }
        if (request.status() != null && request.status() != school.getStatus()) {
            school.setStatus(request.status());
            // Trường ngưng hoạt động thì tài khoản chỉ còn quyền xem, xoá bộ nhớ đệm quyền để có hiệu lực ngay.
            events.publishEvent(new AuthoritiesChanged.ForEveryone());
        }

        rowLevel.checkWritable(school);
        managedSchools.invalidateAfterCommit();
        return repository.persist(school);
    }

    /**
     * Xoá một trường. Trường đã có dữ liệu thì khoá ngoại từ chối (409), khi đó chuyển trạng thái sang {@code INACTIVE}.
     */
    @Transactional
    public School delete(Long id) {
        School school = repository.findOne(rowLevel.byId(School.class, Action.DELETE, id))
                .orElseThrow(() -> new ResourceNotFoundException("School", id));
        repository.remove(school);
        managedSchools.invalidateAfterCommit();
        return school;
    }

    /**
     * Mã định danh của Bộ không được trùng giữa hai trường. Không kiểm khuôn mã vì dữ liệu đang có nhiều kiểu mã khác nhau.
     */
    private String requireMoetCodeAvailable(String moetCode, Long selfId) {
        if (moetCode == null) {
            return null;
        }
        for (School existing : repository.findByMoetCodeIgnoreCase(moetCode)) {
            if (!existing.getId().equals(selfId)) {
                throw new FieldValidationException("moetCode",
                        "Mã định danh Bộ %s đang là của trường %s".formatted(moetCode, existing.getName()));
            }
        }
        return moetCode;
    }

    private void requireCodeAvailable(String code, Long selfId) {
        repository.findByCodeIgnoreCase(code).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                throw new ConflictException("Trường có mã %s đã tồn tại".formatted(code));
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
