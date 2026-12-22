package com.g123.sfems.module.school.procurement;

import com.g123.sfems.module.school.voucher.VoucherSpecs;
import jakarta.persistence.criteria.JoinType;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.procurement.PurchaseProposalLine;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.organization.departmentofeducation.service.DepartmentOfEducationService;
import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.module.organization.school.service.VisibleSchools;
import com.g123.sfems.module.school.voucher.VoucherDates;
import com.g123.sfems.module.school.voucher.VoucherForms;
import com.g123.sfems.module.school.voucher.BodyRecipients;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.module.system.notification.service.NotificationService;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghiệp vụ kế hoạch mua sắm của Sở: gom các đề xuất đã duyệt, đặt số lượng và đơn giá, trình lãnh đạo Sở duyệt.
 * Một đề xuất thuộc nhiều nhất một kế hoạch. Tài khoản trường chỉ thấy kế hoạch đã duyệt có đề xuất của mình,
 * và chỉ thấy phần của mình trong đó.
 */
@Service
@Transactional(readOnly = true)
public class ProcurementPlanService {

    /** Tên resource dùng trong lịch sử duyệt và tệp đính kèm. */
    public static final String RESOURCE = "procurement_plans";

    private static final Set<String> SORTABLE = Set.of("id", "title", "budgetYear", "status", "createdAt");

    /** MSG115: người khác vừa lưu kế hoạch sau khi mình mở. */
    static final String CONFLICT = "Phiếu vừa được người khác sửa sau khi bạn mở. Tải lại phiếu để xem bản mới rồi sửa"
            + " tiếp — thay đổi của bạn chưa được lưu.";

    /** MSG61: kế hoạch đã trình thì không thêm, xoá tệp. */
    static final String FILES_LOCKED = "Phiếu đã trình duyệt, không thêm hay xoá được tệp đính kèm. Cần đổi tệp thì nhờ"
            + " người duyệt trả lại phiếu.";

    private final ProcurementPlanRepository repository;
    private final PurchaseProposalRepository proposals;
    private final RowLevelPrincipalResolver principals;
    private final RowLevelSecurity rowLevel;
    private final DepartmentOfEducationService bodies;
    private final ManagedSchoolsCache managedSchools;
    private final VoucherWorkflow workflow;
    private final VisibleSchools visibleSchools;
    private final JdbcTemplate jdbc;
    private final VoucherForms forms;
    private final SchoolYearService schoolYears;
    private final NotificationService notifications;
    private final BodyRecipients bodyRecipients;

    public ProcurementPlanService(ProcurementPlanRepository repository, PurchaseProposalRepository proposals,
            RowLevelPrincipalResolver principals, RowLevelSecurity rowLevel, DepartmentOfEducationService bodies,
            ManagedSchoolsCache managedSchools, VoucherWorkflow workflow, VisibleSchools visibleSchools,
            JdbcTemplate jdbc, VoucherForms forms, SchoolYearService schoolYears, NotificationService notifications,
            BodyRecipients bodyRecipients) {
        this.repository = repository;
        this.proposals = proposals;
        this.principals = principals;
        this.rowLevel = rowLevel;
        this.bodies = bodies;
        this.managedSchools = managedSchools;
        this.workflow = workflow;
        this.visibleSchools = visibleSchools;
        this.jdbc = jdbc;
        this.forms = forms;
        this.schoolYears = schoolYears;
        this.notifications = notifications;
        this.bodyRecipients = bodyRecipients;
    }

    /**
     * Dữ liệu lập, sửa kế hoạch. {@code lines} null là giữ nguyên, có gửi thì thay toàn bộ đề xuất trong kế hoạch
     * bằng các đề xuất chứa những dòng đó. Dòng không kê của cùng đề xuất thì lấy đủ số đề nghị.
     */
    public record Input(Long managingBodyId, String title, Integer budgetYear, Long schoolYearId, LocalDate planDate,
            String note, List<LineQuantity> lines, Map<String, Object> details) {
    }

    /** Số lượng (0 là bỏ dòng) và đơn giá kế hoạch của một dòng đề xuất. Đơn giá null là theo giá trường ghi. */
    public record LineQuantity(Long lineId,
            @Num(value = NumberRule.QUANTITY_OR_ZERO, label = "Số lượng đưa vào kế hoạch") Integer plannedQuantity,
            @Num(value = NumberRule.UNIT_PRICE, label = "Đơn giá dự toán") BigDecimal unitPrice) {
    }

    /** Tổng theo từng thiết bị trên các đề xuất của kế hoạch. */
    public record CatalogTotal(Long catalogId, String catalogCode, String catalogName, String unitName,
            int quantity, BigDecimal amount, int schools) {
    }

    public record Detail(ProcurementPlan plan, List<PurchaseProposal> proposals, List<CatalogTotal> totals,
            BigDecimal totalAmount) {
    }

    public record BodyTotal(Long bodyId, String bodyName, int schools, int proposals, int pending, int approved,
            int planned, BigDecimal amount, BigDecimal approvedAmount) {
    }

    /** Số đề xuất theo tình trạng và dự toán của một trường. */
    public record SchoolTotal(Long schoolId, String schoolName, int proposals, int pending, int approved, int planned,
            BigDecimal amount) {
    }

    public record Summary(Integer year, List<BodyTotal> bodies, List<SchoolTotal> schools, List<CatalogTotal> catalogs,
            BigDecimal amount, BigDecimal approvedAmount) {
    }

