package com.g123.sfems.module.school.intake;

import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.module.school.facility.CampusScope.CampusLabel;
import com.g123.sfems.domain.catalog.acquisitionmethod.AcquisitionMethod;
import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.catalog.equipmentcatalog.TrackingType;
import com.g123.sfems.domain.catalog.originsource.OriginRule;
import com.g123.sfems.domain.catalog.originsource.OriginSource;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.intake.EquipmentIntakeDocument;
import com.g123.sfems.domain.school.intake.EquipmentIntakeLine;
import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.acquisitionmethod.AcquisitionMethodService;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.catalog.originsource.OriginSourceService;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.equipment.EquipmentService;
import com.g123.sfems.module.school.facility.RoomService;
import com.g123.sfems.module.school.voucher.VoucherSpecs;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.data.RecordAccess;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.LockModeType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.g123.sfems.module.school.voucher.VoucherForms;
import java.math.BigDecimal;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import java.time.LocalDate;
import org.hibernate.Hibernate;
import com.g123.sfems.module.school.voucher.InventoryFindings;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.validation.FieldRule;

/**
 * Nghiệp vụ phiếu ghi tăng: lập, sửa khi còn nháp, trình, duyệt. Lần duyệt cuối mới sinh thiết bị vào sổ,
 * theo số thực nhận chứ không theo số trên chứng từ, và cùng giao dịch với việc hoàn tất phiếu.
 * Phiếu đã hoàn tất không sửa được.
 */
@Transactional(readOnly = true)
@Service
public class EquipmentIntakeService implements RecordAccess {

    /** Ngày ghi tăng và ngày chứng từ tính theo giờ Việt Nam. */
    private static final java.time.ZoneId VIETNAM = java.time.ZoneId.of("Asia/Ho_Chi_Minh");

    public static final String RESOURCE_NAME = "equipment_intakes";


    private static final Set<String> SORTABLE =
            Set.of("id", "code", "intakeDate", "documentDate", "status", "createdAt", "updatedAt");

    /** Phiếu mới nhất lên đầu. */
    private static final Sort DEFAULT_SORT =
            Sort.by(Sort.Order.desc("intakeDate"), Sort.Order.desc("id"));

    private final EquipmentIntakeRepository repository;
    private final RowLevelSecurity rowLevel;
    private final SchoolService schools;
    private final RowLevelPrincipalResolver principals;
    private final EquipmentCatalogService catalogs;
    private final RoomService rooms;
    private final OriginSourceService originSources;
    private final AcquisitionMethodService acquisitionMethods;
    private final EquipmentService equipment;
    private final VoucherWorkflow workflow;
    private final EntityManager entityManager;
    private final VoucherForms forms;
    private final SchoolYearService schoolYears;
    private final VoucherCampus campus;

    /** Cơ sở của phiếu suy theo phòng nhận của các dòng, không dòng nào có phòng thì là cơ sở chính. */
    public static final VoucherCampus.Shape CAMPUS_SHAPE = VoucherCampus.Shape.of(List.of(), List.of(),
            new VoucherCampus.Line("lines", List.of("room"), List.of()));

    public EquipmentIntakeService(
            EquipmentIntakeRepository repository,
            RowLevelSecurity rowLevel,
            SchoolService schools,
            RowLevelPrincipalResolver principals,
            EquipmentCatalogService catalogs,
            RoomService rooms,
            OriginSourceService originSources,
            AcquisitionMethodService acquisitionMethods,
            EquipmentService equipment,
            VoucherWorkflow workflow,
            EntityManager entityManager,
            VoucherForms forms,
            SchoolYearService schoolYears,
            VoucherCampus campus) {
        this.repository = repository;
        this.rowLevel = rowLevel;
        this.schools = schools;
        this.principals = principals;
        this.catalogs = catalogs;
        this.rooms = rooms;
        this.originSources = originSources;
        this.acquisitionMethods = acquisitionMethods;
        this.equipment = equipment;
        this.workflow = workflow;
        this.entityManager = entityManager;
        this.forms = forms;
        this.schoolYears = schoolYears;
        this.campus = campus;
        campus.register(EquipmentIntake.class, CAMPUS_SHAPE);
    }

    public Page<EquipmentIntake> list(ListParams params) {
        Specification<EquipmentIntake> awaiting = VoucherSpecs.awaitingMe(params)
                ? workflow.<EquipmentIntake>awaitingMe().and(campus.solelyPinned(CAMPUS_SHAPE)) : Specification.unrestricted();
        Page<EquipmentIntake> page = repository.findAll(
                rowLevel.<EquipmentIntake>scope(EquipmentIntake.class, Action.READ)
                        .and(campus.pinned(CAMPUS_SHAPE))
                        .and(campus.filter(CAMPUS_SHAPE, params))
                        .and(awaiting)
                        .and(EquipmentIntakeSpecifications.from(params))
                        .and(CatalogSpecifications.referenceFilter(params, "school"))
                        .and(CatalogSpecifications.referenceFilter(params, "originSource"))
                        .and(CatalogSpecifications.referenceFilter(params, "acquisitionMethod")),
                params.pageable(SORTABLE, DEFAULT_SORT));
        page.getContent().forEach(EquipmentIntakeService::withLines);
        return page;
    }

    public EquipmentIntake get(Long id) {
        return withLines(repository.findOne(rowLevel.byId(EquipmentIntake.class, Action.READ, id)
                        .and(campus.pinned(CAMPUS_SHAPE)))
                .orElseThrow(() -> new ResourceNotFoundException("EquipmentIntake", id)));
    }

    public List<EquipmentIntake> getMany(List<Long> ids) {
        List<EquipmentIntake> rows = repository.findAll(rowLevel.byIds(EquipmentIntake.class, Action.READ, ids)
                .and(campus.pinned(CAMPUS_SHAPE)));
        rows.forEach(EquipmentIntakeService::withLines);
        return rows;
    }

    /** Nhãn Cơ sở của các phiếu trên một trang danh sách. */
    public Map<Long, List<CampusLabel>> campusLabels(List<Long> ids) {
        return campus.<EquipmentIntake>labels(CAMPUS_SHAPE, ids, spec -> repository.findAll(spec));
    }

    /**
     * Người lập thuộc một cơ sở thì dòng chưa chọn phòng nhận về kho của cơ sở đó ngay lúc lưu.
     * Để tới lúc duyệt thì người duyệt ở cấp trường sẽ chọn nhầm kho chung.
     */
    private void campusStoreroom(EquipmentIntake intake) {
        if (campus.pinnedCampus() == null) {
            return;
        }
        Room storeroom = null;
        boolean looked = false;
        for (EquipmentIntakeLine line : intake.getLines()) {
            if (line.getRoom() == null) {
                if (!looked) {
                    storeroom = rooms.storeroomOf(intake.getSchool().getId());
                    looked = true;
                }
                line.setRoom(storeroom);
            }
        }
    }

    private static EquipmentIntake withLines(EquipmentIntake intake) {
        Hibernate.initialize(intake.getLines());
        Hibernate.initialize(intake.getDocuments());
        return intake;
    }

    /** Phiếu nháp cũng phải có nguồn hình thành, vì nó quyết định loại chứng từ và nguồn kinh phí. */
    private static void requireOrigin(boolean present) {
        if (!present) {
            throw new FieldValidationException("originSource", "Vui lòng chọn nguồn hình thành");
        }
    }

    @Transactional
    public EquipmentIntake create(EquipmentIntakeRequest request) {
        requireOrigin(request.originSource() != null);
        EquipmentIntake intake = new EquipmentIntake();
        intake.setSchool(resolveSchool(request.school()));
        intake.setStatus(VoucherStatus.DRAFT);
        // Ngày ghi tăng do hệ thống đặt: tạm là hôm nay, lúc duyệt đặt lại thành ngày duyệt.
        intake.setIntakeDate(LocalDate.now(VIETNAM));
        intake.setDocumentNo(trimToNull(request.documentNo()));
        intake.setDocumentDate(request.documentDate());
        intake.setSupplier(trimToNull(request.supplier()));
        intake.setFundingSource(request.fundingSource());
        intake.setOriginSource(ref(request.originSource(), originSources::get));
        intake.setOriginNote(trimToNull(request.originNote()));
        // Năm học tính theo ngày ghi tăng, bỏ qua giá trị form gửi lên.
        intake.setSchoolYear(schoolYears.forDate(intake.getIntakeDate()));
        intake.setAcquisitionMethod(ref(request.acquisitionMethod(), acquisitionMethods::get));
        intake.setWarrantyMonths(request.warrantyMonths());
        intake.setNote(trimToNull(request.note()));
        if (request.documents() != null) {
            intake.replaceDocuments(buildDocuments(intake, request.documents()));
        }
        intake.replaceLines(buildLines(intake, request.lines()));
        syncHeadDocument(intake);
        intake.setDetails(forms.header(RESOURCE_NAME, request.details(), null, intake.getSchool().getId()));
        checkLines(intake);
        fitSources(intake);
        checkDocuments(intake);
        checkSerials(intake);
        campusStoreroom(intake);
        campus.requireWritable(CAMPUS_SHAPE, intake, Set.of());

        EquipmentIntake saved = repository.persist(intake);
        repository.flush();
        rowLevel.checkWritable(saved);
        return saved;
    }

