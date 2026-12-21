package com.g123.sfems.module.catalog.base;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.module.catalog.coderule.CodeGenerator;
import com.g123.sfems.module.catalog.base.dto.CatalogInput;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.web.ListParams;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Table;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Transactional;

/**
 * Logic chung của mọi danh mục: danh sách, xem, tạo, sửa, xoá, kiểm trùng mã và tên.
 * Lớp con chỉ truyền kiểu entity, cách dựng bản ghi mới, nhãn tiếng Việt và ghi đè các móc khi có quy tắc riêng.
 * Feature khác lấy một mục thì gọi {@link #get(Long)}, id lạ sẽ ra 404 của đúng danh mục đó.
 */
@Transactional(readOnly = true)
public abstract class CatalogService<
        T extends CatalogEntity, C extends CatalogInput, P extends CatalogInput> {

    private static final Set<String> SORTABLE =
            Set.of("id", "code", "name", "sortOrder", "active", "createdAt", "updatedAt");

    /** {@code id} đứng cuối để thứ tự ổn định giữa các trang. */
    private static final Sort DEFAULT_SORT =
            Sort.by(Sort.Order.asc("sortOrder"), Sort.Order.asc("name"), Sort.Order.asc("id"));

    private final CatalogRepository<T> repository;
    private final RowLevelSecurity rowLevel;
    private final Class<T> type;
    private final Supplier<T> factory;
    private final String label;
    private CodeGenerator codeGenerator;

    /**
     * @param factory dựng một bản ghi trống, thường là {@code Unit::new}
     * @param label   tên danh mục bằng tiếng Việt, dùng trong câu báo trùng
     */
    protected CatalogService(
            CatalogRepository<T> repository,
            RowLevelSecurity rowLevel,
            Class<T> type,
            Supplier<T> factory,
            String label) {
        this.repository = repository;
        this.rowLevel = rowLevel;
        this.type = type;
        this.factory = factory;
        this.label = label;
    }

    @PersistenceContext
    private EntityManager entityManager;

    /** Tiêm qua setter để lớp con không phải truyền thêm tham số constructor. */
    @Autowired
    void setCodeGenerator(CodeGenerator codeGenerator) {
        this.codeGenerator = codeGenerator;
    }

    /** Mã có bị khoá sau khi tạo không. Danh mục dùng chung trả {@code true} vì dữ liệu khác dựa vào mã. */
    protected boolean codeLocked() {
        return false;
    }

    /** Khoá để tìm quy tắc sinh mã, mặc định là tên bảng. {@code null} là danh mục không sinh mã. */
    protected String codeTarget() {
        Table table = type.getAnnotation(Table.class);
        return table == null ? null : table.name();
    }

    /** Các trường được phép sắp xếp. Danh mục có thêm cột thì ghi đè. */
    protected Set<String> sortable() {
        return SORTABLE;
    }

    public Page<T> list(ListParams params) {
        Page<T> page = repository.findAll(listSpecification(params), params.pageable(sortable(), DEFAULT_SORT));
        page.forEach(this::loadForResponse);
        return page;
    }

    /**
     * Nạp các liên kết LAZY mà phản hồi API cần. Controller dựng phản hồi sau khi transaction đã đóng, nên danh mục có
     * liên kết LAZY phải ghi đè hàm này, nếu không sẽ gặp {@code LazyInitializationException}.
     */
    protected void loadForResponse(T item) {
    }

    /**
     * Điều kiện của danh sách: phạm vi dòng và cơ sở ghép AND với bộ lọc, nên query string không nới rộng được.
     * Tách riêng để các truy vấn đếm theo nhóm lọc đúng như danh sách.
     */
    protected Specification<T> listSpecification(ListParams params) {
        return rowLevel.scope(type, Action.READ)
                .and(campusRead())
                .and(CatalogSpecifications.<T>from(params, searchFields()))
                .and(extraFilters(params))
                .and(campusFilter(params));
    }

    /**
     * Phạm vi cơ sở của loại dữ liệu này, {@code null} là không chia theo cơ sở.
     * Dữ liệu CSVC và thiết bị ghi đè bằng rule của {@code CampusScope}.
     */
    protected CampusRule<T> campusRule() {
        return null;
    }

    /** Điều kiện "dòng thuộc cơ sở của người gọi", ghép vào mọi đường đọc. */
    protected Specification<T> campusRead() {
        CampusRule<T> rule = campusRule();
        return rule == null ? Specification.unrestricted() : rule.pinned();
    }

    /** Từ chối (422) bản ghi ngoài cơ sở của người gọi, mọi đường ghi đều gọi. */
    protected void requireCampus(T item) {
        CampusRule<T> rule = campusRule();
        if (rule != null) {
            rule.requireWritable(item);
        }
    }

    /** Bộ lọc {@code campus=<id>}. Dòng chưa gán cơ sở tính vào cơ sở chính. */
    private Specification<T> campusFilter(ListParams params) {
        CampusRule<T> rule = campusRule();
        if (rule == null) {
            return Specification.unrestricted();
        }
        List<Specification<T>> specs = new ArrayList<>();
        for (ListParams.Criterion criterion : params.filters()) {
            if (!"campus".equals(criterion.field()) || criterion.value() == null || criterion.value().isBlank()) {
                continue;
            }
            try {
                specs.add(rule.inCampus(Long.parseLong(criterion.value().trim())));
            } catch (NumberFormatException e) {
                specs.add((root, query, cb) -> cb.disjunction());
            }
        }
        return Specification.allOf(specs);
    }

    /** Các cột mà ô tìm kiếm {@code q} dò, mặc định mã và tên. */
    protected List<String> searchFields() {
        return List.of("code", "name");
    }

    protected EntityManager entityManager() {
        return entityManager;
    }

    /** Thứ tự lớn nhất đang có cộng 10, chừa khoảng để chèn giữa. */
    private int nextSortOrder() {
        Integer max = entityManager
                .createQuery("SELECT max(e.sortOrder) FROM " + type.getSimpleName() + " e", Integer.class)
                .getSingleResult();
        return (max == null ? 0 : max) + 10;
    }

    public T get(Long id) {
        T item = repository.findOne(rowLevel.byId(type, Action.READ, id).and(campusRead()))
                .orElseThrow(() -> new ResourceNotFoundException(type.getSimpleName(), id));
        loadForResponse(item);
        return item;
    }

    /**
     * Như {@link #get} nhưng không lọc theo cơ sở. Dùng cho phiếu, vì phiếu chạm hai cơ sở vẫn phải nạp lại được dòng
     * của cơ sở kia. Khi thêm mới, {@code VoucherCampus} kiểm cơ sở của phiếu.
     */
    public T getAcrossCampuses(Long id) {
        T item = repository.findOne(rowLevel.byId(type, Action.READ, id))
                .orElseThrow(() -> new ResourceNotFoundException(type.getSimpleName(), id));
        loadForResponse(item);
        return item;
    }

    /** Bản ghi trong phạm vi ghi của người gọi, cho các thao tác ngoài form sửa như tệp đính kèm. */
    public T getWritable(Long id) {
        T item = repository.findOne(rowLevel.byId(type, Action.WRITE, id))
                .orElseThrow(() -> new ResourceNotFoundException(type.getSimpleName(), id));
        requireCampus(item);
        return item;
    }

    public List<T> getMany(List<Long> ids) {
        List<T> items = repository.findAll(rowLevel.byIds(type, Action.READ, ids).and(campusRead()));
        items.forEach(this::loadForResponse);
        return items;
    }

    @Transactional
    public T create(C request) {
        // Không gửi `code` hay gửi chuỗi rỗng đều là để máy chủ cấp mã.
        String code = request.code() == null ? "" : request.code().trim();
        String target = codeTarget();
        if (target != null) {
            code = codeGenerator.resolveOnCreate(target, code);
        }

        T item = factory.get();
        item.setCode(code);
        item.setName(request.name().trim());
        item.setSortOrder(request.sortOrder());
        item.setActive(request.active());
        item.setNote(trimToNull(request.note()));
        applyCreate(item, request);
        if (item.getCode() == null || item.getCode().isBlank()) {
            // Không có quy tắc sinh mã nào cấp thay thì người dùng phải nhập mã.
            throw new FieldValidationException("code", "Vui lòng nhập mã");
        }
        if (item.getSortOrder() == null) {
            // Form không có ô thứ tự, mục mới xếp cuối danh sách.
            item.setSortOrder(nextSortOrder());
        }
        // Kiểm trùng sau applyCreate, vì phạm vi trùng mã có thể phụ thuộc trường vừa gán ở đó.
        requireCodeAvailable(item, item.getCode(), null);
        requireNameAvailable(item.getName(), null);

        T saved = repository.persist(item);
        // Flush trước để có id và thời điểm tạo, rồi mới kiểm phân quyền dòng trên bản ghi đầy đủ.
        repository.flush();
        rowLevel.checkWritable(saved);
        requireCampus(saved);
        loadForResponse(saved);
        return saved;
    }

    @Transactional
    public T update(Long id, P request) {
        T item = repository.findOne(rowLevel.byId(type, Action.WRITE, id))
                .orElseThrow(() -> new ResourceNotFoundException(type.getSimpleName(), id));
        // Kiểm cơ sở hai lần: bản đang có ở đây, bản sau khi gán ở cuối hàm.
        requireCampus(item);

        if (request.code() != null) {
            // Kiểm trước khi gán, vì truy vấn kiểm trùng làm Hibernate flush bản ghi đang sửa và mã trùng sẽ vấp
            // unique index trước khi kịp báo lỗi rõ ràng.
            String code = request.code().trim();
            if (codeLocked() && !code.equalsIgnoreCase(item.getCode())) {
                throw new FieldValidationException("code", "Mã không sửa được sau khi tạo — dữ liệu khác đang dùng mã này");
            }
            requireCodeAvailable(item, code, item.getId());
            item.setCode(code);
        }
        if (request.name() != null) {
            String name = request.name().trim();
            // Chỉ kiểm khi tên thật sự đổi, để mục vốn đã trùng tên vẫn sửa được ghi chú.
            if (!name.equalsIgnoreCase(item.getName())) {
                requireNameAvailable(name, item.getId());
            }
            item.setName(name);
        }
        if (request.sortOrder() != null) {
            item.setSortOrder(request.sortOrder());
        }
        if (request.active() != null) {
            item.setActive(request.active());
        }
        if (request.note() != null) {
            item.setNote(trimToNull(request.note()));
        }
        applyUpdate(item, request);

        rowLevel.checkWritable(item);
        requireCampus(item);
        T saved = repository.persist(item);
        loadForResponse(saved);
        return saved;
    }

    /** Xoá một mục. Mục còn được bản ghi khác trỏ tới thì khoá ngoại từ chối (409), khi đó dùng ngưng sử dụng. */
    @Transactional
    public T delete(Long id) {
        T item = repository.findOne(rowLevel.byId(type, Action.DELETE, id))
                .orElseThrow(() -> new ResourceNotFoundException(type.getSimpleName(), id));
        requireCampus(item);
        beforeDelete(item);
        // Nạp trước khi xoá vì phản hồi trả lại chính bản ghi này.
        loadForResponse(item);
        repository.remove(item);
        return item;
    }

    /** Quy tắc nghiệp vụ trước khi xoá, ném lỗi để từ chối. Mặc định không có. */
    protected void beforeDelete(T item) {
    }

    /** Gán các trường riêng của danh mục khi tạo, chạy sau khi năm trường chung đã được gán. */
    protected void applyCreate(T item, C request) {
    }

    /** Gán các trường riêng khi sửa, {@code null} là để nguyên. */
    protected void applyUpdate(T item, P request) {
    }

    /** Bộ lọc cho các trường riêng của danh mục, ví dụ {@code educationLevel.id}. */
    protected Specification<T> extraFilters(ListParams params) {
        return Specification.unrestricted();
    }

    /** Bỏ khoảng trắng hai đầu, chuỗi rỗng thành {@code null}. */
    protected static String blankToNull(String value) {
        return trimToNull(value);
    }

    private void requireCodeAvailable(T item, String code, Long selfId) {
        findSameCode(item, code).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                // Danh mục có quy tắc sinh mã thì báo luôn mã kế tiếp còn trống.
                String target = codeTarget();
                Optional<String> next = target == null ? Optional.empty() : codeGenerator.peek(target);
                if (next.isPresent()) {
                    throw new FieldValidationException("code",
                            "%s — mã kế tiếp còn trống là %s".formatted(codeTakenMessage(code), next.get()));
                }
                throw new ConflictException(codeTakenMessage(code));
            }
        });
    }

    /** Câu báo trùng mã, lớp con ghi đè khi mã có tên gọi riêng. */
    protected String codeTakenMessage(String code) {
        return "%s có mã %s đã tồn tại".formatted(label, code);
    }

    /**
     * Danh mục này có đòi tên duy nhất không. Mặc định không, vì dữ liệu của trường thường lặp tên (nhiều "Phòng 101").
     * Các danh mục lựa chọn đơn giản bật lên để ô chọn không có hai mục giống nhau.
     */
    protected boolean uniqueName() {
        return false;
    }

    private void requireNameAvailable(String name, Long selfId) {
        if (!uniqueName() || name == null) {
            return;
        }
        repository.findByNameIgnoreCase(name).stream()
                .filter(existing -> !existing.getId().equals(selfId))
                .findFirst()
                .ifPresent(existing -> {
                    throw new FieldValidationException("name",
                            "%s tên \"%s\" đã có (mã %s) — đặt tên khác hoặc dùng lại mục đó"
                                    .formatted(label, existing.getName(), existing.getCode()));
                });
    }

    /**
     * Bản ghi đang giữ mã {@code code}. Mặc định tìm cả bảng, dữ liệu thuộc trường ghi đè để chỉ tìm trong cùng trường.
     */
    protected Optional<T> findSameCode(T item, String code) {
        return repository.findByCodeIgnoreCase(code);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