    public Page<ProcurementPlan> list(ListParams params) {
        Specification<ProcurementPlan> spec = visible();
        // Lọc "Chờ duyệt" thì bỏ qua năm học, để khớp số đếm trên menu và không sót kế hoạch của năm cũ.
        Long yearId = VoucherSpecs.schoolYearId(params);
        boolean pendingOnly = params.filters().stream()
                .anyMatch(c -> "status".equals(c.field()) && Status.PENDING.name().equals(c.value()));
        if (yearId != null && !pendingOnly) {
            spec = spec.and((root, q, cb) -> {
                var year = root.join("schoolYear", JoinType.LEFT);
                return cb.or(cb.equal(year.get("id"), yearId),
                        cb.and(cb.isNull(year.get("id")), VoucherSpecs.inSchoolYear(q, cb, root.get("planDate"), yearId)));
            });
        }
        for (ListParams.Criterion c : params.filters()) {
            if ("budgetYear".equals(c.field())) {
                spec = spec.and((root, q, cb) -> cb.equal(root.get("budgetYear"), Integer.valueOf(c.value())));
            } else if ("status".equals(c.field())) {
                spec = spec.and((root, q, cb) -> cb.equal(root.get("status").as(String.class), c.value()));
            } else if ("managingBody.id".equals(c.field())) {
                spec = spec.and((root, q, cb) -> cb.equal(root.get("managingBody").get("id"), Long.valueOf(c.value())));
            } else if ("school.id".equals(c.field())) {
                // Kế hoạch có đề xuất của trường này.
                Long schoolId = Long.valueOf(c.value());
                spec = spec.and((root, q, cb) -> {
                    var sub = q.subquery(Long.class);
                    var p = sub.from(PurchaseProposal.class);
                    sub.select(p.get("id")).where(cb.equal(p.get("plan"), root),
                            cb.equal(p.get("school").get("id"), schoolId));
                    return cb.exists(sub);
                });
            }
        }
        if (params.search().isPresent()) {
            // Tìm không phân biệt dấu.
            String term = params.search().get();
            spec = spec.and((root, q, cb) -> ListParams.foldedLike(cb, root.get("title"), term));
        }
        return repository.findAll(spec, params.pageable(SORTABLE,
                Sort.by(Sort.Order.desc("budgetYear"), Sort.Order.desc("id"))));
    }

    public ProcurementPlan get(Long id) {
        return repository.findOne(visible().and((root, q, cb) -> cb.equal(root.get("id"), id)))
                .orElseThrow(() -> new ResourceNotFoundException("ProcurementPlan", id));
    }