    @Transactional
    public EquipmentIntake update(Long id, EquipmentIntakePatchRequest request) {
        EquipmentIntake intake = writable(id);
        // Khoá trước khi kiểm nháp, để lần lưu chạy song song với lần trình không kéo phiếu về nháp.
        lockAndReread(intake);
        requireDraft(intake, "sửa");
        Set<String> anchored = campus.anchorKeys(CAMPUS_SHAPE, intake);

        IdRef school = request.school();
        if (school != null && school.id() != null && !school.id().equals(intake.getSchool().getId())) {
            throw new FieldValidationException("school", "Không đổi được trường sau khi tạo");
        }
        if (request.documentNo() != null) {
            intake.setDocumentNo(trimToNull(request.documentNo()));
        }
        if (request.documentDate() != null) {
            intake.setDocumentDate(request.documentDate());
        }
        if (request.supplier() != null) {
            intake.setSupplier(trimToNull(request.supplier()));
        }
        if (request.fundingSource() != null) {
            intake.setFundingSource(request.fundingSource());
        }
        requireOrigin(request.originSource() != null || intake.getOriginSource() != null);
        if (request.originSource() != null) {
            OriginSource next = ref(request.originSource(), originSources::get);
            // Phiếu lập từ phiếu khác thì nguồn hình thành do phiếu nguồn quyết định, không đổi được.
            if (intake.getSourceResource() != null && !sameOrigin(next, intake.getOriginSource())) {
                throw new FieldValidationException("originSource",
                        "Phiếu lập từ %s nên nguồn hình thành là \"%s\", không đổi được".formatted(
                                intake.getSourceCode() == null ? "phiếu nghiệp vụ khác" : intake.getSourceCode(),
                                intake.getOriginSource() == null ? "—" : intake.getOriginSource().getName()));
            }
            intake.setOriginSource(next);
        }
        if (request.originNote() != null) {
            intake.setOriginNote(trimToNull(request.originNote()));
        }
        // Năm học tính theo ngày ghi tăng.
        intake.setSchoolYear(schoolYears.forDate(intake.getIntakeDate()));
        if (request.acquisitionMethod() != null) {
            intake.setAcquisitionMethod(ref(request.acquisitionMethod(), acquisitionMethods::get));
        }
        if (request.warrantyMonths() != null) {
            intake.setWarrantyMonths(request.warrantyMonths());
        }
        if (request.note() != null) {
            intake.setNote(trimToNull(request.note()));
        }
        if (request.documents() != null) {
            // Sửa hoá đơn phải gửi kèm các dòng, vì dòng trỏ tới hoá đơn theo vị trí trong danh sách mới.
            if (request.lines() == null) {
                throw new FieldValidationException("documents", "Gửi kèm danh sách thiết bị khi sửa hoá đơn");
            }
            intake.replaceDocuments(buildDocuments(intake, request.documents()));
        }
        if (request.lines() != null) {
            intake.replaceLines(buildLines(intake, request.lines()));
        }
        syncHeadDocument(intake);
        if (request.details() != null) {
            intake.setDetails(forms.header(RESOURCE_NAME, request.details(), intake.getDetails(),
                    intake.getSchool().getId()));
        }
        checkLines(intake);
        checkSource(intake, false);
        fitSources(intake);
        checkDocuments(intake);
        checkSerials(intake);
        campusStoreroom(intake);
        campus.requireWritable(CAMPUS_SHAPE, intake, anchored);

        rowLevel.checkWritable(intake);
        return repository.persist(intake);
    }

    /** Trình phiếu lên lãnh đạo trường. Kiểm đủ mọi dữ liệu ở bước này để lúc duyệt không bị lỗi. */
    @Transactional
    public EquipmentIntake submit(Long id) {
        EquipmentIntake intake = writable(id);
        lockAndReread(intake);
        if (intake.getLines().isEmpty()) {
            throw new FieldValidationException("lines", "Phiếu chưa có dòng nào để ghi tăng");
        }
        checkLines(intake);
        // Kiểm phiếu nguồn trước, vì thiếu phiếu nguồn thì điền đủ các ô khác cũng không trình được.
        requirePlanLink(intake);
        checkSource(intake, true);
        forms.requireComplete(RESOURCE_NAME, intake.getDetails());
        for (EquipmentIntakeLine line : intake.getLines()) {
            forms.requireLineComplete(RESOURCE_NAME, line.getDetails(), line.getLineNo());
        }
        requireDocumentLines(intake);
        requireSources(intake);
        requirePurchaseDocuments(intake);
        requireSchoolYear(intake);
        requireAssetProfileData(intake);
        requireAttachment(intake);
        equipment.checkCodeCapacity(intake);
        if (workflow.submit(intake, RESOURCE_NAME)) {
            receive(intake);
        }
        rowLevel.checkWritable(intake);
        return withLines(repository.persist(intake));
    }

    /**
     * Duyệt phiếu. Lần duyệt cuối gọi {@link #receive} để ghi tăng.
     * Đọc phiếu theo phạm vi đọc vì người duyệt không sửa phiếu, cấp duyệt kiểm ở {@link VoucherWorkflow}.
     */
    @Transactional
    public EquipmentIntake approve(Long id, String note) {
        EquipmentIntake intake = readable(id);
        lockAndReread(intake);
        if (workflow.approve(intake, RESOURCE_NAME, note)) {
            checkLines(intake);
            // Kiểm lại vì giữa lúc trình và lúc duyệt, phiếu khác có thể đã dùng hết số còn lại của phiếu nguồn.
            requirePlanLink(intake);
            checkSource(intake, true);
            // Số thứ tự mã thiết bị cũng có thể đã bị phiếu khác dùng hết.
            requireSources(intake);
            requireAssetProfileData(intake);
            equipment.checkCodeCapacity(intake);
            receive(intake);
        }
        return withLines(repository.persist(intake));
    }

    @Transactional
    public EquipmentIntake returnToDraft(Long id, String note) {
        EquipmentIntake intake = readable(id);
        lockAndReread(intake);
        workflow.returnToDraft(intake, RESOURCE_NAME, note);
        return withLines(repository.persist(intake));
    }

    @Transactional
    public EquipmentIntake reject(Long id, String reason) {
        EquipmentIntake intake = readable(id);
        lockAndReread(intake);
        workflow.reject(intake, RESOURCE_NAME, reason);
        return withLines(repository.persist(intake));
    }

    /** Người lập huỷ phiếu. */
    @Transactional
    public EquipmentIntake cancel(Long id, String reason) {
        EquipmentIntake intake = writable(id);
        lockAndReread(intake);
        workflow.cancel(intake, RESOURCE_NAME, reason);
        rowLevel.checkWritable(intake);
        return withLines(repository.persist(intake));
    }

    /**
     * Sinh thiết bị cho từng dòng rồi đánh dấu phiếu hoàn tất.
     * Một dòng lỗi thì cả lần duyệt bị huỷ và phiếu vẫn chờ duyệt.
     */
    private void receive(EquipmentIntake intake) {
        // Kiểm lại số serial vì từ lúc lập phiếu, thiết bị khác của trường có thể đã mang số đó.
        checkSerials(intake);
        // Ngày ghi tăng là ngày duyệt. Ngày tiếp nhận của từng thiết bị lấy theo hoá đơn.
        intake.setIntakeDate(LocalDate.now(VIETNAM));
        intake.setSchoolYear(schoolYears.forDate(intake.getIntakeDate()));
        workflow.complete(intake, RESOURCE_NAME, null);
        // Dòng chưa có phòng nhận (phiếu lập từ đề xuất, từ kiểm kê) thì về kho của trường.
        Room storeroom = null;
        boolean looked = false;
        for (EquipmentIntakeLine line : intake.getLines()) {
            if (line.getRoom() == null && line.getReceivedQuantity() > 0) {
                if (!looked) {
                    storeroom = rooms.storeroomOf(intake.getSchool().getId());
                    looked = true;
                }
                line.setRoom(storeroom);
            }
        }
        for (EquipmentIntakeLine line : intake.getLines()) {
            int quantity = line.getReceivedQuantity();
            line.setGeneratedCount(quantity);
            if (quantity <= 0) {
                // Dòng không nhận được cái nào thì chỉ ghi nhận trên phiếu, không sinh thiết bị.
                continue;
            }
            if (line.getCatalog().getTrackingType() == TrackingType.SERIAL) {
                equipment.generateFromIntakeLine(line);
            } else {
                equipment.generateLotFromIntakeLine(line);
            }
        }
    }

    /** Xoá phiếu chưa từng được trình. Phiếu đã trình thì chỉ huỷ. */
    @Transactional
    public EquipmentIntake delete(Long id) {
        EquipmentIntake intake = repository.findOne(rowLevel.byId(EquipmentIntake.class, Action.DELETE, id)
                        .and(campus.pinned(CAMPUS_SHAPE)))
                .orElseThrow(() -> new ResourceNotFoundException("EquipmentIntake", id));
        lockAndReread(intake);
        workflow.requireDeletable(intake, RESOURCE_NAME);
        // Nạp các dòng trước khi xoá để trả về phiếu đầy đủ.
        withLines(intake);
        repository.remove(intake);
        return intake;
    }

