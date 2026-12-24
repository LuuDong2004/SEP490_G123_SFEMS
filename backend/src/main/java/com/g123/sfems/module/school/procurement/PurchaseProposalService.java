package com.g123.sfems.module.school.procurement;

import java.time.LocalDate;
import jakarta.persistence.criteria.LocalDateField;
import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.module.school.voucher.VoucherDates;
import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.procurement.PurchaseProposalLine;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.school.intake.EquipmentIntakeService;
import com.g123.sfems.module.school.intake.EquipmentIntakeService.PurchasedItem;
import com.g123.sfems.module.school.voucher.VoucherService;
import com.g123.sfems.module.school.voucher.VoucherServiceDeps;
import com.g123.sfems.module.school.voucher.VoucherSpecs;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.web.ListParams;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.beans.factory.annotation.Autowired;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghiệp vụ đề xuất mua sắm: trường lập, lãnh đạo trường rồi lãnh đạo Sở duyệt, sau đó Sở đưa vào kế hoạch mua sắm.
 * Đề xuất chỉ hoàn tất khi kế hoạch chứa nó được duyệt ({@link ProcurementPlanService}), rồi mới lập được phiếu ghi
 * tăng.
 */
@Service
public class PurchaseProposalService
        extends VoucherService<PurchaseProposal, PurchaseProposalApi.Request, PurchaseProposalApi.Patch> {

    /** Năm ngân sách xa nhất tính từ năm của ngày đề xuất. */
    static final int BUDGET_YEAR_AHEAD = 5;

    public static final String RESOURCE = "purchase_proposals";

    /** Số lượng tối đa của một dòng (R3 4.2). */
    static final int MAX_QUANTITY = 10_000;

    private final EquipmentCatalogService catalogs;
    private final AdequacyService adequacy;
    private final EquipmentIntakeService intakes;

    public PurchaseProposalService(VoucherServiceDeps deps, PurchaseProposalRepository repository,
            EquipmentCatalogService catalogs, AdequacyService adequacy, EquipmentIntakeService intakes) {
        super(deps, repository, PurchaseProposal.class, RESOURCE, PurchaseProposal::new);
        this.catalogs = catalogs;
        this.adequacy = adequacy;
        this.intakes = intakes;
    }

    private List<ProposalSubmitGuard> submitGuards = List.of();

    /** Các lớp kiểm thêm khi trình. Không bắt buộc vì có thể chưa lớp nào cài. */
    @Autowired(required = false)
    void setSubmitGuards(List<ProposalSubmitGuard> guards) {
        this.submitGuards = guards;
    }

    @Override
    protected void applyCreate(PurchaseProposal voucher, PurchaseProposalApi.Request request) {
        // Ngày đề xuất do hệ thống đặt, không nhận ngày gõ tay.
        voucher.setProposalDate(VoucherDates.today());
        voucher.setBudgetYear(request.budgetYear() != null ? request.budgetYear()
                : voucher.getProposalDate().getYear() + 1);
        voucher.setReason(trimToNull(request.reason()));
        voucher.setNote(trimToNull(request.note()));
        voucher.replaceLines(buildLines(voucher, request.lines(), Map.of(), Set.of()));
        // Tài khoản một cơ sở lập thì đề xuất thuộc cơ sở đó, để trống là cơ sở chính.
        Long pinned = campus.pinnedCampus();
        if (pinned != null) {
            voucher.setCampus(entityManager.getReference(com.g123.sfems.domain.school.facility.Campus.class, pinned));
        }
    }

    @Override
    protected void applyUpdate(PurchaseProposal voucher, PurchaseProposalApi.Patch request) {
        if (request.budgetYear() != null) {
            voucher.setBudgetYear(request.budgetYear());
        }
        if (request.reason() != null) {
            voucher.setReason(trimToNull(request.reason()));
        }
        if (request.note() != null) {
            voucher.setNote(trimToNull(request.note()));
        }
        if (request.lines() != null) {
            // Đổi thiết bị mà form gửi lại tên của thiết bị cũ thì lấy tên thiết bị mới. Tên trường tự gõ thì giữ
            // nguyên.
            Map<String, Long> defaultNames = new HashMap<>();
            // Thiết bị đã có trên phiếu thì giữ được dù danh mục vừa ngừng dùng.
            Set<Long> kept = new HashSet<>();
            for (PurchaseProposalLine old : voucher.getLines()) {
                kept.add(old.getCatalog().getId());
                if (old.getName() != null && old.getName().equals(old.getCatalog().getName())) {
                    defaultNames.put(old.getName(), old.getCatalog().getId());
                }
            }
            voucher.replaceLines(buildLines(voucher, request.lines(), defaultNames, kept));
        }
    }

    @Override
    protected void validate(PurchaseProposal voucher) {
        Set<Long> seen = new HashSet<>();
        for (PurchaseProposalLine line : voucher.getLines()) {
            if (!seen.add(line.getCatalog().getId())) {
                throw new FieldValidationException("lines",
                        "Thiết bị %s xuất hiện hai lần — gộp thành một dòng".formatted(line.getCatalog().getName()));
            }
        }
        // Không xin kinh phí cho năm đã qua, quá 5 năm sau thì coi là gõ nhầm.
        if (voucher.getBudgetYear() != null) {
            int from = voucher.getProposalDate() != null ? voucher.getProposalDate().getYear()
                    : java.time.LocalDate.now().getYear();
            if (voucher.getBudgetYear() < from || voucher.getBudgetYear() > from + BUDGET_YEAR_AHEAD) {
                throw new FieldValidationException("budgetYear",
                        "Năm ngân sách phải từ %d đến %d".formatted(from, from + BUDGET_YEAR_AHEAD));
            }
        }
    }

    @Override
    protected void validateSubmit(PurchaseProposal voucher) {
        validate(voucher);
        if (voucher.getLines().isEmpty()) {
            throw new FieldValidationException("lines", "Đề xuất chưa có dòng nào");
        }
        if (voucher.getReason() == null) {
            throw new FieldValidationException("reason", "Vui lòng nhập lý do đề xuất trước khi trình");
        }
        // Thiếu năm ngân sách thì duyệt xong cũng không vào được kế hoạch nào.
        if (voucher.getBudgetYear() == null) {
            throw new FieldValidationException("budgetYear", "Vui lòng nhập năm ngân sách trước khi trình");
        }
        // Trường chưa gán Sở thì vòng duyệt sẽ bỏ qua bước Sở nên phải chặn ở đây.
        if (voucher.getSchool().getDepartmentOfEducation() == null) {
            throw new FieldValidationException("school",
                    "Trường chưa được gán Sở quản lý, đề xuất không trình lên Sở được. Liên hệ quản trị viên.");
        }
        for (ProposalSubmitGuard guard : submitGuards) {
            guard.beforeSubmit(voucher.getId(), voucher.getSchool().getId());
        }
        // Đơn giá không bắt buộc, Sở xác định khi lập kế hoạch.
    }

    /** Đề xuất đang nằm trong kế hoạch thì phải rút ra trước khi huỷ. */
    @Override
    @Transactional
    public PurchaseProposal cancel(Long id, String note) {
        PurchaseProposal voucher = writable(id);
        lockAndReread(voucher);
        if (voucher.getPlan() != null) {
            throw new FieldValidationException("plan",
                    "Đề xuất đang nằm trong kế hoạch \"%s\" — Sở phải rút nó khỏi kế hoạch trước"
                            .formatted(voucher.getPlan().getTitle()));
        }
        return super.cancel(id, note);
    }

    /**
     * Một dòng của đề xuất khi nhập hàng. {@code received} là số đã vào phiếu ghi tăng, trong đó {@code pending} là
     * phần ở phiếu chưa hoàn tất.
     */
    public record IntakeLine(Long lineId, Long catalogId, String catalogCode, String name, String unitName,
            int planned, int received, int remaining, BigDecimal unitPrice, int pending) {
    }

    /** Dòng và số lượng chọn nhập đợt này. */
    public record IntakePick(Long lineId,
            @Num(value = NumberRule.QUANTITY_OR_ZERO, label = "Số lượng nhập") Integer quantity) {
    }

    /**
     * Các dòng của đề xuất kèm số còn phải nhập. Số đã nhập cộng theo thiết bị, hai dòng cùng thiết bị thì trừ lần lượt
     * từ trên xuống.
     */
    public List<IntakeLine> intakeLines(Long id) {
        return intakeLines(get(id));
    }

    private List<IntakeLine> intakeLines(PurchaseProposal voucher) {
        Map<Long, Integer> received = new HashMap<>(intakes.receivedBySource(RESOURCE, voucher.getId()));
        // Trừ phần đã hoàn tất trước, phần ở phiếu đang lập trừ sau.
        Map<Long, Integer> pending = intakes.pendingBySource(RESOURCE, voucher.getId());
        Map<Long, Integer> completedLeft = new HashMap<>();
        received.forEach((catalog, total) -> completedLeft.put(catalog, total - pending.getOrDefault(catalog, 0)));
        List<IntakeLine> result = new ArrayList<>();
        for (PurchaseProposalLine l : voucher.getLines()) {
            int planned = l.effectiveQuantity();
            if (planned <= 0) {
                continue;
            }
            Long catalogId = l.getCatalog().getId();
            int got = Math.min(planned, received.getOrDefault(catalogId, 0));
            received.merge(catalogId, -got, Integer::sum);
            int done = Math.min(got, Math.max(0, completedLeft.getOrDefault(catalogId, 0)));
            completedLeft.merge(catalogId, -done, Integer::sum);
            result.add(new IntakeLine(l.getId(), catalogId, l.getCatalog().getCode(), l.getName(),
                    l.getUnitName() != null ? l.getUnitName()
                            : l.getCatalog().getUnit() != null ? l.getCatalog().getUnit().getName() : null,
                    planned, got, planned - got, l.effectiveUnitPrice(), got - done));
        }
        return result;
    }

    /** Lập phiếu ghi tăng nháp từ đề xuất. Hàng có thể về nhiều đợt, {@code picks} null là nhập hết phần còn lại. */
    @Transactional
    public EquipmentIntake createIntake(Long id, List<IntakePick> picks) {
        PurchaseProposal voucher = writable(id);
        lockAndReread(voucher);
        if (voucher.getStatus() != VoucherStatus.COMPLETED) {
            throw new FieldValidationException("status",
                    "Chỉ lập phiếu ghi tăng cho đề xuất đã vào kế hoạch được duyệt");
        }
        // Theo số đưa vào kế hoạch, dòng bằng 0 không thành dòng phiếu ghi tăng.
        List<IntakeLine> lines = intakeLines(voucher);
        List<PurchasedItem> items = new ArrayList<>();
        if (picks == null) {
            for (IntakeLine l : lines) {
                if (l.remaining() > 0) {
                    items.add(new PurchasedItem(l.catalogId(), l.name(), l.remaining(), l.unitPrice()));
                }
            }
        } else {
            Map<Long, IntakeLine> byId = new HashMap<>();
            lines.forEach(l -> byId.put(l.lineId(), l));
            // Gộp các lần chọn cùng một dòng rồi mới so với số còn lại.
            Map<Long, Integer> wanted = new java.util.LinkedHashMap<>();
            for (IntakePick pick : picks) {
                IntakeLine l = pick == null ? null : byId.get(pick.lineId());
                if (l == null) {
                    throw new FieldValidationException("lines", "Dòng không thuộc đề xuất này");
                }
                int qty = pick.quantity() == null ? l.remaining() : pick.quantity();
                if (qty > 0) {
                    wanted.merge(l.lineId(), qty, Integer::sum);
                }
            }
            for (Map.Entry<Long, Integer> e : wanted.entrySet()) {
                IntakeLine l = byId.get(e.getKey());
                int qty = e.getValue();
                if (qty > l.remaining()) {
                    throw new FieldValidationException("lines", "\"%s\" chỉ còn %d chưa nhập".formatted(l.name(), l.remaining()));
                }
                items.add(new PurchasedItem(l.catalogId(), l.name(), qty, l.unitPrice()));
            }
        }
        if (items.isEmpty()) {
            // Danh sách rỗng là kế hoạch không mua dòng nào, phải tách riêng vì allMatch trên danh sách rỗng luôn đúng.
            throw new FieldValidationException("lines", lines.isEmpty()
                    ? "Kế hoạch không đưa thiết bị nào của đề xuất này vào mua — không có gì để nhập"
                    : lines.stream().allMatch(l -> l.remaining() == 0)
                            ? "Đề xuất này đã nhập đủ hàng" : "Vui lòng chọn ít nhất một thiết bị để nhập");
        }
        // Đơn vị giao mặc định là Sở lập kế hoạch.
        String deliveringUnit = voucher.getPlan() == null || voucher.getPlan().getManagingBody() == null ? null
                : voucher.getPlan().getManagingBody().getName();
        // Mua theo kế hoạch của Sở thì nguồn kinh phí mặc định là ngân sách, người lập đổi được trên phiếu.
        EquipmentIntake intake = intakes.createFromPurchase(voucher.getSchool().getId(), FundingSource.STATE_BUDGET,
                items, "Nhập hàng mua theo đề xuất " + voucher.getCode(), voucher.getId(), voucher.getCode(), deliveringUnit);
        if (voucher.getIntakeId() == null) {
            voucher.setIntakeId(intake.getId());
        }
        repository.persist(voucher);
        return intake;
    }

    /** Đề xuất không có nút hoàn tất vì do kế hoạch hoàn tất. Còn dòng chưa nhập đủ thì có nút lập phiếu ghi tăng. */
    @Override
    @Transactional(propagation = Propagation.SUPPORTS)
    public Set<String> actions(PurchaseProposal voucher, Map<String, Boolean> can, boolean canApprove) {
        Set<String> actions = new LinkedHashSet<>(super.actions(voucher, can, canApprove));
        actions.remove("complete");
        if (voucher.getPlan() != null) {
            actions.remove("cancel");
        }
        // Chưa có phiếu ghi tăng nào thì không cần đếm số đã nhập, tránh thêm truy vấn cho mỗi dòng danh sách.
        if (voucher.getStatus() == VoucherStatus.COMPLETED && Boolean.TRUE.equals(can.get("write"))
                && (voucher.getIntakeId() == null
                        ? voucher.getLines().stream().anyMatch(l -> l.effectiveQuantity() > 0)
                        : intakeLines(voucher).stream().anyMatch(l -> l.remaining() > 0))) {
            actions.add("intake");
        }
        return actions;
    }

    @Override
    @Transactional
    public PurchaseProposal complete(Long id, String note) {
        throw new FieldValidationException("status",
                "Đề xuất hoàn tất khi kế hoạch mua sắm chứa nó được duyệt, không hoàn tất bằng tay");
    }

    /**
     * Thiết bị đang có ở một đề xuất khác. {@code returned} là nháp bị trả về, {@code code} trống khi chưa từng trình.
     */
    public record Overlap(Long catalogId, Long proposalId, String code, VoucherStatus status,
            ApprovalStep approvalStep, boolean returned, int quantity, String unitName) {
    }

    /** Trạng thái đề xuất còn hiệu lực. */
    private static final Set<VoucherStatus> LIVE = Set.of(VoucherStatus.DRAFT, VoucherStatus.PENDING,
            VoucherStatus.APPROVED, VoucherStatus.COMPLETED);

    /**
     * Các thiết bị đang có ở những đề xuất còn hiệu lực khác của trường, để cảnh báo xin trùng, không chặn.
     * Số lượng đếm cùng luật với {@link ProposedQuantity}, tính cả phiếu nháp. Chỉ gồm đề xuất người gọi đọc được.
     */
    public List<Overlap> overlaps(Long schoolId, Long excludeId) {
        Specification<PurchaseProposal> spec = rowLevel.<PurchaseProposal>scope(PurchaseProposal.class,
                        com.g123.sfems.shared.security.rowlevel.Action.READ)
                .and(campusRead())
                .and((root, q, cb) -> cb.equal(root.get("school").get("id"), schoolId))
                .and((root, q, cb) -> root.get("status").in(LIVE));
        if (excludeId != null) {
            spec = spec.and((root, q, cb) -> cb.notEqual(root.get("id"), excludeId));
        }
        List<Overlap> result = new ArrayList<>();
        for (PurchaseProposal p : repository.findAll(spec, org.springframework.data.domain.Sort.by("id"))) {
            boolean completed = p.getStatus() == VoucherStatus.COMPLETED;
            // Phần đã lên sổ là phần đã vào phiếu ghi tăng trừ phần ở phiếu chưa hoàn tất.
            Map<Long, Integer> arrived = new HashMap<>();
            if (completed && p.getIntakeId() != null) {
                Map<Long, Integer> pending = intakes.pendingBySource(RESOURCE, p.getId());
                intakes.receivedBySource(RESOURCE, p.getId()).forEach((catalog, total) ->
                        arrived.put(catalog, total - pending.getOrDefault(catalog, 0)));
            }
            for (PurchaseProposalLine line : p.getLines()) {
                Long catalogId = line.getCatalog().getId();
                int wanted = completed ? line.effectiveQuantity() : line.getQuantity() == null ? 0 : line.getQuantity();
                int done = Math.max(0, Math.min(wanted, arrived.getOrDefault(catalogId, 0)));
                arrived.merge(catalogId, -done, Integer::sum);
                if (wanted - done <= 0) {
                    continue;
                }
                result.add(new Overlap(catalogId, p.getId(), p.getCode(), p.getStatus(),
                        p.getApprovalStep(), p.getStatus() == VoucherStatus.DRAFT && p.getReturnNote() != null,
                        wanted - done, line.getUnitName()));
            }
        }
        return result;
    }

    @Override
    protected PurchaseProposal initialize(PurchaseProposal voucher) {
        Hibernate.initialize(voucher.getLines());
        if (voucher.getPlan() != null) {
            voucher.getPlan().getTitle();
        }
        return voucher;
    }

    @Override
    protected Specification<PurchaseProposal> filters(ListParams params) {
        List<Specification<PurchaseProposal>> specs = new ArrayList<>();
        for (ListParams.Criterion c : params.filters()) {
            Specification<PurchaseProposal> spec = switch (c.field()) {
                case "proposalDate" -> VoucherSpecs.date("proposalDate", c);
                case "budgetYear" -> (root, q, cb) -> cb.equal(root.get("budgetYear"), Integer.valueOf(c.value()));
                case "plan.id" -> (root, q, cb) -> cb.equal(root.get("plan").get("id"), Long.valueOf(c.value()));
                case "unplanned" -> "true".equals(c.value())
                        ? (root, q, cb) -> cb.and(cb.isNull(root.get("plan")),
                                cb.equal(root.get("status"), VoucherStatus.APPROVED))
                        : null;
                default -> null;
            };
            if (spec != null) {
                specs.add(spec);
            }
        }
        // Năm ngân sách là năm kết thúc của năm học. Đề xuất chưa khai năm ngân sách thì lọc theo ngày đề xuất.
        Long yearId = VoucherSpecs.schoolYearId(params);
        if (yearId != null) {
            specs.add((root, q, cb) -> {
                var year = q.subquery(Long.class);
                var y = year.from(SchoolYear.class);
                year.select(y.get("id")).where(cb.equal(y.get("id"), yearId), cb.equal(
                        cb.extract(LocalDateField.YEAR, y.<LocalDate>get("endDate")), root.get("budgetYear")));
                return cb.or(cb.exists(year), cb.and(cb.isNull(root.get("budgetYear")),
                        VoucherSpecs.inSchoolYear(q, cb, root.get("proposalDate"), yearId)));
            });
        }
        params.search().ifPresent(term -> specs.add((root, q, cb) -> cb.or(
                ListParams.foldedLike(cb, root.get("code"), term),
                ListParams.foldedLike(cb, root.get("reason"), term),
                ListParams.foldedLike(cb, root.get("school").get("name"), term))));
        return Specification.allOf(specs);
    }

    @Override
    protected Set<String> sortable() {
        return Set.of("id", "code", "status", "proposalDate", "budgetYear", "createdAt", "updatedAt");
    }

    /**
     * {@code defaultNames}: tên lấy theo danh mục của các dòng cũ và thiết bị tương ứng. {@code kept}: thiết bị đã có trên
     * phiếu, được giữ dù đã ngừng dùng.
     */
    private List<PurchaseProposalLine> buildLines(PurchaseProposal voucher, List<PurchaseProposalApi.LineInput> inputs,
            Map<String, Long> defaultNames, Set<Long> kept) {
        List<PurchaseProposalLine> result = new ArrayList<>();
        if (inputs == null) {
            return result;
        }
        int lineNo = 1;
        for (PurchaseProposalApi.LineInput input : inputs) {
            if (input.catalog() == null || input.catalog().id() == null) {
                throw new FieldValidationException("lines", "Dòng %d: chưa chọn thiết bị".formatted(lineNo));
            }
            if (input.quantity() == null || input.quantity() <= 0) {
                throw new FieldValidationException("lines", "Dòng %d: số lượng phải lớn hơn 0".formatted(lineNo));
            }
            if (input.quantity() > MAX_QUANTITY) {
                throw new FieldValidationException("lines", "Dòng %d: số lượng tối đa 10.000".formatted(lineNo));
            }
            EquipmentCatalog catalog = catalogs.get(input.catalog().id());
            catalogs.requireOwnedBy(catalog, voucher.getSchool(), lineNo);
            // Thiết bị mới đưa vào phải còn dùng trong danh mục.
            if (Boolean.FALSE.equals(catalog.getActive()) && !kept.contains(catalog.getId())) {
                throw new FieldValidationException("lines", "Dòng %d: thiết bị \"%s\" đã ngừng dùng trong danh mục — chọn thiết bị khác"
                        .formatted(lineNo, catalog.getName()));
            }
            PurchaseProposalLine line = new PurchaseProposalLine();
            line.setLineNo(lineNo);
            line.setKind(input.kind());
            line.setCatalog(catalog);
            String name = trimToNull(input.name());
            Long nameOf = name == null ? null : defaultNames.get(name);
            if (nameOf != null && !nameOf.equals(catalog.getId())) {
                name = null;
            }
            line.setName(name == null ? catalog.getName() : name);
            String unit = trimToNull(input.unitName());
            line.setUnitName(unit != null ? unit : catalog.getUnit() == null ? null : catalog.getUnit().getName());
            line.setQuantity(input.quantity());
            line.setUnitPrice(input.unitPrice());
            line.setNote(trimToNull(input.note()));
            line.setDetails(lineDetails(input.details(), voucher.getSchool(), lineNo));
            AdequacyService.Snapshot snapshot = adequacy.snapshot(voucher.getSchool().getId(), catalog.getId());
            line.setCurrentQuantity(snapshot.current());
            line.setRequiredQuantity(snapshot.required());
            result.add(line);
            lineNo++;
        }
        return result;
    }

    /** Đề xuất lọc theo cơ sở ghi trên phiếu, để trống là cơ sở chính. */
    public static final VoucherCampus.Shape CAMPUS_SHAPE = new VoucherCampus.Shape(List.of(), List.of(), List.of(),
            List.of("campus"));

    @Override
    protected VoucherCampus.Shape campusShape() {
        return CAMPUS_SHAPE;
    }
}
