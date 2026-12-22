package com.g123.sfems.module.catalog.norm;

import com.g123.sfems.domain.catalog.standard.DocumentRole;
import com.g123.sfems.domain.catalog.legaldocument.LegalDocument;
import com.g123.sfems.module.catalog.legaldocument.LegalDocumentService;
import java.util.Collection;
import java.util.Map;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.time.LocalDate;
import com.g123.sfems.module.organization.school.service.CallerSchoolLevel;

import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.domain.catalog.standard.AdjustKind;
import com.g123.sfems.domain.catalog.standard.EquipmentNorm;
import com.g123.sfems.domain.catalog.standard.EquipmentStandard;
import com.g123.sfems.domain.catalog.standard.EquipmentStandardDocument;
import com.g123.sfems.domain.catalog.standard.StandardStatus;
import com.g123.sfems.domain.catalog.subject.Subject;
import com.g123.sfems.module.catalog.base.CatalogService;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.catalog.equipmenttype.EquipmentTypeService;
import com.g123.sfems.module.catalog.grade.GradeService;
import com.g123.sfems.module.catalog.roomtype.RoomTypeService;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.catalog.standard.EquipmentStandardService;
import com.g123.sfems.module.catalog.subject.SubjectService;
import com.g123.sfems.module.catalog.unit.UnitService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.module.system.datachange.DataChangeService;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.domain.catalog.unit.Unit;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.hibernate.Hibernate;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Dòng của danh mục thiết bị dạy học tối thiểu. Văn bản nguồn của dòng phải thuộc đúng bộ tiêu chuẩn của dòng. */
@Service
public class EquipmentNormService
        extends CatalogService<EquipmentNorm, EquipmentNormRequest, EquipmentNormPatchRequest> {

    private static final Pattern NUMBERED = Pattern.compile("^DM-[A-Z]+-(\\d+)$");

    private final EquipmentStandardService standards;
    private final EquipmentCatalogService catalogs;
    private final EquipmentTypeService equipmentTypes;
    private final SubjectService subjects;
    private final GradeService grades;
    private final RoomTypeService roomTypes;
    private final UnitService units;
    private final EquipmentNormRepository normRepository;
    private final CallerSchoolLevel callerLevel;
    private final LegalDocumentService legalDocuments;
    private final SchoolYearService schoolYears;
    private final DataChangeService dataChanges;

    /** Các bảng không tính là "dòng đã được dùng" khi trỏ tới thiết bị của dòng. */
    private static final Set<String> NOT_USAGE = Set.of("equipment_norms", "equipment_catalogs");

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public EquipmentNormService(
            EquipmentNormRepository repository,
            RowLevelSecurity rowLevel,
            EquipmentStandardService standards,
            EquipmentCatalogService catalogs,
            EquipmentTypeService equipmentTypes,
            SubjectService subjects,
            GradeService grades,
            RoomTypeService roomTypes,
            UnitService units,
            CallerSchoolLevel callerLevel,
            LegalDocumentService legalDocuments,
            SchoolYearService schoolYears,
            DataChangeService dataChanges) {
        super(repository, rowLevel, EquipmentNorm.class, EquipmentNorm::new, "Định mức");
        this.standards = standards;
        this.catalogs = catalogs;
        this.equipmentTypes = equipmentTypes;
        this.subjects = subjects;
        this.grades = grades;
        this.roomTypes = roomTypes;
        this.units = units;
        this.normRepository = repository;
        this.callerLevel = callerLevel;
        this.legalDocuments = legalDocuments;
        this.schoolYears = schoolYears;
        this.dataChanges = dataChanges;
    }

    /** Một nhóm "chọn trong nhóm" của một môn: tên, số được chọn, các thiết bị trong nhóm. */
    public record AdjustGroup(String name, Integer pick, List<Member> items) {
    }

    /** Một dòng trong nhóm. */
    public record Member(Long id, String name) {
    }

    @Override
    protected void loadForResponse(EquipmentNorm item) {
        Hibernate.initialize(item.getAdjustShared());
    }

    /** Số dòng và số thiết bị của mỗi môn theo bộ lọc của danh sách. */
    public record SubjectGroup(Long subjectId, String subjectCode, String subjectName, long count, long catalogs) {
    }

    /**
     * Một lựa chọn của ô lọc Chủ đề: chủ đề dạy học ({@code kind = topic}) hoặc nhóm của phụ lục ({@code kind = section}),
     * vì có môn ghi chủ đề ở tiêu đề nhóm.
     */
    public record TopicOption(Long subjectId, String subjectName, String kind, String value, long count) {
    }

    @Override
    @Transactional
    public EquipmentNorm create(EquipmentNormRequest request) {
        // Thực thể tự điền theo trường khi trống nên phải xét đối tượng trên yêu cầu.
        if (request.minQuantity() != null && request.normBasis() == null) {
            throw new FieldValidationException("normBasis", "Vui lòng chọn đối tượng");
        }
        EquipmentNorm item = createRow(request);
        requireFormRules(item);
        return item;
    }

    /** Thêm một dòng không xét luật của hộp Thêm, Sửa: dùng cho nhập Excel, nhập văn bản giữ nguyên chữ thông tư. */
    private EquipmentNorm createRow(EquipmentNormRequest request) {
        if (request.code() == null || request.code().isBlank()) {
            request = request.withCode(nextCode(standards.get(request.standard().id())));
        }
        return super.create(request);
    }

    /** Sửa nhiều dòng trong một transaction. Mỗi dòng đi qua {@link #update} nên mọi kiểm tra vẫn áp dụng. */
    @Transactional
    public int updateAll(List<EquipmentNormBatchRequest.Item> items) {
        for (EquipmentNormBatchRequest.Item item : items) {
            updateRow(item.id(), item.changes());
        }
        return items.size();
    }

    /**
     * Thay các dòng của những môn {@code subjectIds} bằng {@code rows} trong một transaction, trả số dòng đã xoá.
     * Xoá và thêm đi qua {@link #delete}, {@link #create} nên mọi kiểm tra vẫn áp dụng. Môn khác giữ nguyên.
     */
    @Transactional
    public int replaceSubjects(Long standardId, java.util.Collection<Long> subjectIds, List<EquipmentNormRequest> rows) {
        EquipmentStandard standard = standards.get(standardId);
        requireEditable(standard);
        List<Long> old = subjectIds.isEmpty() ? List.of() : entityManager().createQuery("""
                SELECT n.id FROM EquipmentNorm n WHERE n.standard = :s AND n.subject.id IN :subjects""", Long.class)
                .setParameter("s", standard).setParameter("subjects", subjectIds).getResultList();
        for (Long id : old) {
            delete(id);
        }
        // Dòng mới có thể trùng mã dòng vừa xoá nên phải flush lệnh xoá trước khi kiểm trùng.
        entityManager().flush();
        for (EquipmentNormRequest row : rows) {
            createRow(row);
        }
        return old.size();
    }

    /** Mọi dòng khớp bộ lọc, không phân trang, theo thứ tự phụ lục. Dùng cho xuất Excel. */
    @Transactional(readOnly = true)
    public List<EquipmentNorm> listAll(ListParams params) {
        return normRepository.findAll(listSpecification(params), Sort.by("sortOrder", "id"));
    }

    /**
     * Nhập nhiều dòng vào một bộ trong một transaction. Mỗi dòng đi qua {@link #create}, thứ tự nối tiếp dòng cuối của bộ.
     */
    @Transactional
    public int importRows(Long standardId, List<EquipmentNormRequest> rows) {
        EquipmentStandard standard = standards.get(standardId);
        requireEditable(standard);
        Integer max = entityManager()
                .createQuery("SELECT max(n.sortOrder) FROM EquipmentNorm n WHERE n.standard = :s", Integer.class)
                .setParameter("s", standard)
                .getSingleResult();
        int order = max == null ? 0 : max;
        for (EquipmentNormRequest row : rows) {
            createRow(row.withSortOrder(++order));
        }
        return rows.size();
    }

    @Transactional(readOnly = true)
    public List<SubjectGroup> groups(ListParams params) {
        CriteriaBuilder cb = entityManager().getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<EquipmentNorm> root = query.from(EquipmentNorm.class);
        Join<EquipmentNorm, Subject> subject = root.join("subject", JoinType.LEFT);
        var predicate = listSpecification(params).toPredicate(root, query, cb);
        // count là số dòng phụ lục, catalogs là số thiết bị khác nhau (một thiết bị có thể ghi ở nhiều chủ đề / lớp).
        query.select(cb.tuple(subject.get("id"), subject.get("code"), subject.get("name"), cb.count(root),
                        cb.countDistinct(root.get("catalog"))))
                .groupBy(subject.get("id"), subject.get("code"), subject.get("name"))
                // Thứ tự môn theo dòng đầu tiên của môn trong phụ lục.
                .orderBy(cb.asc(cb.min(root.get("sortOrder"))));
        if (predicate != null) {
            query.where(predicate);
        }
        List<SubjectGroup> result = new ArrayList<>();
        for (Tuple t : entityManager().createQuery(query).getResultList()) {
            result.add(new SubjectGroup(t.get(0, Long.class), t.get(1, String.class), t.get(2, String.class),
                    t.get(3, Long.class), t.get(4, Long.class)));
        }
        return result;
    }

    /** Chủ đề và nhóm của một bộ tiêu chuẩn, theo thứ tự phụ lục. */
    @Transactional(readOnly = true)
    public List<TopicOption> topics(Long standardId) {
        List<TopicOption> result = new ArrayList<>();
        for (String[] kind : new String[][] {{"topic", "topic"}, {"section", "sectionName"}}) {
            List<Object[]> rows = entityManager().createQuery("""
                    SELECT s.id, s.name, n.%1$s, count(n), min(n.sortOrder)
                    FROM EquipmentNorm n LEFT JOIN n.subject s
                    WHERE n.standard.id = :standard AND n.%1$s IS NOT NULL AND n.active = true
                    GROUP BY s.id, s.name, n.%1$s""".formatted(kind[1]), Object[].class)
                    .setParameter("standard", standardId)
                    .getResultList();
            rows.sort((a, b) -> Integer.compare(a[4] == null ? 0 : (Integer) a[4], b[4] == null ? 0 : (Integer) b[4]));
            for (Object[] r : rows) {
                result.add(new TopicOption((Long) r[0], (String) r[1], kind[0], (String) r[2], (Long) r[3]));
            }
        }
        return result;
    }

    @Override
    protected List<String> searchFields() {
        return List.of("code", "name", "topic", "sectionName");
    }

    @Override
    protected void applyCreate(EquipmentNorm item, EquipmentNormRequest request) {
        item.setStandard(standards.get(request.standard().id()));
        requireEditable(item.getStandard());
        item.setCatalog(ref(request.catalog(), catalogs::get));
        item.setEquipmentType(ref(request.equipmentType(), equipmentTypes::get));
        item.setSubject(ref(request.subject(), subjects::get));
        item.setGrade(ref(request.grade(), grades::get));
        item.setRoomType(ref(request.roomType(), roomTypes::get));
        item.setMinQuantity(request.minQuantity());
        item.setUnit(ref(request.unit(), units::get));
        item.setNormBasis(request.normBasis());
        item.setBasisSize(request.basisSize());
        item.setQuantityText(blankToNull(request.quantityText()));
        item.setUnitText(blankToNull(request.unitText()));
        item.setGradeLevels(blankToNull(request.gradeLevels()));
        item.setItemNo(blankToNull(request.itemNo()));
        item.setSectionName(blankToNull(request.sectionName()));
        item.setTopic(blankToNull(request.topic()));
        item.setPurpose(blankToNull(request.purpose()));
        item.setDescription(blankToNull(request.description()));
        item.setForTeacher(Boolean.TRUE.equals(request.forTeacher()));
        item.setForStudent(Boolean.TRUE.equals(request.forStudent()));
        item.setOptional(Boolean.TRUE.equals(request.optional()));
        item.setSourceDocument(documentOf(item.getStandard(), request.sourceDocument()));
        if (item.getEffectiveFrom() == null) {
            item.setEffectiveFrom(LocalDate.now(VN));
        }
        inheritFromCatalog(item);
        applyBasis(item, request.legalDocument());
        // Bộ đang áp dụng: dòng mới tự gắn thiết bị chuẩn, cùng cấp + môn + tên thì dùng lại.
        if (item.getCatalog() == null && item.getStandard().getStatus() == StandardStatus.ACTIVE
                && item.getStandard().getEducationLevel() != null) {
            item.setCatalog(catalogs.ensureForStandard(item.getStandard().getEducationLevel(), item.getSubject(),
                    item.getName(), item.getEquipmentType(), item.getUnit(), item.getDescription(), item.isForTeacher(),
                    item.isForStudent(), legalBasisOf(item.getStandard())));
            inheritFromCatalog(item);
        }
        requireQuantityAndGrades(item);
        applyAdjustment(item, request.adjustment());
    }

    /** Sửa một dòng thì cập nhật luôn thiết bị chuẩn của nó và tên các dòng khác cùng thiết bị. */
    @Override
    @Transactional
    public EquipmentNorm update(Long id, EquipmentNormPatchRequest request) {
        EquipmentNorm item = updateRow(id, request);
        requireFormRules(item);
        return item;
    }

    private EquipmentNorm updateRow(Long id, EquipmentNormPatchRequest request) {
        EquipmentNorm item = super.update(id, request);
        entityManager().flush();
        publish(new EquipmentNormChanged(item.getId(), "Sở sửa dòng danh mục", false));
        EquipmentCatalog catalog = item.getCatalog();
        if (catalog != null && catalog.getOwnerSchool() == null) {
            catalogs.syncFromStandard(catalog, item.getName(), item.getSubject(), item.getEquipmentType(), item.getUnit(),
                    item.getDescription(), item.isForTeacher(), item.isForStudent());
            entityManager().createQuery(
                    "UPDATE EquipmentNorm n SET n.name = :name WHERE n.catalog = :c AND n.id <> :id")
                    .setParameter("name", item.getName()).setParameter("c", catalog).setParameter("id", item.getId())
                    .executeUpdate();
        }
        return item;
    }

    /** Xoá dòng cuối cùng của một thiết bị chuẩn thì thiết bị cũng rời danh mục tối thiểu. */
    @Override
    @Transactional
    public EquipmentNorm delete(Long id) {
        publish(new EquipmentNormChanged(id, "Sở xoá dòng khỏi danh mục", true));
        EquipmentNorm item = super.delete(id);
        EquipmentCatalog catalog = item.getCatalog();
        if (catalog != null) {
            entityManager().flush();
            Long left = entityManager().createQuery(
                    "SELECT count(n) FROM EquipmentNorm n WHERE n.catalog = :c", Long.class)
                    .setParameter("c", catalog).getSingleResult();
            if (left == 0) {
                catalogs.releaseFromStandard(catalog.getId());
            }
        }
        return item;
    }

    /** Căn cứ ghi trên thiết bị chuẩn mới: số hiệu các văn bản của bộ. */
    private static String legalBasisOf(EquipmentStandard standard) {
        return standard.getDocuments().stream().map(EquipmentStandardDocument::getDocumentNo)
                .filter(no -> no != null && !no.isBlank()).collect(java.util.stream.Collectors.joining(", "));
    }

    @Override
    protected void applyUpdate(EquipmentNorm item, EquipmentNormPatchRequest request) {
        requireEditable(item.getStandard());
        applyBasis(item, request.legalDocument());
        if (request.standard() != null && request.standard().id() != null) {
            item.setStandard(standards.get(request.standard().id()));
            requireEditable(item.getStandard());
        }
        // Không gửi là để nguyên, id null là xoá.
        if (request.catalog() != null) {
            item.setCatalog(ref(request.catalog(), catalogs::get));
        }
        if (request.equipmentType() != null) {
            item.setEquipmentType(ref(request.equipmentType(), equipmentTypes::get));
        }
        if (request.subject() != null) {
            item.setSubject(ref(request.subject(), subjects::get));
        }
        if (request.grade() != null) {
            item.setGrade(ref(request.grade(), grades::get));
        }
        if (request.roomType() != null) {
            item.setRoomType(ref(request.roomType(), roomTypes::get));
        }
        if (request.minQuantity() != null) {
            item.setMinQuantity(request.minQuantity());
        }
        if (request.unit() != null) {
            item.setUnit(ref(request.unit(), units::get));
        }
        if (request.normBasis() != null) {
            item.setNormBasis(request.normBasis());
        }
        if (request.basisSize() != null) {
            item.setBasisSize(request.basisSize() <= 1 ? null : request.basisSize());
        }
        if (request.quantityText() != null) {
            item.setQuantityText(blankToNull(request.quantityText()));
        }
        if (request.unitText() != null) {
            item.setUnitText(blankToNull(request.unitText()));
        }
        if (request.gradeLevels() != null) {
            item.setGradeLevels(blankToNull(request.gradeLevels()));
        }
        if (request.itemNo() != null) {
            item.setItemNo(blankToNull(request.itemNo()));
        }
        if (request.sectionName() != null) {
            item.setSectionName(blankToNull(request.sectionName()));
        }
        if (request.topic() != null) {
            item.setTopic(blankToNull(request.topic()));
        }
        if (request.purpose() != null) {
            item.setPurpose(blankToNull(request.purpose()));
        }
        if (request.description() != null) {
            item.setDescription(blankToNull(request.description()));
        }
        if (request.forTeacher() != null) {
            item.setForTeacher(request.forTeacher());
        }
        if (request.forStudent() != null) {
            item.setForStudent(request.forStudent());
        }
        if (request.optional() != null) {
            item.setOptional(request.optional());
        }
        if (request.sourceDocument() != null) {
            item.setSourceDocument(documentOf(item.getStandard(), request.sourceDocument()));
        } else if (item.getSourceDocument() != null
                && !item.getSourceDocument().getStandard().getId().equals(item.getStandard().getId())) {
            // Đổi bộ mà không chọn lại văn bản thì bỏ văn bản cũ vì nó thuộc bộ khác.
            item.setSourceDocument(null);
        }
        inheritFromCatalog(item);
        requireQuantityAndGrades(item);
        // Điều chỉnh sửa trực tiếp trên dòng đang áp dụng, có hiệu lực ngay.
        if (request.adjustment() != null) {
            applyAdjustment(item, request.adjustment());
        }
    }

    /** Lớp của từng cấp học, phải khớp với {@link AppendixParser}. */
    private static final java.util.Map<String, java.util.Set<Integer>> LEVEL_GRADES = java.util.Map.of(
            "TH", java.util.Set.of(1, 2, 3, 4, 5), "THCS", java.util.Set.of(6, 7, 8, 9),
            "THPT", java.util.Set.of(10, 11, 12));

    /**
     * Số tối thiểu phải hợp đơn vị (0,5 "cái" là nhập nhầm), lớp áp dụng phải thuộc cấp học của bộ và không lặp.
     * Phải gọi sau {@link #inheritFromCatalog} vì đơn vị có thể lấy từ thiết bị chuẩn.
     */
    /** Luật của hộp Thêm, Sửa dòng (Báo cáo 3 mục 2.5): môn, Cần có > 0, ĐVT và đối tượng khi có số, GV hoặc HS. */
    private static void requireFormRules(EquipmentNorm item) {
        if (item.getSubject() == null) {
            throw new FieldValidationException("subject", "Vui lòng chọn môn / hoạt động");
        }
        if (item.getMinQuantity() != null) {
            if (item.getMinQuantity().signum() <= 0) {
                throw new FieldValidationException("minQuantity", "Phải lớn hơn 0");
            }
            if (item.getUnit() == null) {
                throw new FieldValidationException("unit", "Vui lòng chọn ĐVT");
            }
        }
        if (!item.isForTeacher() && !item.isForStudent()) {
            throw new FieldValidationException("forTeacher", "Vui lòng chọn giáo viên hoặc học sinh");
        }
    }

    private static void requireQuantityAndGrades(EquipmentNorm item) {
        if (item.getUnit() != null && !Unit.accepts(item.getUnit(), item.getMinQuantity())) {
            throw new FieldValidationException("minQuantity",
                    "Đơn vị %s không nhận số lẻ".formatted(item.getUnit().getName()));
        }
        String grades = item.getGradeLevels();
        if (grades == null || grades.isBlank()) {
            return;
        }
        String levelCode = item.getStandard() == null || item.getStandard().getEducationLevel() == null ? null
                : item.getStandard().getEducationLevel().getCode();
        java.util.Set<Integer> allowed = levelCode == null ? null : LEVEL_GRADES.get(levelCode.toUpperCase(java.util.Locale.ROOT));
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (String part : grades.split(",")) {
            int grade = Integer.parseInt(part.trim());
            if (!seen.add(grade)) {
                throw new FieldValidationException("gradeLevels", "Lớp " + grade + " ghi hai lần");
            }
            if (allowed != null && !allowed.contains(grade)) {
                throw new FieldValidationException("gradeLevels", "Lớp %d không thuộc cấp %s (lớp %s)".formatted(
                        grade, levelCode, allowed.stream().sorted().map(String::valueOf)
                                .collect(java.util.stream.Collectors.joining(", "))));
            }
        }
    }

    /** Tài khoản trường chỉ thấy dòng thuộc bộ tiêu chuẩn của cấp học trường mình. */
    private Specification<EquipmentNorm> levelScope() {
        Long levelId = callerLevel.educationLevelId();
        return levelId == null ? Specification.unrestricted()
                : (root, q, cb) -> cb.equal(root.get("standard").get("educationLevel").get("id"), levelId);
    }

    /**
     * Bộ lọc riêng. {@code gradeLevel=7} lấy cả dòng không ghi lớp (mọi lớp), {@code target=teacher|student} là đối tượng
     * sử dụng, {@code at} / {@code upcoming} xem {@link #dateScope}.
     */
    @Override
    protected Specification<EquipmentNorm> extraFilters(ListParams params) {
        List<Specification<EquipmentNorm>> specs = new ArrayList<>(List.of(
                levelScope(),
                CatalogSpecifications.referenceFilter(params, "standard"),
                CatalogSpecifications.referenceFilter(params, "catalog"),
                CatalogSpecifications.referenceFilter(params, "equipmentType"),
                CatalogSpecifications.referenceFilter(params, "subject"),
                // Căn cứ: thông tư của dòng.
                CatalogSpecifications.referenceFilter(params, "sourceDocument")));
        for (ListParams.Criterion c : params.filters()) {
            if (c.value() == null || c.value().isBlank()) {
                continue;
            }
            switch (c.field()) {
                case "gradeLevel" -> {
                    String grade = c.value().replaceAll("\\D", "");
                    if (!grade.isEmpty()) {
                        specs.add((root, q, cb) -> cb.or(cb.isNull(root.get("gradeLevels")),
                                cb.like(cb.concat(cb.concat(",", root.get("gradeLevels")), ","),
                                        "%," + grade + ",%")));
                    }
                }
                case "target" -> {
                    String field = switch (c.value()) {
                        case "teacher" -> "forTeacher";
                        case "student" -> "forStudent";
                        default -> null;
                    };
                    if (field != null) {
                        specs.add((root, q, cb) -> cb.isTrue(root.get(field)));
                    }
                }
                // Giá trị lấy từ /topics.
                case "topic", "sectionName" -> specs.add((root, q, cb) -> cb.equal(root.get(c.field()), c.value()));
                // Chỉ lấy dòng của bộ đang áp dụng, để hồ sơ thiết bị không lặp dòng của các bộ cũ.
                case "standardStatus" -> specs.add((root, q, cb) -> cb.equal(
                        root.get("standard").get("status").as(String.class), c.value().toUpperCase()));
                case "normBasis" -> specs.add((root, q, cb) -> cb.equal(root.get("normBasis").as(String.class),
                        c.value().toUpperCase()));
                // active: còn áp dụng hôm nay. stopped: Sở đã ngừng, kể cả ngừng từ năm học sau.
                // expired: đã qua ngày thôi áp dụng mà không do Sở ngừng.
                case "validity" -> {
                    LocalDate today = LocalDate.now(VN);
                    switch (c.value()) {
                        case "active" -> specs.add((root, q, cb) -> cb.or(cb.isNull(root.get("effectiveTo")),
                                cb.greaterThan(root.get("effectiveTo"), today)));
                        case "stopped" -> specs.add((root, q, cb) -> cb.isNotNull(root.get("endDocument")));
                        case "expired" -> specs.add((root, q, cb) -> cb.and(cb.isNull(root.get("endDocument")),
                                cb.lessThanOrEqualTo(root.get("effectiveTo"), today)));
                        default -> {
                        }
                    }
                }
                // true: kiểu điều chỉnh khác NONE.
                case "adjustable" -> {
                    boolean allowed = "true".equalsIgnoreCase(c.value());
                    specs.add((root, q, cb) -> allowed ? cb.notEqual(root.get("adjustKind"), AdjustKind.NONE)
                            : cb.equal(root.get("adjustKind"), AdjustKind.NONE));
                }
                case "at", "upcoming" -> {
                }
                default -> {
                }
            }
        }
        specs.add(dateScope(params));
        return Specification.allOf(specs);
    }

    /**
     * {@code at=YYYY-MM-DD} lấy dòng áp dụng vào ngày đó, thêm {@code upcoming=true} thì kèm dòng bắt đầu sau ngày đó.
     * Không có {@code at} mà lọc {@code standardStatus=ACTIVE} thì tính theo hôm nay. Bộ nháp không lọc ngày.
     */
    private static Specification<EquipmentNorm> dateScope(ListParams params) {
        String at = null;
        boolean upcoming = false;
        boolean activeOnly = false;
        for (ListParams.Criterion c : params.filters()) {
            if (c.field().equals("at")) {
                at = c.value();
            } else if (c.field().equals("upcoming")) {
                upcoming = "true".equalsIgnoreCase(c.value());
            } else if (c.field().equals("standardStatus")) {
                activeOnly = "ACTIVE".equalsIgnoreCase(c.value());
            }
        }
        if (at == null && !activeOnly) {
            return Specification.unrestricted();
        }
        LocalDate day;
        try {
            day = at == null || at.isBlank() ? LocalDate.now(VN) : LocalDate.parse(at);
        } catch (DateTimeParseException e) {
            throw new FieldValidationException("at", "Ngày xem không hợp lệ");
        }
        boolean future = upcoming;
        return (root, q, cb) -> {
            // Chỉ loại dòng đã thôi áp dụng. Dòng có ngày bắt đầu ở tương lai vẫn hiện.
            var on = cb.or(cb.isNull(root.get("effectiveTo")), cb.greaterThan(root.get("effectiveTo"), day));
            var draft = cb.equal(root.get("standard").get("status"), StandardStatus.DRAFT);
            return future ? cb.or(draft, on, cb.greaterThan(root.get("effectiveFrom"), day)) : cb.or(draft, on);
        };
    }

    /** Loại, môn, đơn vị để trống thì lấy theo thiết bị đã chọn. */
    private static void inheritFromCatalog(EquipmentNorm item) {
        EquipmentCatalog catalog = item.getCatalog();
        if (catalog == null) {
            return;
        }
        if (item.getEquipmentType() == null) {
            item.setEquipmentType(catalog.getEquipmentType());
        }
        if (item.getSubject() == null) {
            item.setSubject(catalog.getSubject());
        }
        if (item.getUnit() == null) {
            item.setUnit(catalog.getUnit());
        }
    }

    /** Bộ đang áp dụng chỉ xoá được dòng chưa trường nào dùng. Dòng đã dùng thì ngừng áp dụng bằng {@link #stop}. */
    @Override
    protected void beforeDelete(EquipmentNorm item) {
        requireEditable(item.getStandard());
        if (item.getStandard().getStatus() == StandardStatus.ACTIVE && inUse(item)) {
            throw new ConflictException("Thiết bị đã được trường dùng — không xoá được, chỉ ngừng áp dụng.");
        }
    }

    /** Dòng đã được dùng chưa: thiết bị của nó có phiếu, đề xuất, điều chỉnh, thiết bị của trường… trỏ tới. */
    @Transactional(readOnly = true)
    public boolean inUse(Long id) {
        return inUse(get(id));
    }

    private boolean inUse(EquipmentNorm item) {
        return item.getCatalog() != null && catalogs.referencedOutside(item.getCatalog().getId(), NOT_USAGE);
    }

    /**
     * Ngừng áp dụng một dòng từ một năm học. {@code effective_to} là ngày bắt đầu năm học đó, từ ngày này dòng không còn
     * áp dụng nên tính đủ / thiếu và báo cáo bỏ qua. Báo cáo đã lưu và thiết bị của trường không đổi.
     */
    @Transactional
    public EquipmentNorm stop(Long id, IdRef legalRef, IdRef yearRef) {
        EquipmentNorm item = getWritable(id);
        if (item.getStandard().getStatus() != StandardStatus.ACTIVE) {
            throw new FieldValidationException("standard", "Chỉ ngừng được dòng của bộ đang áp dụng");
        }
        if (legalRef == null || legalRef.id() == null) {
            throw new FieldValidationException("legalDocument", "Vui lòng chọn văn bản căn cứ");
        }
        if (yearRef == null || yearRef.id() == null) {
            throw new FieldValidationException("schoolYear", "Vui lòng chọn năm học");
        }
        SchoolYear year = schoolYears.get(yearRef.id());
        if (year.getStartDate() == null) {
            throw new FieldValidationException("schoolYear", "Năm học chưa có ngày bắt đầu");
        }
        LocalDate to = year.getStartDate();
        if (item.getEffectiveFrom() != null && !to.isAfter(item.getEffectiveFrom())) {
            throw new FieldValidationException("schoolYear",
                    "Năm học phải sau ngày áp dụng của thiết bị (" + DAY.format(item.getEffectiveFrom()) + ")");
        }
        LegalDocument legal = legalDocuments.get(legalRef.id());
        item.setEndDocument(standardDocumentFor(item.getStandard(), legal));
        item.setEffectiveTo(to);
        entityManager().flush();
        publish(new EquipmentNormChanged(item.getId(), "Sở ngừng áp dụng dòng từ " + year.getName().toLowerCase(), true));
        loadForResponse(item);
        return item;
    }

    private ApplicationEventPublisher events;

    @Autowired
    void setEvents(ApplicationEventPublisher events) {
        this.events = events;
    }

    private void publish(EquipmentNormChanged event) {
        if (events != null) {
            events.publishEvent(event);
        }
    }

    /** Các nhóm "chọn trong nhóm" của một môn trong một bộ, theo thứ tự phụ lục. */
    @Transactional(readOnly = true)
    public List<AdjustGroup> adjustGroups(Long standardId, Long subjectId) {
        var query = entityManager().createQuery("""
                SELECT n.adjustGroup, n.adjustGroupPick, n.name, n.id FROM EquipmentNorm n
                WHERE n.standard.id = :s AND n.adjustKind = :kind AND n.adjustGroup IS NOT NULL AND """
                        + (subjectId == null ? " n.subject IS NULL" : " n.subject.id = :subject")
                        + " ORDER BY n.sortOrder, n.id", Object[].class)
                .setParameter("s", standardId).setParameter("kind", AdjustKind.CHOOSE_IN_GROUP);
        if (subjectId != null) {
            query.setParameter("subject", subjectId);
        }
        Map<String, AdjustGroup> groups = new LinkedHashMap<>();
        for (Object[] r : query.getResultList()) {
            AdjustGroup g = groups.computeIfAbsent((String) r[0], k -> new AdjustGroup(k, (Integer) r[1], new ArrayList<>()));
            g.items().add(new Member((Long) r[3], (String) r[2]));
        }
        return List.copyOf(groups.values());
    }

    /**
     * Gán điều chỉnh, thay cả khối. Mỗi kiểu chỉ giữ ô của kiểu đó, trừ NONE đều bắt buộc có câu căn cứ trong thông tư.
     * Thiết bị dùng chung nằm ở bảng nối, nhật ký tự động không ghi được nên phải ghi tay.
     */
    private void applyAdjustment(EquipmentNorm item, NormAdjustmentRequest a) {
        AdjustKind kind = a == null || a.kind() == null ? AdjustKind.NONE : a.kind();
        String sharedBefore = sharedText(item.getAdjustShared());
        item.setAdjustKind(kind);
        item.setAdjustQuantity(null);
        item.setAdjustBasis(null);
        item.setAdjustBasisSize(null);
        item.setAdjustCondition(null);
        item.setAdjustSubstituteCatalog(null);
        item.setAdjustSubstituteText(null);
        item.setAdjustSubstituteRequired(false);
        item.setAdjustGroup(null);
        item.setAdjustGroupPick(null);
        item.setAdjustBasisText(null);
        Set<EquipmentCatalog> shared = new LinkedHashSet<>();
        if (kind != AdjustKind.NONE) {
            String basisText = blankToNull(a.basisText());
            if (basisText == null) {
                throw new FieldValidationException("adjustment.basisText", "Vui lòng nhập câu căn cứ trong thông tư");
            }
            item.setAdjustBasisText(basisText.trim());
        }
        Long own = item.getCatalog() == null ? null : item.getCatalog().getId();
        switch (kind) {
            case REDUCE -> {
                NormAdjustments.checkReduce(item.getMinQuantity(), item.getNormBasis(), item.getBasisSize(),
                        a.quantity(), a.basis(), a.basisSize());
                String condition = blankToNull(a.condition());
                if (condition == null) {
                    throw new FieldValidationException("adjustment.condition", "Vui lòng nhập khi nào được giảm");
                }
                item.setAdjustQuantity(a.quantity());
                item.setAdjustBasis(a.basis());
                item.setAdjustBasisSize(a.basisSize());
                item.setAdjustCondition(condition.trim());
            }
            case SUBSTITUTE -> {
                EquipmentCatalog by = ref(a.substituteCatalog(), catalogs::get);
                String text = blankToNull(a.substituteText());
                if (by == null && text == null) {
                    throw new FieldValidationException("adjustment.substituteCatalog",
                            "Vui lòng chọn thiết bị hoặc ghi hình thức thay thế");
                }
                if (by != null && text != null) {
                    throw new FieldValidationException("adjustment.substituteText",
                            "Chỉ chọn một: thiết bị trong danh mục hoặc hình thức khác");
                }
                if (by != null && by.getId().equals(own)) {
                    throw new FieldValidationException("adjustment.substituteCatalog", "Không thay bằng chính thiết bị này");
                }
                item.setAdjustSubstituteCatalog(by);
                item.setAdjustSubstituteText(text == null ? null : text.trim());
                item.setAdjustSubstituteRequired(Boolean.TRUE.equals(a.substituteRequired()));
            }
            case SHARED -> {
                for (IdRef r : a.shared() == null ? List.<IdRef>of() : a.shared()) {
                    if (r == null || r.id() == null) {
                        continue;
                    }
                    if (r.id().equals(own)) {
                        throw new FieldValidationException("adjustment.shared", "Không dùng chung với chính thiết bị này");
                    }
                    shared.add(catalogs.get(r.id()));
                }
                if (shared.isEmpty()) {
                    throw new FieldValidationException("adjustment.shared", "Vui lòng chọn ít nhất một thiết bị dùng chung");
                }
            }
            case CHOOSE_IN_GROUP -> {
                String group = blankToNull(a.group());
                if (group == null) {
                    throw new FieldValidationException("adjustment.group", "Vui lòng chọn hoặc đặt tên nhóm");
                }
                if (a.groupPick() == null || a.groupPick() < 1) {
                    throw new FieldValidationException("adjustment.groupPick", "Số được chọn ít nhất là 1");
                }
                item.setAdjustGroup(group.trim());
                item.setAdjustGroupPick(a.groupPick());
                syncGroup(item);
            }
            case NONE -> {
            }
        }
        item.getAdjustShared().clear();
        item.getAdjustShared().addAll(shared);
        if (item.getId() != null) {
            dataChanges.record("equipment_norms", item.getId(), item.getCode() + " · " + item.getName(), "adjustShared",
                    sharedBefore, sharedText(shared));
        }
    }

    /**
     * Số được chọn phải ít hơn số thiết bị của nhóm (nhóm mới có một thiết bị thì chưa kiểm được).
     * Số này chung cho cả nhóm nên lưu một dòng là cập nhật mọi dòng cùng nhóm.
     */
    private void syncGroup(EquipmentNorm item) {
        String sameGroup = "n.standard = :s AND n.adjustKind = :kind AND lower(n.adjustGroup) = lower(:g)"
                + (item.getSubject() == null ? " AND n.subject IS NULL" : " AND n.subject = :subject")
                + (item.getId() == null ? "" : " AND n.id <> :id");
        var count = entityManager().createQuery("SELECT count(n) FROM EquipmentNorm n WHERE " + sameGroup, Long.class);
        var update = entityManager().createQuery("UPDATE EquipmentNorm n SET n.adjustGroupPick = :pick WHERE " + sameGroup);
        for (var query : List.of(count, update)) {
            query.setParameter("s", item.getStandard()).setParameter("kind", AdjustKind.CHOOSE_IN_GROUP)
                    .setParameter("g", item.getAdjustGroup());
            if (item.getSubject() != null) {
                query.setParameter("subject", item.getSubject());
            }
            if (item.getId() != null) {
                query.setParameter("id", item.getId());
            }
        }
        long total = count.getSingleResult() + 1;
        if (total >= 2 && item.getAdjustGroupPick() >= total) {
            throw new FieldValidationException("adjustment.groupPick",
                    "Nhóm có " + total + " thiết bị — số được chọn phải ít hơn " + total);
        }
        update.setParameter("pick", item.getAdjustGroupPick()).executeUpdate();
    }

    /** Giá trị ghi nhật ký của tập dùng chung, ví dụ "THCS-20-014, THCS-20-015". */
    private static String sharedText(Collection<EquipmentCatalog> items) {
        String text = items.stream().map(c -> Objects.requireNonNullElse(c.getCode(), c.getName()))
                .sorted(Comparator.naturalOrder()).collect(Collectors.joining(", "));
        return text.isEmpty() ? null : text;
    }

    /**
     * Xoá một dòng theo văn bản căn cứ. Ghi văn bản và ngày hiệu lực lên dòng trước khi xoá để nhật ký giữ lại căn cứ.
     */
    @Transactional
    public EquipmentNorm remove(Long id, IdRef legalRef) {
        EquipmentNorm item = getWritable(id);
        if (legalRef == null || legalRef.id() == null) {
            throw new FieldValidationException("legalDocument", "Vui lòng chọn văn bản căn cứ của lần xoá");
        }
        LegalDocument legal = legalDocuments.get(legalRef.id());
        item.setEndDocument(standardDocumentFor(item.getStandard(), legal));
        item.setEffectiveTo(legal.getEffectiveFrom().isAfter(item.getEffectiveFrom())
                ? legal.getEffectiveFrom() : null);
        entityManager().flush();
        return delete(id);
    }

    /**
     * Gán văn bản căn cứ cho dòng, ngày hiệu lực của văn bản thành ngày áp dụng của dòng. Bộ đang áp dụng bắt buộc có.
     * Bộ nháp không gửi văn bản (nhập Excel, đọc phụ lục) thì giữ căn cứ đang có.
     */
    private void applyBasis(EquipmentNorm item, IdRef legalRef) {
        if (item.getStandard() == null) {
            return;
        }
        if (legalRef == null || legalRef.id() == null) {
            if (item.getStandard().getStatus() == StandardStatus.ACTIVE) {
                throw new FieldValidationException("legalDocument", "Vui lòng chọn văn bản căn cứ");
            }
            return;
        }
        LegalDocument legal = legalDocuments.get(legalRef.id());
        item.setSourceDocument(standardDocumentFor(item.getStandard(), legal));
        item.setEffectiveFrom(legal.getEffectiveFrom());
    }

    /** Văn bản của bộ khớp số hiệu với văn bản đã chọn, chưa có thì thêm vào với vai trò sửa đổi. */
    private EquipmentStandardDocument standardDocumentFor(EquipmentStandard standard, LegalDocument legal) {
        for (EquipmentStandardDocument d : standard.getDocuments()) {
            if (d.getDocumentNo() != null && d.getDocumentNo().trim().equalsIgnoreCase(legal.getCode().trim())) {
                return d;
            }
        }
        EquipmentStandardDocument d = new EquipmentStandardDocument(standard);
        d.setDocumentRole(standard.getDocuments().isEmpty() ? DocumentRole.MAIN : DocumentRole.AMENDMENT);
        d.setDocumentNo(legal.getCode());
        d.setDocumentName(legal.getName());
        d.setIssuingAuthority(legal.getIssuer());
        d.setIssueDate(legal.getIssuedOn());
        d.setEffectiveDate(legal.getEffectiveFrom());
        d.setSortOrder(standard.getDocuments().stream().map(EquipmentStandardDocument::getSortOrder)
                .filter(java.util.Objects::nonNull).max(Integer::compareTo).orElse(0) + 1);
        standard.getDocuments().add(d);
        entityManager().persist(d);
        return d;
    }

    /** Mã dòng chỉ duy nhất trong một bộ, vì bộ mới chép nguyên mã của bộ cũ. */
    @Override
    protected Optional<EquipmentNorm> findSameCode(EquipmentNorm item, String code) {
        if (item == null || item.getStandard() == null) {
            return super.findSameCode(item, code);
        }
        return entityManager().createQuery(
                "SELECT n FROM EquipmentNorm n WHERE n.standard = :s AND lower(n.code) = lower(:c)", EquipmentNorm.class)
                .setParameter("s", item.getStandard()).setParameter("c", code)
                .getResultList().stream().findFirst();
    }

    /** Bộ nháp và bộ đang áp dụng được thêm / sửa / xoá dòng, bộ đã hết hiệu lực thì chỉ xem. */
    private static void requireEditable(EquipmentStandard standard) {
        if (standard != null && standard.getStatus() == StandardStatus.RETIRED) {
            throw new FieldValidationException("standard", "Bộ đã hết hiệu lực — chỉ xem, không sửa.");
        }
    }

    /** Mã kế tiếp của cấp học, ví dụ {@code DM-THCS-0712}. */
    private String nextCode(EquipmentStandard standard) {
        String level = standard.getEducationLevel() == null ? "KHAC" : standard.getEducationLevel().getCode();
        String prefix = "DM-" + level + "-";
        int max = 0;
        for (String code : entityManager()
                .createQuery("SELECT n.code FROM EquipmentNorm n WHERE n.code LIKE :p", String.class)
                .setParameter("p", prefix + "%")
                .getResultList()) {
            Matcher m = NUMBERED.matcher(code);
            if (m.matches()) {
                max = Math.max(max, Integer.parseInt(m.group(1)));
            }
        }
        return prefix + String.format("%04d", max + 1);
    }

    private static <R> R ref(IdRef ref, Function<Long, R> loader) {
        return ref == null || ref.id() == null ? null : loader.apply(ref.id());
    }

    private static EquipmentStandardDocument documentOf(EquipmentStandard standard, IdRef ref) {
        if (ref == null || ref.id() == null) {
            return null;
        }
        return standard.getDocuments().stream()
                .filter(d -> ref.id().equals(d.getId()))
                .findFirst()
                .orElseThrow(() -> new FieldValidationException(
                        "sourceDocument", "Văn bản này không thuộc bộ tiêu chuẩn đã chọn"));
    }
}