    /** Một thiết bị mua về theo đề xuất mua sắm. */
    public record PurchasedItem(Long catalogId, String name, int quantity, BigDecimal unitPrice) {
    }

    /**
     * Số thực nhận theo từng thiết bị trên các phiếu ghi tăng lập từ một phiếu nguồn.
     * Tính cả phiếu nháp và chờ duyệt, bỏ phiếu đã huỷ hoặc bị từ chối.
     */
    @Transactional(readOnly = true)
    public Map<Long, Integer> receivedBySource(String sourceResource, Long sourceId) {
        return sumBySource(sourceResource, sourceId, List.of(VoucherStatus.CANCELLED, VoucherStatus.REJECTED));
    }

    /** Phần của {@link #receivedBySource} nằm ở phiếu chưa hoàn tất, để giao diện ghi "đang lập" thay vì "đã nhập". */
    public Map<Long, Integer> pendingBySource(String sourceResource, Long sourceId) {
        return sumBySource(sourceResource, sourceId,
                List.of(VoucherStatus.CANCELLED, VoucherStatus.REJECTED, VoucherStatus.COMPLETED));
    }

    private Map<Long, Integer> sumBySource(String sourceResource, Long sourceId, List<VoucherStatus> excluded) {
        List<Object[]> rows = entityManager.createQuery("""
                        select l.catalog.id, sum(l.receivedQuantity) from EquipmentIntakeLine l
                        where l.intake.sourceResource = :resource and l.intake.sourceId = :id
                          and l.intake.status not in :dead
                        group by l.catalog.id""", Object[].class)
                .setParameter("resource", sourceResource)
                .setParameter("id", sourceId)
                .setParameter("dead", excluded)
                .getResultList();
        Map<Long, Integer> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put((Long) row[0], ((Number) row[1]).intValue());
        }
        return result;
    }

    /** Lập phiếu ghi tăng nháp từ đề xuất mua sắm. Cán bộ vẫn phải kiểm số thực nhận rồi trình. */
    @Transactional
    public EquipmentIntake createFromPurchase(Long schoolId, FundingSource funding,
            List<PurchasedItem> items, String note, Long proposalId, String proposalCode, String deliveringUnit) {
        EquipmentIntake draft = new EquipmentIntake();
        draft.setSchool(schools.get(schoolId));
        draft.setStatus(VoucherStatus.DRAFT);
        draft.setIntakeDate(LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        // Nguồn hình thành là mua sắm. Nguồn kinh phí của đề xuất không hợp với mua sắm thì để trống cho người lập
        // chọn.
        draft.setSchoolYear(schoolYears.forDate(draft.getIntakeDate()));
        draft.setOriginSource(originSources.of(OriginRule.MUA_SAM));
        draft.setSource("purchase_proposals", proposalId, proposalCode);
        draft.setFundingSource(funding != null && OriginRule.MUA_SAM.allows(funding) ? funding : null);
        draft.setNote(note);
        // Mặc định cấp trên mua tập trung rồi giao về. Trường tự mua thì đổi "Cách mua" trên form.
        Map<String, Object> details = new LinkedHashMap<>();
        details.put(CENTRALIZED, true);
        if (deliveringUnit != null) {
            details.put("deliveringUnit", deliveringUnit);
        }
        // Phiếu này mở thẳng màn Sửa, form không tự điền người nhận nên điền ở đây.
        details.putAll(currentReceiver(schoolId));
        draft.setDetails(forms.header(RESOURCE_NAME, details, null, schoolId));
        List<EquipmentIntakeLine> result = new ArrayList<>();
        int lineNo = 1;
        for (PurchasedItem item : items) {
            EquipmentIntakeLine line = new EquipmentIntakeLine();
            line.setIntake(draft);
            line.setLineNo(lineNo++);
            line.setCatalog(catalogs.get(item.catalogId()));
            line.setName(item.name());
            // Loại theo nhóm thiết bị để phần mềm ra mã PM.
            line.setPhysicalOrDigital(line.getCatalog().getPhysicalOrDigital());
            line.setDocumentQuantity(item.quantity());
            line.setReceivedQuantity(item.quantity());
            // Không chép đơn giá của đề xuất vì đó chỉ là dự toán.
            line.setUnitPrice(null);
            result.add(line);
        }
        draft.replaceLines(result);
        EquipmentIntake saved = repository.persist(draft);
        repository.flush();
        rowLevel.checkWritable(saved);
        return saved;
    }

    /** Chức vụ ghi khi người nhận không có hồ sơ cán bộ, phải khớp chữ trên form. */
    private static final String UNKNOWN_POSITION = "Chưa xác định";

    /**
     * Người nhận mặc định là người đang lập: theo hồ sơ cán bộ gắn với tài khoản, không có thì tên tài khoản.
     * Tên không đúng quy tắc họ tên thì để trống.
     */
    private Map<String, Object> currentReceiver(Long schoolId) {
        Long userId = CurrentUser.id().orElse(null);
        if (userId == null) {
            return Map.of();
        }
        List<Staff> staff = entityManager.createQuery(
                        "select s from Staff s where s.account.id = :user and s.school.id = :school order by s.id", Staff.class)
                .setParameter("user", userId)
                .setParameter("school", schoolId)
                .setMaxResults(1)
                .getResultList();
        String name;
        String position;
        if (staff != null && !staff.isEmpty()) {
            name = staff.get(0).getName();
            position = staff.get(0).getPosition() == null ? UNKNOWN_POSITION : staff.get(0).getPosition().label();
        } else {
            List<String> accounts = entityManager.createQuery(
                            "select coalesce(u.fullName, u.username) from User u where u.id = :user", String.class)
                    .setParameter("user", userId)
                    .getResultList();
            name = accounts == null || accounts.isEmpty() ? null : accounts.get(0);
            position = UNKNOWN_POSITION;
        }
        if (name == null || name.isBlank() || FieldRule.PERSON_NAME.violation(name.strip(), 100, 2) != null) {
            return Map.of();
        }
        return Map.of("receiverName", name.strip(), "receiverPosition", position);
    }

    /** Kiểm kê thấy thiết bị thừa thì lập phiếu ghi tăng nháp, vẫn phải trình duyệt như bình thường. */
    @org.springframework.context.event.EventListener
    public void onSurplus(InventoryFindings.Surplus findings) {
        EquipmentIntake draft = new EquipmentIntake();
        draft.setSchool(schools.get(findings.schoolId()));
        draft.setStatus(VoucherStatus.DRAFT);
        draft.setIntakeDate(LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        draft.setSchoolYear(schoolYears.forDate(draft.getIntakeDate()));
        draft.setOriginSource(originSources.of(OriginRule.KIEM_KE_THUA));
        draft.setSource("inventory_sessions", findings.sourceId(), findings.sourceCode());
        draft.setNote("Ghi tăng thiết bị thừa theo biên bản kiểm kê " + findings.sourceCode());
        List<EquipmentIntakeLine> result = new ArrayList<>();
        int lineNo = 1;
        for (var item : findings.items()) {
            EquipmentIntakeLine line = new EquipmentIntakeLine();
            line.setIntake(draft);
            line.setLineNo(lineNo++);
            line.setCatalog(catalogs.get(item.catalogId()));
            line.setName(item.name());
            // Loại theo nhóm thiết bị để phần mềm ra mã PM.
            line.setPhysicalOrDigital(line.getCatalog().getPhysicalOrDigital());
            line.setDocumentQuantity(item.quantity());
            line.setReceivedQuantity(item.quantity());
            line.setRoom(item.roomId() == null ? null : rooms.getAcrossCampuses(item.roomId()));
            result.add(line);
        }
        draft.replaceLines(result);
        repository.persist(draft);
    }

    /** Các nút người gọi bấm được trên phiếu. */
    @Transactional(propagation = Propagation.SUPPORTS)
    public Set<String> actions(EquipmentIntake intake, Map<String, Boolean> can, boolean canApprove) {
        return workflow.actions(intake, Boolean.TRUE.equals(can.get("write")), canApprove);
    }

    @Override
    public String resource() {
        return RESOURCE_NAME;
    }

    @Override
    public void checkReadable(Long id) {
        readable(id);
    }

    /**
     * Kiểm quyền thêm, xoá tệp đính kèm của phiếu, hoá đơn và dòng. Chỉ được khi phiếu còn nháp,
     * để bộ hồ sơ người duyệt đang xem không bị đổi.
     */
    @Override
    public void checkWritable(Long id) {
        EquipmentIntake intake = writable(id);
        if (intake.getStatus() != VoucherStatus.DRAFT) {
            throw new FieldValidationException("attachments",
                    "Chỉ thêm, xoá tệp đính kèm khi phiếu còn nháp — phiếu đã trình thì phải được trả lại mới sửa");
        }
    }

    /** Khoá phiếu rồi đọc lại trạng thái, để bấm duyệt hai lần không sinh thiết bị hai lần. */
    private void lockAndReread(EquipmentIntake intake) {
        entityManager.lock(intake, LockModeType.PESSIMISTIC_WRITE);
        entityManager.refresh(intake);
    }

    private EquipmentIntake readable(Long id) {
        return repository.findOne(rowLevel.byId(EquipmentIntake.class, Action.READ, id).and(campus.pinned(CAMPUS_SHAPE)))
                .orElseThrow(() -> new ResourceNotFoundException("EquipmentIntake", id));
    }

    private EquipmentIntake writable(Long id) {
        return repository.findOne(rowLevel.byId(EquipmentIntake.class, Action.WRITE, id).and(campus.pinned(CAMPUS_SHAPE)))
                .orElseThrow(() -> new ResourceNotFoundException("EquipmentIntake", id));
    }

    private static void requireDraft(EquipmentIntake intake, String action) {
        if (intake.getStatus() != VoucherStatus.DRAFT) {
            throw new FieldValidationException("status",
                    "Chỉ %s được phiếu nháp — phiếu đã trình thì phải được trả lại mới sửa".formatted(action));
        }
    }

    /**
     * Dựng danh sách hoá đơn từ dữ liệu gửi lên. Hoá đơn đang có được sửa tại chỗ, hoá đơn bị bỏ thì xoá cả tệp của nó.
     */
    private List<EquipmentIntakeDocument> buildDocuments(EquipmentIntake intake, List<EquipmentIntakeDocumentInput> inputs) {
        Map<Long, EquipmentIntakeDocument> existing = new HashMap<>();
        for (EquipmentIntakeDocument document : intake.getDocuments()) {
            if (document.getId() != null) {
                existing.put(document.getId(), document);
            }
        }
        List<EquipmentIntakeDocument> out = new ArrayList<>();
        int docNo = 1;
        for (EquipmentIntakeDocumentInput input : inputs) {
            EquipmentIntakeDocument document = input.id() != null && existing.containsKey(input.id())
                    ? existing.remove(input.id())
                    : new EquipmentIntakeDocument();
            document.setIntake(intake);
            document.setDocNo(docNo++);
            document.setSupplier(trimToNull(input.supplier()));
            document.setTaxCode(trimToNull(input.taxCode()));
            document.setContact(normalizeContact(input.contact()));
            document.setDocumentNo(trimToNull(input.documentNo()));
            document.setDocumentDate(input.documentDate());
            document.setFundingSource(input.fundingSource());
            document.setFundingNote(trimToNull(input.fundingNote()));
            document.setAcquisitionMethod(ref(input.acquisitionMethod(), acquisitionMethods::get));
            document.setAcquisitionNote(trimToNull(input.acquisitionNote()));
            // Ghi hoá đơn mới ngay để dòng trỏ tới nó không lỗi thứ tự lúc flush.
            if (intake.getId() != null && document.getId() == null) {
                entityManager.persist(document);
            }
            out.add(document);
        }
        if (!existing.isEmpty()) {
            // Bỏ liên kết từ dòng tới hoá đơn sắp xoá, nếu không Hibernate flush giữa chừng sẽ báo lỗi.
            for (EquipmentIntakeLine line : intake.getLines()) {
                if (line.getDocument() != null && existing.containsKey(line.getDocument().getId())) {
                    line.setDocument(null);
                }
            }
            entityManager.createQuery("delete from Attachment a where a.resource = :resource and a.recordId in :ids")
                    .setParameter("resource", EquipmentIntakeDocumentAccess.RESOURCE_NAME)
                    .setParameter("ids", existing.keySet())
                    .executeUpdate();
        }
        return out;
    }

    /** Chép thông tin chứng từ của hoá đơn xuống dòng. */
    private static void applyDocument(EquipmentIntakeLine line, EquipmentIntakeDocument document) {
        line.setDocument(document);
        line.setSupplier(document.getSupplier());
        line.setDocumentNo(document.getDocumentNo());
        line.setDocumentDate(document.getDocumentDate());
        line.setFundingSource(document.getFundingSource());
        line.setFundingNote(document.getFundingNote());
        line.setAcquisitionMethod(document.getAcquisitionMethod());
        line.setAcquisitionNote(document.getAcquisitionNote());
    }

    /** Chép hoá đơn đầu tiên lên đầu phiếu để hiện tóm tắt ở danh sách. Giá trị thật nằm ở từng hoá đơn và dòng. */
    private static void syncHeadDocument(EquipmentIntake intake) {
        if (intake.getDocuments().isEmpty()) {
            return;
        }
        EquipmentIntakeDocument first = intake.getDocuments().get(0);
        intake.setSupplier(first.getSupplier());
        intake.setDocumentNo(first.getDocumentNo());
        intake.setDocumentDate(first.getDocumentDate());
        intake.setFundingSource(first.getFundingSource());
        intake.setAcquisitionMethod(first.getAcquisitionMethod());
    }

    /** Khi trình, hoá đơn nào cũng phải có ít nhất một dòng thiết bị. */
    static void requireDocumentLines(EquipmentIntake intake) {
        for (EquipmentIntakeDocument document : intake.getDocuments()) {
            boolean used = intake.getLines().stream().anyMatch(l -> java.util.Objects.equals(l.documentId(), document.getId())
                    || l.getDocument() == document);
            if (!used) {
                throw new FieldValidationException("documents", "Chứng từ %d%s chưa có thiết bị — thêm thiết bị hoặc xoá chứng từ"
                        .formatted(document.getDocNo(), document.getDocumentNo() == null ? "" : " (số " + document.getDocumentNo() + ")"));
            }
        }
    }

    private List<EquipmentIntakeLine> buildLines(EquipmentIntake intake, List<EquipmentIntakeLineInput> inputs) {
        List<EquipmentIntakeLine> lines = new ArrayList<>();
        if (inputs == null) {
            return lines;
        }
        Map<Long, EquipmentIntakeLine> existing = new HashMap<>();
        for (EquipmentIntakeLine line : intake.getLines()) {
            if (line.getId() != null) {
                existing.put(line.getId(), line);
            }
        }
        int lineNo = 1;
        for (EquipmentIntakeLineInput input : inputs) {
            EquipmentCatalog catalog = catalogs.get(input.catalog().id());
            catalogs.requireLevelFits(catalog, intake.getSchool(), lineNo);
            // Dòng có id thì sửa tại chỗ để giữ tệp gắn theo dòng.
            EquipmentIntakeLine line = input.id() != null && existing.containsKey(input.id())
                    ? existing.remove(input.id())
                    : new EquipmentIntakeLine();
            line.setIntake(intake);
            line.setLineNo(lineNo++);
            line.setCatalog(catalog);
            String name = trimToNull(input.name());
            line.setName(name == null ? catalog.getName() : name);
            // Không gửi loại thì lấy theo nhóm thiết bị.
            line.setPhysicalOrDigital(input.physicalOrDigital() != null ? input.physicalOrDigital()
                    : catalog.getPhysicalOrDigital());
            line.setAssetCategory(input.assetCategory());
            line.setDocumentQuantity(input.documentQuantity());
            line.setReceivedQuantity(input.receivedQuantity());
            line.setVarianceReason(trimToNull(input.varianceReason()));
            line.setUnitPrice(input.unitPrice());
            line.setRoom(ref(input.room(), rooms::getAcrossCampuses));
            // Phòng của từng cái chỉ giữ tới số thực nhận, trùng phòng của dòng thì để null.
            List<Long> unitRooms = input.unitRoomIds() == null ? List.of() : input.unitRoomIds();
            Long lineRoom = line.getRoom() == null ? null : line.getRoom().getId();
            int received = input.receivedQuantity() == null ? 0 : input.receivedQuantity();
            line.setUnitRoomSlots(unitRooms.stream().limit(Math.max(received, 0))
                    .map(id -> id == null || id.equals(lineRoom) ? null : id).toList());
            // Phòng của từng cái cũng phải thuộc trường và còn sử dụng như phòng của dòng.
            int keep = Math.max(received, 0);
            line.setUnitDetails(limit(input.unitModels(), keep), limit(input.unitManufacturers(), keep),
                    limit(input.unitWarrantyMonths(), keep), limit(input.unitOtherInfos(), keep));
            List<Long> unitSlots = line.unitRoomSlots();
            for (int u = 0; u < unitSlots.size(); u++) {
                if (unitSlots.get(u) == null) {
                    continue;
                }
                Room unit = rooms.getAcrossCampuses(unitSlots.get(u));
                if (!unit.getSchool().getId().equals(intake.getSchool().getId()) || !Boolean.TRUE.equals(unit.getActive())) {
                    throw new FieldValidationException("lines", "Dòng %d: phòng nhận của cái thứ %d không dùng được (khác trường hoặc đã ngừng sử dụng)"
                            .formatted(line.getLineNo(), u + 1));
                }
            }
            line.setSupplier(trimToNull(input.supplier()));
            line.setDocumentNo(trimToNull(input.documentNo()));
            line.setDocumentDate(input.documentDate());
            line.setFundingSource(input.fundingSource());
            line.setFundingNote(trimToNull(input.fundingNote()));
            // Nguồn hình thành là của cả phiếu, dòng không mang riêng.
            line.setOriginSource(null);
            line.setAcquisitionMethod(ref(input.acquisitionMethod(), acquisitionMethods::get));
            line.setAcquisitionNote(trimToNull(input.acquisitionNote()));
            line.setWarrantyMonths(input.warrantyMonths());
            line.setModel(trimToNull(input.model()));
            line.setManufacturer(trimToNull(input.manufacturer()));
            line.setOtherInfo(trimToNull(input.otherInfo()));
            // Hạn sử dụng chỉ dùng cho vật tư tiêu hao, dòng quản lý từng cái gửi kèm thì bỏ.
            line.setExpiryDate(catalog.getTrackingType() == TrackingType.BULK ? input.expiryDate() : null);
            // Không nhập quy cách bao bì nữa. Dòng cũ còn quy cách vẫn quy đổi ở stockQuantity().
            line.setPackUnit(null);
            line.setPackSize(null);
            // Số serial chỉ dùng cho thiết bị quản lý từng cái.
            line.setSerialList(catalog.getTrackingType() == TrackingType.SERIAL
                    ? normalizeSerials(input.serialNumbers()) : List.of());
            line.setDetails(forms.line(RESOURCE_NAME, input.details(), intake.getSchool().getId(), line.getLineNo()));
            List<EquipmentIntakeDocument> docs = intake.getDocuments();
            if (docs.isEmpty()) {
                line.setDocument(null);
            } else {
                int at = input.documentIndex() == null ? 0 : input.documentIndex();
                if (at < 0 || at >= docs.size()) {
                    throw new FieldValidationException("lines", "Dòng %d (%s): chứng từ của dòng không có trong phiếu"
                            .formatted(line.getLineNo(), line.getName()));
                }
                applyDocument(line, docs.get(at));
            }
            lines.add(line);
        }
        return lines;
    }

    /**
     * Các luật kiểm ở mọi lần lưu, kể cả nháp. Lý do chênh lệch có CHECK ở CSDL nên phải kiểm ở đây để báo lỗi rõ dòng.
     */
    private static void checkLines(EquipmentIntake intake) {
        for (EquipmentIntakeLine line : intake.getLines()) {
            String where = "Dòng %d (%s)".formatted(line.getLineNo(), line.getName());
            if (!line.getReceivedQuantity().equals(line.getDocumentQuantity())
                    && line.getVarianceReason() == null) {
                throw new FieldValidationException("lines",
                        "%s: số thực nhận khác số trên chứng từ, phải ghi lý do chênh lệch".formatted(where));
            }
            Room room = line.getRoom();
            if (room != null && !room.getSchool().getId().equals(intake.getSchool().getId())) {
                throw new FieldValidationException("lines",
                        "%s: phòng nhận không thuộc trường của phiếu".formatted(where));
            }
            if (room != null && !Boolean.TRUE.equals(room.getActive())) {
                throw new FieldValidationException("lines",
                        "%s: phòng %s đã ngừng sử dụng — chọn phòng khác".formatted(where, room.getName()));
            }
            // Hạn sử dụng trước ngày mua là khai nhầm.
            if (line.getExpiryDate() != null && line.getDocumentDate() != null
                    && !line.getExpiryDate().isAfter(line.getDocumentDate())) {
                throw new FieldValidationException("lines",
                        "%s: hạn sử dụng phải sau ngày chứng từ".formatted(where));
            }
        }
    }

    private static boolean sameOrigin(OriginSource a, OriginSource b) {
        return (a == null ? null : a.getId()) == null
                ? b == null
                : b != null && a.getId().equals(b.getId());
    }

    /**
     * Kiểm nguồn kinh phí và hình thức mua sắm khớp với nguồn hình thành ({@link OriginRule}), ở mọi lần lưu kể cả
     * nháp. Ô không còn nghĩa với nguồn đang chọn thì tự xoá, không báo lỗi.
     */
    private static void fitSources(EquipmentIntake intake) {
        OriginRule rule = OriginRule.of(intake.getOriginSource()).orElse(null);
        if (rule == null) {
            // Chưa chọn nguồn hình thành thì chưa có gì để kiểm.
            return;
        }
        if (!rule.noteRequired()) {
            intake.setOriginNote(null);
        }
        if (!rule.acquisitionMethod()) {
            intake.setAcquisitionMethod(null);
        }
        if (intake.getFundingSource() != null && !rule.allows(intake.getFundingSource())) {
            // Đầu phiếu chỉ là tóm tắt nên giá trị không khớp thì bỏ.
            intake.setFundingSource(null);
        }
        if (intake.getAcquisitionMethod() != null
                && rule.excludesAcquisitionMethod(intake.getAcquisitionMethod().getSystemKey())) {
            intake.setAcquisitionMethod(null);
        }
        for (EquipmentIntakeDocument document : intake.getDocuments()) {
            if (!rule.acquisitionMethod()) {
                document.setAcquisitionMethod(null);
            }
            if (document.getAcquisitionMethod() != null
                    && rule.excludesAcquisitionMethod(document.getAcquisitionMethod().getSystemKey())) {
                throw new FieldValidationException("documents",
                        "%s %d: hình thức mua sắm \"%s\" không đi với nguồn hình thành \"%s\""
                                .formatted(documentWord(rule), document.getDocNo(), document.getAcquisitionMethod().getName(), rule.label()));
            }
            FundingSource funding = document.getFundingSource();
            if (funding != null && !rule.allows(funding)) {
                throw new FieldValidationException("documents",
                        "%s %d: nguồn kinh phí \"%s\" không đi với nguồn hình thành \"%s\". Chọn một trong: %s"
                                .formatted(documentWord(rule), document.getDocNo(), funding.label(), rule.label(),
                                        rule.fundingSources().stream().map(FundingSource::label)
                                                .collect(Collectors.joining(", "))));
            }
            if (funding == null || !funding.requiresNote()) {
                document.setFundingNote(null);
            }
            if (!isOtherMethod(document.getAcquisitionMethod())) {
                document.setAcquisitionNote(null);
            }
        }
        for (EquipmentIntakeLine line : intake.getLines()) {
            if (line.getDocument() != null) {
                applyDocument(line, line.getDocument());
            }
            if (!rule.acquisitionMethod() || line.getAcquisitionMethod() != null
                    && rule.excludesAcquisitionMethod(line.getAcquisitionMethod().getSystemKey())) {
                line.setAcquisitionMethod(null);
            }
            FundingSource funding = line.getFundingSource();
            if (funding != null && !rule.allows(funding)) {
                throw new FieldValidationException("lines",
                        "Dòng %d (%s): nguồn kinh phí \"%s\" không đi với nguồn hình thành \"%s\". Chọn một trong: %s"
                                .formatted(line.getLineNo(), line.getName(), funding.label(), rule.label(),
                                        rule.fundingSources().stream().map(FundingSource::label)
                                                .collect(Collectors.joining(", "))));
            }
            // Phần ghi rõ phụ thuộc nguồn kinh phí thực tế của dòng, kể cả khi dòng lấy theo đầu phiếu.
            FundingSource effective = line.effectiveFundingSource();
            if (effective == null || !effective.requiresNote()) {
                line.setFundingNote(null);
            }
            if (!isOtherMethod(line.effectiveAcquisitionMethod())) {
                line.setAcquisitionNote(null);
            }
        }
    }

    /** Cách gọi chứng từ: hàng mua là "Hoá đơn", nguồn khác là "Chứng từ". */
    private static String documentWord(OriginRule rule) {
        return rule.acquisitionMethod() ? "Hoá đơn" : "Chứng từ";
    }

    /** Hình thức mua sắm "Khác" thì phải ghi rõ. */
    private static boolean isOtherMethod(AcquisitionMethod method) {
        return method != null && "KHAC".equals(method.getSystemKey());
    }

    /**
     * Khi trình phải có nguồn hình thành và nguồn kinh phí của từng dòng.
     * Trường hợp không bắt buộc kinh phí thì ghi "Chưa xác định nguồn", vì hồ sơ thiết bị để trống bị coi là chưa
     * chuẩn.
     */
    private static void requireSources(EquipmentIntake intake) {
        OriginRule rule = OriginRule.of(intake.getOriginSource()).orElseThrow(() -> new FieldValidationException(
                "originSource",
                "Vui lòng chọn nguồn hình thành của phiếu: kế hoạch mua sắm, được cấp phát, bàn giao, được tặng, kiểm kê thừa, tự làm hay khác"));
        if (rule.noteRequired() && intake.getOriginNote() == null) {
            throw new FieldValidationException("originNote",
                    "Nguồn hình thành \"%s\": ghi rõ là nguồn gì".formatted(rule.label()));
        }
        fitSources(intake);
        for (EquipmentIntakeLine line : intake.getLines()) {
            if (line.getReceivedQuantity() == null || line.getReceivedQuantity() <= 0) {
                continue;
            }
            String where = "Dòng %d (%s)".formatted(line.getLineNo(), line.getName());
            FundingSource funding = line.effectiveFundingSource();
            if (funding == null) {
                if (rule.requiresFunding(line.getUnitPrice())) {
                    throw new FieldValidationException("fundingSource",
                            "%s: chọn nguồn kinh phí. Với nguồn hình thành \"%s\" chọn được: %s".formatted(
                                    where, rule.label(), rule.fundingSources().stream().map(FundingSource::label)
                                            .collect(Collectors.joining(", "))));
                }
                line.setFundingSource(FundingSource.UNDETERMINED);
                if (line.getDocument() != null && line.getDocument().getFundingSource() == null) {
                    line.getDocument().setFundingSource(FundingSource.UNDETERMINED);
                }
            } else if (funding.requiresNote() && line.getFundingNote() == null) {
                throw new FieldValidationException("lines",
                        "%s: nguồn kinh phí \"%s\" phải ghi rõ là nguồn gì".formatted(where, funding.label()));
            }
            if (isOtherMethod(line.effectiveAcquisitionMethod()) && line.getAcquisitionNote() == null) {
                throw new FieldValidationException("lines",
                        "%s: hình thức mua sắm \"Khác\" phải ghi rõ là hình thức gì".formatted(where));
            }
        }
    }

    /** Chuẩn hoá danh sách số serial: bỏ khoảng trắng, viết hoa, giữ nguyên thứ tự. */
    static List<String> normalizeSerials(List<String> input) {
        if (input == null) {
            return List.of();
        }
        // Giữ vị trí: cái chưa khai serial vẫn là một phần tử rỗng.
        List<String> out = new ArrayList<>();
        for (String raw : input) {
            String serial = raw == null ? null : FieldRule.SERIAL.normalize(raw);
            out.add(serial == null ? "" : serial);
        }
        return out;
    }

    /** Kiểm số serial trong phiếu: không quá số thực nhận, không lặp lại. Trả câu lỗi hoặc {@code null}. */
    static String serialProblem(List<EquipmentIntakeLine> lines) {
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (EquipmentIntakeLine line : lines) {
            List<String> serials = line.serialList();
            String where = "Dòng %d (%s)".formatted(line.getLineNo(), line.getName());
            int received = line.getReceivedQuantity() == null ? 0 : line.getReceivedQuantity();
            // Giảm số lượng sau khi đã khai serial thì có thể còn serial của cái vượt quá số nhận.
            if (line.serialSlots().size() > received) {
                return "%s: có số serial cho máy thứ %d, nhiều hơn số lượng nhận (%d)".formatted(where, line.serialSlots().size(), received);
            }
            for (String serial : serials) {
                Integer other = seen.putIfAbsent(serial.toLowerCase(Locale.ROOT), line.getLineNo());
                if (other != null) {
                    return other.equals(line.getLineNo())
                            ? "%s: số serial %s nhập hai lần".formatted(where, serial)
                            : "%s: số serial %s trùng với dòng %d".formatted(where, serial, other);
                }
            }
        }
        return null;
    }

    /** Kiểm số serial trong phiếu rồi kiểm không trùng thiết bị khác của trường. */
    private void checkSerials(EquipmentIntake intake) {
        String problem = serialProblem(intake.getLines());
        if (problem != null) {
            throw new FieldValidationException("lines", problem);
        }
        Set<String> checked = new HashSet<>();
        for (EquipmentIntakeLine line : intake.getLines()) {
            for (String serial : line.serialList()) {
                if (!checked.add(serial)) {
                    continue;
                }
                equipment.serialHolder(intake.getSchool().getId(), serial, null).ifPresent(code -> {
                    throw new FieldValidationException("lines", "Dòng %d (%s): số serial %s đã có ở thiết bị %s"
                            .formatted(line.getLineNo(), line.getName(), serial, code));
                });
            }
        }
    }

    /** Giữ tối đa {@code max} phần tử đầu, null thì trả rỗng. */
    private static <T> List<T> limit(List<T> values, int max) {
        return values == null ? List.of() : values.stream().limit(max).toList();
    }

    /** Kiểm liên hệ nhà cung cấp là số điện thoại hoặc email. Trả câu lỗi hoặc {@code null}. */
    static String contactProblem(String value) {
        String v = value == null ? "" : value.strip();
        if (v.isEmpty()) {
            return null;
        }
        String bad = v.contains("@") ? FieldRule.EMAIL.violation(v, 0) : FieldRule.PHONE.violation(v, 0);
        return bad == null ? null : "không hợp lệ (vd. 0912 345 678 hoặc ten@congty.vn)";
    }

    /** Chuẩn hoá liên hệ theo quy tắc ô điện thoại hoặc email. */
    static String normalizeContact(String value) {
        String v = trimToNull(value);
        if (v == null || contactProblem(v) != null) {
            return v;
        }
        return v.contains("@") ? FieldRule.EMAIL.normalize(v) : FieldRule.PHONE.normalize(v);
    }

    /** Khoá trong {@code details}: cấp trên mua tập trung rồi giao về trường. */
    static final String CENTRALIZED = "centralized";
    private static final String CENTRALIZED_PURCHASE = "TAP_TRUNG";

    /**
     * Phiếu mua sắm do cấp trên mua tập trung rồi giao về. Căn cứ ghi tăng là quyết định giao tài sản và biên bản bàn
     * giao của cả phiếu, hoá đơn không bắt buộc.
     */
    static boolean isCentralized(EquipmentIntake intake) {
        if (OriginRule.of(intake.getOriginSource()).orElse(null) != OriginRule.MUA_SAM) {
            return false;
        }
        return Boolean.TRUE.equals(VoucherForms.read(intake.getDetails()).get(CENTRALIZED));
    }

    /** Khi trình phiếu mua tập trung phải có đơn vị giao, quyết định giao, ngày bàn giao và đúng hình thức mua sắm. */
    static void requireAssignment(EquipmentIntake intake) {
        Map<String, Object> details = VoucherForms.read(intake.getDetails());
        String[][] required = {
                {"deliveringUnit", "đơn vị giao"},
                {"assignmentDecisionNo", "số quyết định giao"},
                {"assignmentDecisionDate", "ngày quyết định giao"},
                {"handoverDate", "ngày bàn giao"},
        };
        for (String[] f : required) {
            Object v = details.get(f[0]);
            if (v == null || String.valueOf(v).isBlank()) {
                throw new FieldValidationException("details." + f[0], "Cấp trên mua tập trung: nhập " + f[1]);
            }
        }
        // Ngày dạng yyyy-MM-dd so sánh được như chuỗi.
        String decided = String.valueOf(details.get("assignmentDecisionDate"));
        String handed = String.valueOf(details.get("handoverDate"));
        if (handed.compareTo(decided) < 0) {
            throw new FieldValidationException("details.handoverDate", "Ngày bàn giao không được trước ngày quyết định giao");
        }
        for (EquipmentIntakeDocument document : intake.getDocuments()) {
            if (document.getAcquisitionMethod() == null
                    || !CENTRALIZED_PURCHASE.equals(document.getAcquisitionMethod().getSystemKey())) {
                throw new FieldValidationException("documents",
                        "Hoá đơn %d: hàng cấp trên mua tập trung — hình thức là \"Mua sắm tập trung\"".formatted(document.getDocNo()));
            }
        }
    }

    private static boolean isPurchase(EquipmentIntake intake) {
        return OriginRule.of(intake.getOriginSource()).map(OriginRule::purchase).orElse(false);
    }

    /**
     * Kiểm chứng từ ở mọi lần lưu: ngày không sau hôm nay, liên hệ hợp lệ.
     * Phiếu mua sắm còn phải đúng định dạng số hoá đơn, nguồn khác ghi số quyết định hoặc biên bản nên không kiểm.
     */
    static void checkDocuments(EquipmentIntake intake) {
        LocalDate today = LocalDate.now(VIETNAM);
        boolean purchase = isPurchase(intake);
        if (intake.getDocumentDate() != null && intake.getDocumentDate().isAfter(today)) {
            throw new FieldValidationException("documentDate", "Ngày hoá đơn không được sau hôm nay");
        }
        if (purchase && intake.getDocumentNo() != null) {
            String problem = FieldRule.INVOICE_NO.violation(intake.getDocumentNo(), 0);
            if (problem != null) {
                throw new FieldValidationException("documentNo", "Số hoá đơn " + problem);
            }
        }
        for (EquipmentIntakeDocument document : intake.getDocuments()) {
            String where = "Chứng từ %d".formatted(document.getDocNo());
            String contact = contactProblem(document.getContact());
            if (contact != null) {
                throw new FieldValidationException("documents", where + ": điện thoại / email " + contact);
            }
            if (document.getDocumentDate() != null && document.getDocumentDate().isAfter(today)) {
                throw new FieldValidationException("documents", where + ": ngày chứng từ không được sau hôm nay");
            }
            if (purchase && document.getDocumentNo() != null) {
                String problem = FieldRule.INVOICE_NO.violation(document.getDocumentNo(), 0);
                if (problem != null) {
                    throw new FieldValidationException("documents", where + ": số hoá đơn " + problem);
                }
            }
        }
        for (EquipmentIntakeLine line : intake.getLines()) {
            String where = "Dòng %d (%s)".formatted(line.getLineNo(), line.getName());
            if (line.getDocumentDate() != null && line.getDocumentDate().isAfter(today)) {
                throw new FieldValidationException("lines", where + ": ngày hoá đơn không được sau hôm nay");
            }
            if (purchase && line.getDocumentNo() != null) {
                String problem = FieldRule.INVOICE_NO.violation(line.getDocumentNo(), 0);
                if (problem != null) {
                    throw new FieldValidationException("lines", where + ": số hoá đơn " + problem);
                }
            }
        }
    }

    /** Khi trình, nguồn hình thành phải khớp phiếu nguồn. Phiếu nháp thì chưa kiểm. */
    static void requirePlanLink(EquipmentIntake intake) {
        OriginRule rule = OriginRule.of(intake.getOriginSource()).orElse(null);
        // Nguồn "Kế hoạch mua sắm" phải đi từ đề xuất mua sắm, "Trường tự mua sắm" thì không cần.
        if (rule == OriginRule.MUA_SAM && !PROPOSALS.equals(intake.getSourceResource())) {
            throw new FieldValidationException("originSource",
                    "Nguồn Kế hoạch mua sắm: chọn kế hoạch mua sắm. Hàng tự mua ngoài kế hoạch thì chọn nguồn Trường tự mua sắm");
        }
        // Nguồn "Kiểm kê thừa" phải đi từ biên bản kiểm kê.
        if (rule == OriginRule.KIEM_KE_THUA && !SESSIONS.equals(intake.getSourceResource())) {
            throw new FieldValidationException("originSource",
                    "Nguồn Kiểm kê thừa: chọn biên bản kiểm kê đã duyệt có thiết bị thừa. Thiết bị có nguồn khác thì chọn đúng nguồn hình thành của nó");
        }
        // Phiếu lập từ phiếu nguồn phải mang đúng nguồn hình thành của phiếu đó.
        OriginRule expected = PROPOSALS.equals(intake.getSourceResource()) ? OriginRule.MUA_SAM
                : SESSIONS.equals(intake.getSourceResource()) ? OriginRule.KIEM_KE_THUA : null;
        if (expected != null && rule != expected) {
            throw new FieldValidationException("originSource",
                    "Phiếu lập từ %s nên nguồn hình thành là \"%s\"".formatted(
                            intake.getSourceCode() == null ? "phiếu nghiệp vụ khác" : intake.getSourceCode(), expected.label()));
        }
    }

    /** Một thiết bị của phiếu nguồn: số được ghi tăng, phần phiếu khác đã nhận và số còn lại cho phiếu này. */
    public record SourceLine(Long catalogId, String catalogCode, String name, String unitName, String trackingType,
            String assetCategory, String physicalOrDigital, int planned, int others, int left) {
    }

    @Transactional(readOnly = true)
    public List<SourceLine> sourceLines(Long id) {
        EquipmentIntake intake = get(id);
        if (intake.getSourceId() == null
                || !(PROPOSALS.equals(intake.getSourceResource()) || SESSIONS.equals(intake.getSourceResource()))) {
            return List.of();
        }
        Map<Long, Integer> allowed = sourceAllowed(intake);
        if (allowed.isEmpty()) {
            return List.of();
        }
        Map<Long, Integer> others = sourceOthers(intake);
        return entityManager.createQuery(
                        "select c from EquipmentCatalog c left join fetch c.unit where c.id in :ids order by c.code, c.id",
                        EquipmentCatalog.class)
                .setParameter("ids", allowed.keySet())
                .getResultList().stream()
                .map(c -> {
                    int planned = allowed.get(c.getId());
                    int taken = others.getOrDefault(c.getId(), 0);
                    return new SourceLine(c.getId(), c.getCode(), c.getName(),
                            c.getUnit() == null ? null : c.getUnit().getName(),
                            c.getTrackingType() == null ? null : c.getTrackingType().name().toLowerCase(java.util.Locale.ROOT),
                            c.getAssetCategory() == null ? null : c.getAssetCategory().name(),
                            c.getPhysicalOrDigital() == null ? null : c.getPhysicalOrDigital().name(),
                            planned, taken, Math.max(0, planned - taken));
                })
                .toList();
    }

    /** Số được ghi tăng theo từng thiết bị của phiếu nguồn. */
    private Map<Long, Integer> sourceAllowed(EquipmentIntake intake) {
        Map<Long, Integer> allowed = new HashMap<>();
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(PROPOSALS.equals(intake.getSourceResource())
                        // Đề xuất chưa có số vào kế hoạch thì lấy số đề nghị.
                        ? "SELECT catalog_id, SUM(COALESCE(planned_quantity, quantity, 0)) FROM purchase_proposal_lines"
                                + " WHERE proposal_id = :id AND COALESCE(planned_quantity, quantity, 0) > 0 GROUP BY catalog_id"
                        : "SELECT catalog_id, SUM(quantity) FROM inventory_surplus WHERE session_id = :id GROUP BY catalog_id")
                .setParameter("id", intake.getSourceId())
                .setFlushMode(FlushModeType.COMMIT)
                .getResultList();
        for (Object[] r : rows) {
            allowed.put(((Number) r[0]).longValue(), ((Number) r[1]).intValue());
        }
        return allowed;
    }

    /** Phần đã nằm ở phiếu ghi tăng khác cùng phiếu nguồn. FlushMode COMMIT để không đẩy các dòng đang sửa xuống DB. */
    private Map<Long, Integer> sourceOthers(EquipmentIntake intake) {
        Map<Long, Integer> others = new HashMap<>();
        for (Object[] r : entityManager.createQuery("""
                        select l.catalog.id, sum(l.receivedQuantity) from EquipmentIntakeLine l
                        where l.intake.sourceResource = :resource and l.intake.sourceId = :id
                          and l.intake.status not in :dead and l.intake.id <> :self
                        group by l.catalog.id""", Object[].class)
                .setParameter("resource", intake.getSourceResource())
                .setParameter("id", intake.getSourceId())
                .setParameter("dead", List.of(VoucherStatus.CANCELLED, VoucherStatus.REJECTED))
                .setParameter("self", intake.getId() == null ? -1L : intake.getId())
                .setFlushMode(FlushModeType.COMMIT)
                .getResultList()) {
            others.put((Long) r[0], ((Number) r[1]).intValue());
        }
        return others;
    }

    /** Resource của phiếu nguồn: đề xuất mua sắm, biên bản kiểm kê. */
    static final String PROPOSALS = "purchase_proposals";
    static final String SESSIONS = "inventory_sessions";

    /**
     * Phiếu lập từ phiếu nguồn chỉ được ghi tăng thiết bị có trong phiếu nguồn và không quá số còn lại của nó.
     * Kiểm ở mọi lần lưu dòng, lúc trình và lúc duyệt, vì phiếu nháp vẫn sửa được số lượng và thiết bị.
     * Khoá phiếu nguồn ({@code FOR UPDATE}) trước khi đếm, để hai phiếu cùng nguồn lưu song song không vượt số cho
     * phép.
     *
     * @param submitting khi trình và duyệt thì phiếu nguồn còn phải ở trạng thái hoàn tất, lưu nháp thì không cần
     */
    private void checkSource(EquipmentIntake intake, boolean submitting) {
        String resource = intake.getSourceResource();
        if (intake.getSourceId() == null || !(PROPOSALS.equals(resource) || SESSIONS.equals(resource))) {
            return;
        }
        boolean proposal = PROPOSALS.equals(resource);
        String source = (proposal ? "đề xuất " : "biên bản kiểm kê ")
                + (intake.getSourceCode() == null ? "" : intake.getSourceCode());
        // Tên bảng lấy từ hằng số, không lấy từ dữ liệu gửi lên.
        List<?> head = entityManager.createNativeQuery(
                        "SELECT school_id, status FROM " + resource + " WHERE id = :id FOR UPDATE")
                .setParameter("id", intake.getSourceId())
                .setFlushMode(FlushModeType.COMMIT)
                .getResultList();
        if (head.isEmpty()) {
            throw new FieldValidationException("originSource", "Không còn %s mà phiếu này lập từ đó".formatted(source.strip()));
        }
        Object[] row = (Object[]) head.get(0);
        if (!intake.getSchool().getId().equals(((Number) row[0]).longValue())) {
            throw new FieldValidationException("originSource",
                    "%s không thuộc trường của phiếu".formatted(capitalize(source.strip())));
        }
        if (submitting && !VoucherStatus.COMPLETED.name().equals(row[1])) {
            throw new FieldValidationException("originSource", proposal
                    ? "Đề xuất %s chưa vào kế hoạch mua sắm được duyệt — chưa ghi tăng theo nó được".formatted(nullToDash(intake.getSourceCode()))
                    : "Biên bản kiểm kê %s chưa được duyệt — chưa ghi tăng thiết bị thừa theo nó được".formatted(nullToDash(intake.getSourceCode())));
        }

        Map<Long, Integer> allowed = sourceAllowed(intake);
        Map<Long, Integer> others = sourceOthers(intake);

        Map<Long, Integer> mine = new LinkedHashMap<>();
        Map<Long, String> names = new HashMap<>();
        for (EquipmentIntakeLine line : intake.getLines()) {
            Long catalogId = line.getCatalog().getId();
            if (!allowed.containsKey(catalogId)) {
                throw new FieldValidationException("lines", (proposal
                        ? "Dòng %d (%s): thiết bị không có trong kế hoạch của %s — phiếu lập từ kế hoạch chỉ nhận thiết bị của kế hoạch. Hàng mua thêm ngoài kế hoạch thì lập phiếu khác, nguồn Trường tự mua sắm"
                        : "Dòng %d (%s): thiết bị không có trong danh sách thiết bị thừa của %s — phiếu chỉ ghi tăng đúng thiết bị thừa biên bản đã ghi nhận")
                        .formatted(line.getLineNo(), line.getName(), source.strip()));
            }
            mine.merge(catalogId, line.getReceivedQuantity() == null ? 0 : line.getReceivedQuantity(), Integer::sum);
            names.putIfAbsent(catalogId, line.getCatalog().getName());
        }
        for (Map.Entry<Long, Integer> e : mine.entrySet()) {
            int limit = allowed.get(e.getKey());
            int left = Math.max(0, limit - others.getOrDefault(e.getKey(), 0));
            if (e.getValue() > left) {
                String used = left == limit ? "" : " (phiếu ghi tăng khác đã nhận %d)".formatted(limit - left);
                throw new FieldValidationException("lines", (proposal
                        ? "\"%s\": kế hoạch theo %s mua %d, còn %d chưa nhập%s — phiếu này ghi nhận %d. Giảm số thực nhận cho khớp kế hoạch"
                        : "\"%s\": %s ghi nhận %d thiết bị thừa, còn %d chưa ghi tăng%s — phiếu này ghi nhận %d. Giảm số thực nhận cho khớp biên bản")
                        .formatted(names.get(e.getKey()), source.strip(), limit, left, used, e.getValue()));
            }
        }
    }

    private static String nullToDash(String value) {
        return value == null ? "—" : value;
    }

    private static String capitalize(String value) {
        return value.isEmpty() ? value : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    /** Khi trình phiếu mua sắm, dòng nào có nhận hàng cũng phải có nhà cung cấp, hoá đơn và đơn giá lớn hơn 0. */
    static void requirePurchaseDocuments(EquipmentIntake intake) {
        if (!isPurchase(intake)) {
            return;
        }
        boolean centralized = isCentralized(intake);
        if (centralized) {
            requireAssignment(intake);
        }
        for (EquipmentIntakeLine line : intake.getLines()) {
            if (line.getReceivedQuantity() == null || line.getReceivedQuantity() <= 0) {
                continue;
            }
            String where = "Dòng %d (%s)".formatted(line.getLineNo(), line.getName());
            if (line.effectiveSupplier() == null) {
                throw new FieldValidationException("supplier", centralized
                        ? "Hàng mua tập trung: nhập nhà cung cấp (nhà thầu)" : "Hàng mua sắm: nhập nhà cung cấp");
            }
            // Mua tập trung thì số và ngày hoá đơn không bắt buộc, vì hoá đơn có thể đứng tên cơ quan mua.
            if (!centralized && line.effectiveDocumentNo() == null) {
                throw new FieldValidationException("documentNo", "Hàng mua sắm: nhập số hoá đơn");
            }
            if (!centralized && line.effectiveDocumentDate() == null) {
                throw new FieldValidationException("documentDate", "Hàng mua sắm: nhập ngày hoá đơn");
            }
            if (line.getUnitPrice() == null || line.getUnitPrice().signum() <= 0) {
                throw new FieldValidationException("lines", where + ": hàng mua sắm phải có đơn giá lớn hơn 0");
            }
            // Hàng tự mua phải có hình thức mua sắm, mua tập trung đã kiểm ở requireAssignment.
            if (!centralized && line.effectiveAcquisitionMethod() == null) {
                throw new FieldValidationException("acquisitionMethod", where + ": hàng mua sắm phải chọn hình thức mua sắm");
            }
        }
    }

    /** Khi trình phải có tệp đính kèm ở phiếu, hoá đơn hoặc dòng. */
    private void requireAttachment(EquipmentIntake intake) {
        List<Long> lineIds = intake.getLines().stream().map(EquipmentIntakeLine::getId)
                .filter(id -> id != null).toList();
        List<Long> documentIds = intake.getDocuments().stream().map(EquipmentIntakeDocument::getId)
                .filter(id -> id != null).toList();
        Long count = entityManager.createQuery("""
                        select count(a) from Attachment a
                        where (a.resource = :resource and a.recordId = :id)
                           or (a.resource = 'equipment_intake_lines' and a.recordId in :lines)
                           or (a.resource = 'equipment_intake_documents' and a.recordId in :documents)""", Long.class)
                .setParameter("resource", RESOURCE_NAME)
                .setParameter("id", intake.getId())
                .setParameter("lines", lineIds.isEmpty() ? List.of(-1L) : lineIds)
                .setParameter("documents", documentIds.isEmpty() ? List.of(-1L) : documentIds)
                .getSingleResult();
        if (count == null || count == 0) {
            throw new FieldValidationException("attachments",
                    "Đính kèm ít nhất một tệp — hoá đơn hoặc biên bản giao nhận — rồi trình");
        }
        // Mua tập trung thì phiếu phải có tệp quyết định giao hoặc biên bản bàn giao.
        if (isCentralized(intake)) {
            Long own = entityManager.createQuery(
                            "select count(a) from Attachment a where a.resource = :resource and a.recordId = :id", Long.class)
                    .setParameter("resource", RESOURCE_NAME)
                    .setParameter("id", intake.getId())
                    .getSingleResult();
            if (own == null || own == 0) {
                throw new FieldValidationException("attachments", "Đính kèm tệp quyết định giao / biên bản bàn giao rồi trình");
            }
            return;
        }
        // Hàng mua thì hoá đơn nào cũng phải có tệp của chính nó.
        if (!isPurchase(intake)) {
            return;
        }
        for (EquipmentIntakeDocument document : intake.getDocuments()) {
            Long files = entityManager.createQuery("""
                            select count(a) from Attachment a
                            where a.resource = 'equipment_intake_documents' and a.recordId = :id""", Long.class)
                    .setParameter("id", document.getId())
                    .getSingleResult();
            if (files == null || files == 0) {
                throw new FieldValidationException("documents", "Hoá đơn %d%s: đính kèm tệp hoá đơn".formatted(
                        document.getDocNo(), document.getDocumentNo() == null ? "" : " (số " + document.getDocumentNo() + ")"));
            }
        }
    }

    /** Phiếu phải có năm học vì sổ và báo cáo tăng giảm đọc theo năm học. */
    private static void requireSchoolYear(EquipmentIntake intake) {
        if (intake.getSchoolYear() == null) {
            throw new FieldValidationException("schoolYear",
                    "Vui lòng chọn năm học của phiếu. Chưa có năm học nào thì khai ở danh mục Năm học trước.");
        }
    }

    private static void requireAssetProfileData(EquipmentIntake intake) {
        List<EquipmentIntakeLine> generating = new ArrayList<>();
        for (EquipmentIntakeLine line : intake.getLines()) {
            if (line.getReceivedQuantity() == null || line.getReceivedQuantity() <= 0) {
                continue;
            }
            // Đơn giá không bắt buộc, không thuộc điều kiện hồ sơ chuẩn.
            if (line.getCatalog().getTrackingType() == TrackingType.SERIAL) {
                generating.add(line);
            }
        }
        if (generating.isEmpty()) {
            return;
        }
        for (EquipmentIntakeLine line : generating) {
            String where = "Dòng %d (%s)".formatted(line.getLineNo(), line.getName());
            if (line.effectiveFundingSource() == null) {
                throw new FieldValidationException("fundingSource",
                        ("%s: chọn nguồn kinh phí — ở đầu phiếu, hoặc riêng cho dòng này. Thiết bị thiếu nguồn "
                                + "kinh phí thì hồ sơ chưa đạt chuẩn.")
                                .formatted(where));
            }
            if (line.getCatalog().getUnit() == null) {
                throw new FieldValidationException("lines",
                        ("%s: thiết bị \"%s\" trong danh mục chưa khai đơn vị tính. Khai ở Danh mục thiết bị rồi trình lại — "
                                + "thiết bị không có đơn vị tính thì không vào được phiếu nào sau này.")
                                .formatted(where, line.getCatalog().getName()));
            }
        }
    }

    /** Trường của phiếu, không gửi thì lấy trường của tài khoản. */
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

    private static boolean present(IdRef ref) {
        return ref != null && ref.id() != null;
    }

    private static <R> R ref(IdRef ref, Function<Long, R> loader) {
        return present(ref) ? loader.apply(ref.id()) : null;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