    public Detail detail(Long id) {
        ProcurementPlan plan = get(id);
        List<PurchaseProposal> rows = rowLevel.asSystem("procurement_plans.proposals",
                () -> proposals.findAll((root, q, cb) -> cb.equal(root.get("plan").get("id"), id),
                        Sort.by("school.name", "id")));
        // Kế hoạch gồm đề xuất của nhiều trường, tài khoản trường chỉ xem phần của mình.
        Long ownSchool = principals.current().map(RowLevelPrincipal::schoolId).orElse(null);
        if (ownSchool != null) {
            rows = rows.stream().filter(p -> ownSchool.equals(p.getSchool().getId())).toList();
        }
        rows.forEach(p -> p.getLines().size());
        List<CatalogTotal> totals = totals(rows);
        // Tính theo số đưa vào kế hoạch, không theo số đề nghị.
        BigDecimal amount = rows.stream().flatMap(p -> p.getLines().stream())
                .map(PurchaseProposalLine::plannedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Detail(plan, rows, totals, amount);
    }

    /**
     * Đề xuất chọn được cho kế hoạch: đã duyệt, chưa thuộc kế hoạch nào, thuộc Sở của kế hoạch và cùng năm ngân sách.
     */
    public List<PurchaseProposal> candidates(Long id, Long schoolYearId) {
        ProcurementPlan plan = get(id);
        return candidatesOf(plan.getManagingBody().getId(),
                schoolYearId != null ? budgetYearOf(schoolYearId) : plan.getBudgetYear());
    }

    /** Đề xuất chọn được cho kế hoạch chưa lưu. Chưa chọn năm học thì không lọc theo năm. */
    public List<PurchaseProposal> candidatesForNew(Long requestedBody, Long schoolYearId) {
        return candidatesOf(ownBody(requestedBody).getId(), schoolYearId == null ? null : budgetYearOf(schoolYearId));
    }

    /** Năm ngân sách là năm kết thúc của năm học (2026-2027 là 2027). */
    private int budgetYearOf(Long schoolYearId) {
        return schoolYears.get(schoolYearId).getEndDate().getYear();
    }

    private List<PurchaseProposal> candidatesOf(Long bodyId, Integer budgetYear) {
        Set<Long> schools = managedSchools.schoolsOf(bodyId);
        if (schools.isEmpty()) {
            return List.of();
        }
        List<PurchaseProposal> rows = proposals.findAll(rowLevel.<PurchaseProposal>scope(PurchaseProposal.class,
                Action.READ).and((root, q, cb) -> cb.and(
                        cb.equal(root.get("status"), VoucherStatus.APPROVED),
                        cb.isNull(root.get("plan")),
                        root.get("school").get("id").in(schools),
                        budgetYear == null ? cb.conjunction() : cb.equal(root.get("budgetYear"), budgetYear))),
                Sort.by("school.name", "id"));
        rows.forEach(p -> p.getLines().size());
        return rows;
    }

    /** Tổng hợp đề xuất theo năm ngân sách: số đề xuất, dự toán theo Sở, theo trường và theo thiết bị. */
    public Summary summary(Integer year) {
        return summary(year, null);
    }

    /** Có {@code bodyId} thì chỉ tính các trường của cơ quan quản lý đó. */
    public Summary summary(Integer year, Long bodyId) {
        Set<Long> visible = visibleSchools.current();
        if (visible != null && visible.isEmpty()) {
            return new Summary(year, List.of(), List.of(), List.of(), BigDecimal.ZERO, BigDecimal.ZERO);
        }
        String schoolFilter = visible == null ? "" : " AND p.school_id IN (" + String.join(",",
                visible.stream().map(String::valueOf).toList()) + ")";
        String yearFilter = year == null ? "" : " AND p.budget_year = " + year.intValue();
        if (bodyId != null) {
            yearFilter += " AND s.department_of_education_id = " + bodyId.longValue();
        }
        String base = """
                FROM purchase_proposals p
                JOIN schools s ON s.id = p.school_id
                LEFT JOIN departments_of_education d ON d.id = s.department_of_education_id
                WHERE p.status IN ('PENDING', 'APPROVED', 'COMPLETED')""" + schoolFilter + yearFilter;
        // Cách tính các số của màn tổng hợp:
        // - Tổng dự toán đề xuất: số trường đề nghị nhân đơn giá.
        // - Đã được duyệt và thiết bị cần mua: lấy số đưa vào kế hoạch, chưa vào kế hoạch thì lấy số đề nghị.
        // - Đơn giá kế hoạch chỉ dùng khi đề xuất đã hoàn tất, trước đó dùng giá trường ghi.
        // - Đã vào kế hoạch: đề xuất đã hoàn tất, cùng cách với ReportService.PLANNED.
        String price = "CASE WHEN p.status = 'COMPLETED' THEN COALESCE(l.planned_unit_price, l.unit_price, 0)"
                + " ELSE COALESCE(l.unit_price, 0) END";
        String planned = "COALESCE(l.planned_quantity, l.quantity)";
        List<BodyTotal> byBody = jdbc.query("""
                SELECT d.id, COALESCE(d.name, 'Chưa có Sở quản lý'),
                       COUNT(DISTINCT p.school_id), COUNT(*),
                       COUNT(*) FILTER (WHERE p.status = 'PENDING'),
                       COUNT(*) FILTER (WHERE p.status IN ('APPROVED', 'COMPLETED')),
                       COUNT(*) FILTER (WHERE p.status = 'COMPLETED'),
                       COALESCE(SUM(t.amount), 0),
                       COALESCE(SUM(t.planned_amount) FILTER (WHERE p.status IN ('APPROVED', 'COMPLETED')), 0)
                """ + base.replace("WHERE", """
                LEFT JOIN LATERAL (SELECT SUM(l.quantity * %1$s) AS amount, SUM(%2$s * %1$s) AS planned_amount
                                   FROM purchase_proposal_lines l WHERE l.proposal_id = p.id) t ON TRUE
                WHERE""".formatted(price, planned)) + " GROUP BY d.id, d.name ORDER BY 8 DESC",
                (rs, n) -> new BodyTotal((Long) rs.getObject(1), rs.getString(2), rs.getInt(3), rs.getInt(4),
                        rs.getInt(5), rs.getInt(6), rs.getInt(7), rs.getBigDecimal(8), rs.getBigDecimal(9)));
        List<SchoolTotal> bySchool = jdbc.query("""
                SELECT s.id, s.name, COUNT(*),
                       COUNT(*) FILTER (WHERE p.status = 'PENDING'),
                       COUNT(*) FILTER (WHERE p.status IN ('APPROVED', 'COMPLETED')),
                       COUNT(*) FILTER (WHERE p.status = 'COMPLETED'),
                       COALESCE(SUM(t.amount), 0)
                """ + base.replace("WHERE", """
                LEFT JOIN LATERAL (SELECT SUM(l.quantity * %1$s) AS amount
                                   FROM purchase_proposal_lines l WHERE l.proposal_id = p.id) t ON TRUE
                WHERE""".formatted(price)) + " GROUP BY s.id, s.name ORDER BY 7 DESC, 3 DESC, 2",
                (rs, n) -> new SchoolTotal(rs.getLong(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5),
                        rs.getInt(6), rs.getBigDecimal(7)));
        // Dòng có số đưa vào kế hoạch bằng 0 thì không tính là thiết bị cần mua.
        List<CatalogTotal> byCatalog = jdbc.query("""
                SELECT c.id, c.code, c.name, MAX(l.unit_name), SUM(%2$s),
                       COALESCE(SUM(%2$s * %1$s), 0), COUNT(DISTINCT p.school_id)
                """.formatted(price, planned) + base.replace("WHERE", """
                JOIN purchase_proposal_lines l ON l.proposal_id = p.id
                JOIN equipment_catalogs c ON c.id = l.catalog_id
                WHERE""") + " AND " + planned + " > 0 GROUP BY c.id, c.code, c.name ORDER BY 6 DESC",
                (rs, n) -> new CatalogTotal(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getInt(5), rs.getBigDecimal(6), rs.getInt(7)));
        BigDecimal amount = byBody.stream().map(BodyTotal::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal approved = byBody.stream().map(BodyTotal::approvedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Summary(year, byBody, bySchool, byCatalog, amount, approved);
    }

    @Transactional
    public ProcurementPlan create(Input input) {
        ProcurementPlan plan = new ProcurementPlan();
        plan.setManagingBody(ownBody(input.managingBodyId()));
        plan.setStatus(Status.DRAFT);
        apply(plan, input);
        // Ngày lập do hệ thống đặt, bỏ qua giá trị gửi lên.
        plan.setPlanDate(VoucherDates.today());
        requirePlanDate(plan);
        plan.setCode(PlanCodes.next(jdbc, plan.getBudgetYear()));
        plan.setDetails(forms.header("procurement_plans", input.details(), null, null));
        ProcurementPlan saved = repository.save(plan);
        if (input.lines() != null) {
            applyLines(saved, input.lines());
        }
        return saved;
    }

    @Transactional
    public ProcurementPlan update(Long id, Input input) {
        return update(id, input, null);
    }

    /** {@code seenUpdatedAt} khác bản đang lưu là người khác vừa sửa thì 409 (MSG115), vắng thì không kiểm. */
    @Transactional
    public ProcurementPlan update(Long id, Input input, Instant seenUpdatedAt) {
        ProcurementPlan plan = ownedDraft(locked(id));
        if (seenUpdatedAt != null && plan.getUpdatedAt() != null && !seenUpdatedAt.truncatedTo(ChronoUnit.MILLIS)
                .equals(plan.getUpdatedAt().truncatedTo(ChronoUnit.MILLIS))) {
            throw new ConflictException(CONFLICT);
        }
        Long yearBefore = plan.getSchoolYear() == null ? null : plan.getSchoolYear().getId();
        Integer budgetBefore = plan.getBudgetYear();
        apply(plan, input);
        Long yearAfter = plan.getSchoolYear() == null ? null : plan.getSchoolYear().getId();
        // Ngày lập không đổi được nên chỉ kiểm lại khi đổi năm học hoặc năm ngân sách.
        if (!Objects.equals(yearBefore, yearAfter) || !Objects.equals(budgetBefore, plan.getBudgetYear())) {
            requirePlanDate(plan);
        }
        // Mã mang năm ngân sách nên đổi năm thì cấp lại mã theo năm mới.
        if (!Objects.equals(budgetBefore, plan.getBudgetYear())) {
            plan.setCode(PlanCodes.next(jdbc, plan.getBudgetYear()));
        }
        if (input.details() != null) {
            plan.setDetails(forms.header("procurement_plans", input.details(), plan.getDetails(), null));
        }
        // Đổi năm học mà vẫn giữ đề xuất của năm ngân sách cũ thì báo MSG88.
        if (input.lines() != null && !Objects.equals(budgetBefore, plan.getBudgetYear())) {
            requireLinesOfYear(input.lines(), plan.getBudgetYear());
        }
        // Chỉ sửa dòng đề xuất thì kế hoạch không đổi cột nào, phải tự đặt lại dấu sửa để lần lưu sau nhận ra xung đột.
        plan.touch();
        ProcurementPlan saved = repository.save(plan);
        if (input.lines() != null) {
            applyLines(saved, input.lines());
        } else {
            requireProposalsOfYear(saved);
        }
        return saved;
    }

    /**
     * Thay các dòng của kế hoạch nháp: cập nhật tập đề xuất ({@link #setProposals}) rồi đặt số lượng, đơn giá từng
     * dòng.
     */
    private void applyLines(ProcurementPlan plan, List<LineQuantity> lines) {
        Map<Long, Integer> wanted = new HashMap<>();
        Map<Long, BigDecimal> prices = new HashMap<>();
        for (LineQuantity l : lines) {
            if (l == null || l.lineId() == null) {
                throw new FieldValidationException("lines", "Dòng đề xuất thiếu mã dòng");
            }
            wanted.put(l.lineId(), l.plannedQuantity());
            prices.put(l.lineId(), l.unitPrice());
        }
        List<Long> proposalIds = new ArrayList<>();
        if (!wanted.isEmpty()) {
            String ids = String.join(",", wanted.keySet().stream().map(String::valueOf).toList());
            Map<Long, Long> owner = new HashMap<>();
            jdbc.query("SELECT id, proposal_id FROM purchase_proposal_lines WHERE id IN (" + ids + ")",
                    rs -> {
                        owner.put(rs.getLong(1), rs.getLong(2));
                    });
            if (owner.size() != wanted.size()) {
                throw new FieldValidationException("lines", "Có dòng đề xuất không tồn tại");
            }
            proposalIds = owner.values().stream().distinct().toList();
        }
        setProposals(plan.getId(), proposalIds);
        List<PurchaseProposal> rows = rowLevel.asSystem("procurement_plans.proposals",
                () -> proposals.findAll((root, q, cb) -> cb.equal(root.get("plan").get("id"), plan.getId())));
        for (PurchaseProposal p : rows) {
            for (PurchaseProposalLine line : p.getLines()) {
                int requested = line.getQuantity() == null ? 0 : line.getQuantity();
                Integer planned = wanted.get(line.getId());
                int value = planned == null ? requested : planned;
                if (value < 0 || value > requested) {
                    throw new FieldValidationException("lines",
                            "%s — %s: số đưa vào kế hoạch phải từ 0 tới %d (số trường đề nghị)".formatted(
                                    p.getCode(), line.getName(), requested));
                }
                line.setPlannedQuantity(value);
                // Giá trống hoặc trùng giá trường ghi thì để null, tức là theo giá trường.
                BigDecimal price = prices.get(line.getId());
                line.setPlannedUnitPrice(price == null || price.signum() <= 0
                        || (line.getUnitPrice() != null && price.compareTo(line.getUnitPrice()) == 0) ? null : price);
            }
            proposals.persist(p);
        }
    }

    @Transactional
    public ProcurementPlan delete(Long id) {
        ProcurementPlan plan = ownedDraft(locked(id));
        if (returned(plan)) {
            throw new FieldValidationException("status",
                    "Kế hoạch đã từng được trình, không xoá được. Hãy huỷ kế hoạch");
        }
        releaseProposals(id);
        repository.delete(plan);
        return plan;
    }

    /**
     * Huỷ kế hoạch nháp từng bị trả lại. Kế hoạch vẫn còn trong danh sách, các đề xuất được rút ra để vào kế hoạch
     * khác. Kế hoạch chưa trình lần nào thì xoá, không huỷ.
     */
    @Transactional
    public ProcurementPlan cancel(Long id) {
        ProcurementPlan plan = ownedDraft(locked(id));
        if (!returned(plan)) {
            throw new FieldValidationException("status", "Kế hoạch chưa trình lần nào thì xoá, không cần huỷ");
        }
        releaseProposals(id);
        plan.setStatus(Status.CANCELLED);
        ProcurementPlan saved = repository.save(plan);
        workflow.log(RESOURCE, id, VoucherEvent.Action.CANCEL, VoucherStatus.DRAFT, VoucherStatus.CANCELLED, null, null);
        return saved;
    }

    /** Nháp có lý do trả lại là kế hoạch bị trả về. Trình lại thì lý do này bị xoá. */
    private static boolean returned(ProcurementPlan plan) {
        return plan.getStatus() == Status.DRAFT && plan.getApprovalNote() != null;
    }

    private void releaseProposals(Long id) {
        // Xoá số lượng và giá do kế hoạch này đặt, để không theo đề xuất sang kế hoạch sau.
        jdbc.update("""
                UPDATE purchase_proposal_lines SET planned_quantity = NULL, planned_unit_price = NULL
                WHERE proposal_id IN (SELECT id FROM purchase_proposals WHERE plan_id = ?)""", id);
        jdbc.update("UPDATE purchase_proposals SET plan_id = NULL WHERE plan_id = ?", id);
    }

    /** Kế hoạch người gọi sửa được, dùng cho tệp đính kèm. */
    public ProcurementPlan getWritable(Long id) {
        ProcurementPlan plan = get(id);
        if (canManage(plan) && plan.getStatus() != Status.DRAFT) {
            throw new FieldValidationException("status", FILES_LOCKED);
        }
        return ownedDraft(plan);
    }

    /** Tài khoản trường không xem được tệp của kế hoạch. */
    public void requireFilesReadable(Long id) {
        get(id);
        if (principals.current().map(RowLevelPrincipal::schoolId).isPresent()) {
            throw new ResourceNotFoundException("ProcurementPlan", id);
        }
    }

    /** Thay tập đề xuất của kế hoạch nháp. */
    @Transactional
    public ProcurementPlan setProposals(Long id, List<Long> proposalIds) {
        ProcurementPlan plan = ownedDraft(locked(id));
        Long bodyId = plan.getManagingBody().getId();
        Set<Long> wanted = new HashSet<>(proposalIds == null ? List.of() : proposalIds);
        List<PurchaseProposal> current = rowLevel.asSystem("procurement_plans.proposals",
                () -> proposals.findAll((root, q, cb) -> cb.equal(root.get("plan").get("id"), id)));
        for (PurchaseProposal p : current) {
            if (!wanted.contains(p.getId())) {
                p.setPlan(null);
                clearPlanned(p);
                proposals.persist(p);
            }
        }
        if (!wanted.isEmpty()) {
            // Khoá các đề xuất và đọc plan_id ngay trong câu khoá, để hai kế hoạch không cùng nhận một đề xuất.
            // Đọc qua entity có thể nhận bản đã nạp từ trước, chưa có plan_id mới.
            Map<Long, Long> lockedPlan = new HashMap<>();
            jdbc.query("SELECT id, plan_id FROM purchase_proposals WHERE id = ANY (?) ORDER BY id FOR UPDATE",
                    rs -> {
                        // wasNull() tính theo cột đọc sau cùng nên phải đọc plan_id ngay trước khi hỏi.
                        long proposalId = rs.getLong(1);
                        long planId = rs.getLong(2);
                        lockedPlan.put(proposalId, rs.wasNull() ? null : planId);
                    }, (Object) wanted.toArray(Long[]::new));
            List<PurchaseProposal> adding = proposals.findAll(rowLevel.<PurchaseProposal>scope(PurchaseProposal.class,
                    Action.READ).and((root, q, cb) -> root.get("id").in(wanted)));
            if (adding.size() != wanted.size()) {
                throw new FieldValidationException("proposals", "Có đề xuất không tồn tại hoặc bạn không xem được");
            }
            for (PurchaseProposal p : adding) {
                Long heldBy = lockedPlan.get(p.getId());
                // Đề xuất phải cùng năm ngân sách với kế hoạch, kể cả đề xuất đã có sẵn khi kế hoạch đổi năm học.
                requireSameYear(p, plan);
                if (heldBy != null && heldBy.equals(id)) {
                    continue;
                }
                if (p.getStatus() != VoucherStatus.APPROVED || heldBy != null) {
                    throw new FieldValidationException("proposals",
                            "Đề xuất %s chưa được duyệt hoặc đã nằm trong kế hoạch khác".formatted(p.getCode()));
                }
                if (!Objects.equals(managedSchools.bodyOf(p.getSchool().getId()), bodyId)) {
                    throw new FieldValidationException("proposals",
                            "Đề xuất %s của %s không thuộc Sở lập kế hoạch".formatted(p.getCode(),
                                    p.getSchool().getName()));
                }
                p.setPlan(plan);
                // Mặc định đưa đủ số đề nghị, Sở bớt sau trên màn kế hoạch.
                p.getLines().forEach(l -> {
                    l.setPlannedQuantity(l.getQuantity());
                    l.setPlannedUnitPrice(null);
                });
                proposals.persist(p);
            }
        }
        return plan;
    }

    private static void requireSameYear(PurchaseProposal p, ProcurementPlan plan) {
        if (!Objects.equals(p.getBudgetYear(), plan.getBudgetYear())) {
            throw new FieldValidationException("proposals",
                    "Đề xuất %s %s, kế hoạch lập cho năm %d — chỉ đưa vào kế hoạch đề xuất cùng năm ngân sách".formatted(
                            p.getCode() == null ? "#" + p.getId() : p.getCode(), p.getBudgetYear() == null ? "chưa ghi năm ngân sách"
                                    : "xin cho năm ngân sách " + p.getBudgetYear(), plan.getBudgetYear()));
        }
    }

    /** Đổi năm học kèm các dòng: dòng của đề xuất khác năm ngân sách mới thì báo MSG88. */
    private void requireLinesOfYear(List<LineQuantity> lines, Integer budgetYear) {
        List<Long> ids = lines.stream().filter(Objects::nonNull).map(LineQuantity::lineId).filter(Objects::nonNull)
                .distinct().toList();
        if (ids.isEmpty()) {
            return;
        }
        List<String> other = jdbc.queryForList("""
                SELECT DISTINCT COALESCE(p.code, '#' || p.id) FROM purchase_proposals p
                JOIN purchase_proposal_lines l ON l.proposal_id = p.id
                WHERE l.id = ANY (?) AND p.budget_year IS DISTINCT FROM ? ORDER BY 1""", String.class,
                ids.toArray(Long[]::new), budgetYear);
        if (!other.isEmpty()) {
            throw new FieldValidationException("schoolYear", otherYearMessage(other));
        }
    }

    /** Câu MSG88, nêu tối đa ba đề xuất. */
    private static String otherYearMessage(List<String> other) {
        return "Kế hoạch đang có đề xuất của năm ngân sách khác (%s%s) — bỏ các đề xuất đó trước khi đổi năm học"
                .formatted(String.join(", ", other.subList(0, Math.min(3, other.size()))), other.size() > 3 ? "…" : "");
    }

    /** Đổi năm học mà không gửi lại các dòng thì các đề xuất đang có phải cùng năm ngân sách mới. */
    private void requireProposalsOfYear(ProcurementPlan plan) {
        List<String> other = jdbc.queryForList("""
                SELECT COALESCE(code, '#' || id) FROM purchase_proposals
                WHERE plan_id = ? AND budget_year IS DISTINCT FROM ? ORDER BY id""", String.class, plan.getId(),
                plan.getBudgetYear());
        if (!other.isEmpty()) {
            throw new FieldValidationException("schoolYear", otherYearMessage(other));
        }
    }

    @Transactional
    public ProcurementPlan submit(Long id) {
        ProcurementPlan plan = ownedDraft(locked(id));
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM purchase_proposals WHERE plan_id = ?",
                Integer.class, id);
        if (count == null || count == 0) {
            throw new FieldValidationException("proposals",
                    "Kế hoạch chưa có đề xuất nào. Thêm đề xuất đã duyệt của các trường rồi trình lại.");
        }
        Integer planned = jdbc.queryForObject("""
                SELECT COALESCE(SUM(l.planned_quantity), 0) FROM purchase_proposal_lines l
                JOIN purchase_proposals p ON p.id = l.proposal_id WHERE p.plan_id = ?""", Integer.class, id);
        if (planned == null || planned == 0) {
            throw new FieldValidationException("lines",
                    "Mọi dòng đều đang để 0 — đưa ít nhất một thiết bị vào kế hoạch rồi trình lại.");
        }
        requirePriced(id);
        plan.setStatus(Status.PENDING);
        plan.setApprovalNote(null);
        ProcurementPlan saved = repository.save(plan);
        workflow.log(RESOURCE, id, VoucherEvent.Action.SUBMIT, VoucherStatus.DRAFT, VoucherStatus.PENDING, null, null);
        // Báo người có quyền duyệt của cùng Sở.
        notifyAll(bodyRecipients.holding("procurement_plans:approve", saved.getManagingBody().getId()),
                NotificationType.VOUCHER_PENDING, NotificationLevel.INFO, "Kế hoạch mua sắm chờ duyệt: " + saved.getTitle(),
                "Chuyên viên đã trình kế hoạch mua sắm năm %d — duyệt hoặc trả lại.".formatted(saved.getBudgetYear()),
                link(saved));
        return saved;
    }

    /** Tài khoản đã lập kế hoạch. */
    private Long authorOf(Long planId) {
        return jdbc.queryForList("SELECT created_by_id FROM procurement_plans WHERE id = ?", Long.class, planId)
                .stream().filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static String link(ProcurementPlan plan) {
        return "/procurement-plans/show/" + plan.getId();
    }

    /** Gửi thông báo cho từng người, trừ người đang thao tác. */
    private void notifyAll(List<Long> to, NotificationType type, NotificationLevel level, String title, String body,
            String link) {
        Long me = CurrentUser.id().orElse(null);
        for (Long recipient : to) {
            if (recipient != null && !Objects.equals(recipient, me)) {
                notifications.notify(type, recipient, level, title, body, link);
            }
        }
    }

    /**
     * Lãnh đạo Sở duyệt kế hoạch, các đề xuất trong kế hoạch hoàn tất và trường được báo.
     * Đề xuất có mọi dòng bằng 0 thì rời kế hoạch và vẫn "Đã duyệt", để còn vào được kế hoạch sau.
     */
    @Transactional
    public ProcurementPlan approve(Long id, String note) {
        ProcurementPlan plan = pendingForApprover(id);
        // Kiểm lại đơn giá lúc duyệt, không chỉ lúc trình.
        requirePriced(id);
        plan.setStatus(Status.APPROVED);
        plan.setApprovedAt(Instant.now());
        plan.setApprovedById(CurrentUser.id().orElse(null));
        plan.setApprovalNote(trimToNull(note));
        List<PurchaseProposal> rows = rowLevel.asSystem("procurement_plans.approve",
                () -> proposals.findAll((root, q, cb) -> cb.equal(root.get("plan").get("id"), id)));
        String message = "Đưa vào kế hoạch mua sắm \"%s\" (năm %d) đã được duyệt".formatted(plan.getTitle(),
                plan.getBudgetYear());
        for (PurchaseProposal p : rows) {
            if (p.getStatus() != VoucherStatus.APPROVED) {
                continue;
            }
            if (p.getLines().stream().allMatch(l -> l.effectiveQuantity() == 0)) {
                leavePlan(p, plan);
            } else {
                workflow.complete(p, PurchaseProposalService.RESOURCE, message);
                proposals.persist(p);
                // Báo trường đề xuất đã vào kế hoạch được duyệt.
                Long submitter = p.getSubmittedById() != null ? p.getSubmittedById() : p.getCreatedById();
                notifyAll(submitter == null ? List.of() : List.of(submitter), NotificationType.VOUCHER_RESULT,
                        NotificationLevel.SUCCESS,
                        "Đề xuất mua sắm " + (p.getCode() == null ? "" : p.getCode() + " ") + "đã vào kế hoạch được duyệt",
                        message + ".", "/purchase-proposals/show/" + p.getId());
            }
        }
        ProcurementPlan saved = repository.save(plan);
        workflow.log(RESOURCE, id, VoucherEvent.Action.APPROVE, VoucherStatus.PENDING, VoucherStatus.APPROVED,
                ApprovalStep.MANAGING_BODY, saved.getApprovalNote());
        Long author = authorOf(saved.getId());
        notifyAll(author == null ? List.of() : List.of(author), NotificationType.VOUCHER_RESULT, NotificationLevel.SUCCESS,
                "Kế hoạch mua sắm đã được duyệt: " + saved.getTitle(),
                saved.getApprovalNote() == null ? "Lãnh đạo Sở đã duyệt kế hoạch." : "Ý kiến: " + saved.getApprovalNote(),
                link(saved));
        return saved;
    }

    /** Rút đề xuất có mọi dòng bằng 0 ra khỏi kế hoạch vừa duyệt và báo cho trường. */
    private void leavePlan(PurchaseProposal p, ProcurementPlan plan) {
        p.setPlan(null);
        clearPlanned(p);
        String text = ("Không đưa vào kế hoạch mua sắm \"%s\" (năm %d): mọi thiết bị đều để số lượng 0. Đề xuất trở lại"
                + " Đã duyệt, chờ kế hoạch sau.").formatted(plan.getTitle(), plan.getBudgetYear());
        // Không đổi trạng thái đề xuất, chỉ ghi một dòng trả lại vào lịch sử duyệt.
        workflow.remark(p, PurchaseProposalService.RESOURCE, VoucherEvent.Action.RETURN, text);
        proposals.persist(p);
        Long recipient = p.getSubmittedById() != null ? p.getSubmittedById() : p.getCreatedById();
        if (recipient != null) {
            notifications.notify(NotificationType.VOUCHER_RESULT, recipient, NotificationLevel.WARNING,
                    "Đề xuất mua sắm " + (p.getCode() == null ? "" : p.getCode() + " ") + "chưa được đưa vào kế hoạch",
                    text, "/purchase-proposals/show/" + p.getId());
        }
    }

    /** Xoá số lượng và giá do kế hoạch đặt. */
    private static void clearPlanned(PurchaseProposal p) {
        p.getLines().forEach(l -> {
            l.setPlannedQuantity(null);
            l.setPlannedUnitPrice(null);
        });
    }

    /** Thiết bị có số đưa vào kế hoạch lớn hơn 0 phải có đơn giá, do Sở đặt hoặc do trường ghi. */
    private void requirePriced(Long planId) {
        List<String> unpriced = jdbc.queryForList("""
                SELECT p.code || ' · ' || c.name FROM purchase_proposal_lines l
                JOIN purchase_proposals p ON p.id = l.proposal_id
                JOIN equipment_catalogs c ON c.id = l.catalog_id
                WHERE p.plan_id = ? AND COALESCE(l.planned_quantity, 0) > 0
                  AND COALESCE(l.planned_unit_price, l.unit_price, 0) <= 0
                ORDER BY p.code, l.id""", String.class, planId);
        if (!unpriced.isEmpty()) {
            throw new FieldValidationException("lines", "Nhập đơn giá cho %d thiết bị trước khi trình / duyệt kế hoạch (%s%s)"
                    .formatted(unpriced.size(), String.join("; ", unpriced.subList(0, Math.min(3, unpriced.size()))),
                            unpriced.size() > 3 ? "…" : ""));
        }
    }

    @Transactional
    public ProcurementPlan returnToDraft(Long id, String note) {
        String reason = trimToNull(note);
        if (reason == null) {
            throw new FieldValidationException("note", "Ghi lý do trả lại để chuyên viên biết phải sửa gì");
        }
        String reasonProblem = FieldRule.REASON.violation(reason, 500, 5);
        if (reasonProblem != null) {
            throw new FieldValidationException("note", "Lý do " + reasonProblem);
        }
        ProcurementPlan plan = pendingForApprover(id);
        plan.setStatus(Status.DRAFT);
        plan.setApprovalNote(reason);
        ProcurementPlan saved = repository.save(plan);
        workflow.log(RESOURCE, id, VoucherEvent.Action.RETURN, VoucherStatus.PENDING, VoucherStatus.DRAFT,
                ApprovalStep.MANAGING_BODY, reason);
        Long author = authorOf(saved.getId());
        notifyAll(author == null ? List.of() : List.of(author), NotificationType.VOUCHER_RESULT, NotificationLevel.WARNING,
                "Kế hoạch mua sắm bị trả lại: " + saved.getTitle(), reason, link(saved));
        return saved;
    }

    @Transactional(propagation = Propagation.SUPPORTS)
    public boolean canManage(ProcurementPlan plan) {
        return principals.current()
                .map(p -> isAdmin(p) || Objects.equals(p.managingBodyId(), plan.getManagingBody().getId()))
                .orElse(false);
    }

    /**
     * Ai sửa, trình, xoá được kế hoạch nháp. Người có quyền duyệt chỉ làm được với kế hoạch chính mình lập,
     * để không sửa thay chuyên viên rồi tự duyệt.
     */
    private boolean canEditDraft(ProcurementPlan plan) {
        if (!canManage(plan)) {
            return false;
        }
        if (!CurrentUser.has("procurement_plans:approve")) {
            return true;
        }
        Long me = CurrentUser.id().orElse(null);
        return me != null && Objects.equals(me, plan.getCreatedById());
    }

    /** Các nút người gọi bấm được trên kế hoạch. */
    @Transactional(propagation = Propagation.SUPPORTS)
    public Set<String> actions(ProcurementPlan plan) {
        Set<String> actions = new LinkedHashSet<>();
        boolean manage = canManage(plan);
        boolean editor = canEditDraft(plan);
        if (plan.getStatus() == Status.DRAFT && editor && CurrentUser.has("procurement_plans:write")) {
            actions.add("edit");
            actions.add("submit");
            if (returned(plan)) {
                actions.add("cancel");
            }
        }
        if (plan.getStatus() == Status.DRAFT && !returned(plan) && editor
                && CurrentUser.has("procurement_plans:delete")) {
            actions.add("delete");
        }
        if (plan.getStatus() == Status.PENDING && manage && CurrentUser.has("procurement_plans:approve")) {
            actions.add("approve");
            actions.add("return");
        }
        return actions;
    }

    private List<CatalogTotal> totals(List<PurchaseProposal> rows) {
        Map<Long, CatalogTotal> totals = new LinkedHashMap<>();
        Map<Long, Set<Long>> schools = new LinkedHashMap<>();
        for (PurchaseProposal p : rows) {
            for (var l : p.getLines()) {
                var c = l.getCatalog();
                // Dòng bằng 0 thì không tính trường đó vào số trường của thiết bị.
                if (l.effectiveQuantity() == 0) {
                    continue;
                }
                schools.computeIfAbsent(c.getId(), k -> new HashSet<>()).add(p.getSchool().getId());
                CatalogTotal prev = totals.get(c.getId());
                BigDecimal amount = l.plannedAmount();
                totals.put(c.getId(), new CatalogTotal(c.getId(), c.getCode(), c.getName(), l.getUnitName(),
                        (prev == null ? 0 : prev.quantity()) + l.effectiveQuantity(),
                        (prev == null ? BigDecimal.ZERO : prev.amount()).add(amount), 0));
            }
        }
        List<CatalogTotal> result = new ArrayList<>();
        for (CatalogTotal t : totals.values()) {
            result.add(new CatalogTotal(t.catalogId(), t.catalogCode(), t.catalogName(), t.unitName(), t.quantity(),
                    t.amount(), schools.get(t.catalogId()).size()));
        }
        result.sort((a, b) -> b.amount().compareTo(a.amount()));
        return result;
    }

    private Specification<ProcurementPlan> visible() {
        RowLevelPrincipal principal = principals.current().orElse(null);
        return (root, q, cb) -> {
            if (principal == null) {
                return cb.disjunction();
            }
            // Mọi tài khoản Sở thấy cả kế hoạch nháp, vì đề xuất đã nằm trong nháp của người này thì người khác không
            // chọn được.
            if (isAdmin(principal) || visibleSchools.isCityBody(principal.managingBodyId())) {
                return cb.conjunction();
            }
            if (principal.schoolId() != null) {
                // Trường chỉ thấy kế hoạch đã duyệt có đề xuất của mình.
                Subquery<Long> own = q.subquery(Long.class);
                Root<PurchaseProposal> proposal = own.from(PurchaseProposal.class);
                own.select(proposal.get("id")).where(
                        cb.equal(proposal.get("plan").get("id"), root.get("id")),
                        cb.equal(proposal.get("school").get("id"), principal.schoolId()));
                return cb.and(cb.equal(root.get("status"), Status.APPROVED), cb.exists(own));
            }
            if (principal.managingBodyId() == null) {
                return cb.disjunction();
            }
            return cb.equal(root.get("managingBody").get("id"), principal.managingBodyId());
        };
    }

    /**
     * Khoá dòng kế hoạch rồi mới đọc trạng thái, để hai người trình, duyệt, trả lại cùng lúc thì người sau thấy trạng thái
     * người trước đã ghi. Phải gọi trước lần đọc kế hoạch đầu tiên trong giao dịch.
     */
    private ProcurementPlan locked(Long id) {
        repository.lockById(id);
        return get(id);
    }

    private ProcurementPlan ownedDraft(ProcurementPlan plan) {
        if (!canManage(plan)) {
            throw new FieldValidationException("managingBody", "Chỉ Sở lập kế hoạch mới sửa được kế hoạch này");
        }
        if (!canEditDraft(plan)) {
            throw new FieldValidationException("status",
                    "Kế hoạch do chuyên viên lập — lãnh đạo Sở chỉ duyệt hoặc trả lại, chuyên viên sửa và trình lại");
        }
        if (plan.getStatus() != Status.DRAFT) {
            throw new FieldValidationException("status", "Chỉ sửa được kế hoạch nháp");
        }
        return plan;
    }

    private ProcurementPlan pendingForApprover(Long id) {
        ProcurementPlan plan = locked(id);
        if (!canManage(plan)) {
            throw new FieldValidationException("managingBody",
                    "Chỉ lãnh đạo Sở lập kế hoạch mới duyệt được kế hoạch này");
        }
        if (plan.getStatus() != Status.PENDING) {
            throw new FieldValidationException("status", "Kế hoạch không ở trạng thái chờ duyệt");
        }
        return plan;
    }

    private DepartmentOfEducation ownBody(Long requested) {
        RowLevelPrincipal principal = principals.current().orElseThrow();
        Long body = principal.managingBodyId();
        if (body == null && isAdmin(principal)) {
            body = requested;
        }
        if (body == null) {
            throw new FieldValidationException("managingBody", "Chỉ tài khoản thuộc Sở mới lập được kế hoạch mua sắm");
        }
        Long bodyId = body;
        return rowLevel.asSystem("procurement_plans.body", () -> bodies.get(bodyId));
    }

    private static boolean isAdmin(RowLevelPrincipal principal) {
        return principal.roleCodes().contains("ADMIN");
    }

    private void apply(ProcurementPlan plan, Input input) {
        if (input.title() != null) {
            // Sửa mà xoá trắng tên thì báo MSG23, không giữ tên cũ im lặng.
            if (input.title().isBlank()) {
                throw new FieldValidationException("title", "Vui lòng nhập tên kế hoạch và chọn năm học");
            }
            plan.setTitle(input.title().trim());
        }
        if (input.schoolYearId() != null) {
            // Năm ngân sách là năm kết thúc của năm học (2026-2027 là 2027).
            var year = schoolYears.get(input.schoolYearId());
            plan.setSchoolYear(year);
            plan.setBudgetYear(year.getEndDate().getYear());
        } else if (input.budgetYear() != null) {
            plan.setBudgetYear(input.budgetYear());
            // Chỉ gửi năm ngân sách thì lấy năm học kết thúc trong năm đó để luật ngày lập vẫn áp, không có thì bỏ năm học cũ.
            plan.setSchoolYear(jdbc.queryForList("SELECT id FROM school_years WHERE EXTRACT(YEAR FROM end_date) = ? ORDER BY end_date DESC LIMIT 1",
                    Long.class, input.budgetYear()).stream().findFirst().map(schoolYears::get).orElse(null));
        }
        if (input.note() != null) {
            plan.setNote(trimToNull(input.note()));
        }
        if (plan.getTitle() == null || plan.getBudgetYear() == null) {
            throw new FieldValidationException("title", "Vui lòng nhập tên kế hoạch và chọn năm học");
        }
        if (plan.getBudgetYear() < 2000 || plan.getBudgetYear() > 2100) {
            throw new FieldValidationException("budgetYear", "Năm ngân sách không hợp lệ");
        }
    }

    /**
     * Ngày lập phải nằm trong năm học của kế hoạch hoặc một năm trước khi năm học bắt đầu.
     * Ngày lập do hệ thống đặt nên lỗi báo ở ô năm học.
     */
    private static void requirePlanDate(ProcurementPlan plan) {
        var year = plan.getSchoolYear();
        if (year == null || year.getStartDate() == null || year.getEndDate() == null || plan.getPlanDate() == null) {
            return;
        }
        LocalDate from = year.getStartDate().minusYears(1);
        if (plan.getPlanDate().isBefore(from) || plan.getPlanDate().isAfter(year.getEndDate())) {
            throw new FieldValidationException("schoolYear",
                    "Ngày lập %s không hợp với năm học %s — kế hoạch lập trong năm học đó hoặc năm học liền trước (từ %s đến %s)"
                            .formatted(VoucherDates.format(plan.getPlanDate()),
                                    year.getName().replaceFirst("(?iu)^năm học\\s+", ""), VoucherDates.format(from),
                                    VoucherDates.format(year.getEndDate())));
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
