package com.g123.sfems.module.school.voucher;

import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.SchoolVoucher;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherEvent.Action;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.module.system.approvalflow.ApprovalFlowService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import com.g123.sfems.module.school.voucher.VoucherDecisionNotifier.VoucherDecided;
import com.g123.sfems.module.school.voucher.VoucherDecisionNotifier.VoucherDecided.Decision;
import com.g123.sfems.module.school.voucher.VoucherProgressNotifier.VoucherApproved;
import com.g123.sfems.module.school.voucher.VoucherProgressNotifier.VoucherAwaiting;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Các bước duyệt dùng chung cho mọi loại phiếu: trình, duyệt từng cấp, trả lại, từ chối, huỷ, hoàn tất,
 * mỗi bước ghi vào {@code voucher_events}. Việc ghi vào sổ thiết bị do service của từng loại phiếu làm sau khi
 * {@link #approve} báo đã qua bước cuối.
 *
 * <p>Người duyệt phải có mã quyền {@code <loại phiếu>:approve} (kiểm ở controller) và thuộc đúng cấp của bước đang chờ
 * (kiểm ở {@link #inTier}). Trả lại và từ chối bắt buộc có lý do.
 */
@Component
public class VoucherWorkflow {

    private final VoucherEventRepository events;
    private final DocumentNumberService numbers;
    private final RowLevelPrincipalResolver principals;
    private final ManagedSchoolsCache managedSchools;
    private final JdbcTemplate jdbc;
    private final ApprovalFlowService approvalFlows;
    private final ApplicationEventPublisher publisher;
    private final InventoryFreeze inventoryFreeze;
    private final VoucherCampus campus;

    public VoucherWorkflow(
            VoucherEventRepository events,
            DocumentNumberService numbers,
            RowLevelPrincipalResolver principals,
            ManagedSchoolsCache managedSchools,
            JdbcTemplate jdbc,
            ApprovalFlowService approvalFlows,
            ApplicationEventPublisher publisher,
            InventoryFreeze inventoryFreeze,
            VoucherCampus campus) {
        this.events = events;
        this.numbers = numbers;
        this.principals = principals;
        this.managedSchools = managedSchools;
        this.jdbc = jdbc;
        this.approvalFlows = approvalFlows;
        this.publisher = publisher;
        this.inventoryFreeze = inventoryFreeze;
        this.campus = campus;
    }

    /**
     * Trình phiếu: cấp số phiếu nếu chưa có rồi chờ duyệt ở bước đầu tiên.
     *
     * @return {@code true} khi phiếu không cần ai duyệt và đã {@code APPROVED}, service phải làm tiếp việc của lần
     *   duyệt cuối
     */
    public boolean submit(SchoolVoucher voucher, String resource) {
        require(voucher, VoucherStatus.DRAFT, "trình");
        // Đang kiểm kê thì khoá số liệu, kiểm ở đây để áp dụng cho mọi loại phiếu.
        inventoryFreeze.requireNotFrozen(resource, voucher.getId(), voucher.getSchool().getId());
        if (voucher.getCode() == null) {
            voucher.setCode(numbers.reserve(voucher.getSchool(), voucher.numberPrefix(), voucher.documentDate()));
        }
        VoucherStatus from = voucher.getStatus();
        voucher.setSubmittedAt(Instant.now());
        voucher.setSubmittedById(CurrentUser.id().orElse(null));
        voucher.setRejectReason(null);

        ApprovalStep first = nextStep(voucher, null);
        voucher.setApprovalStep(first);
        voucher.setStatus(first == null ? VoucherStatus.APPROVED : VoucherStatus.PENDING);
        record(voucher, resource, Action.SUBMIT, from, null, null);
        if (first != null) {
            awaiting(voucher, resource, first);
        }
        return first == null;
    }

    /**
     * Duyệt bước đang chờ.
     *
     * @return {@code true} khi đây là bước cuối, phiếu đã {@code APPROVED} và service phải làm tiếp việc của mình
     */
    public boolean approve(SchoolVoucher voucher, String resource, String note) {
        require(voucher, VoucherStatus.PENDING, "duyệt");
        requireTier(voucher);
        inventoryFreeze.requireNotFrozen(resource, voucher.getId(), voucher.getSchool().getId());
        ApprovalStep step = voucher.getApprovalStep();
        ApprovalStep next = nextStep(voucher, step);
        if (next != null) {
            voucher.setApprovalStep(next);
            record(voucher, resource, Action.APPROVE, VoucherStatus.PENDING, step, trimToNull(note));
            awaiting(voucher, resource, next);
            return false;
        }
        voucher.setApprovalStep(null);
        voucher.setStatus(VoucherStatus.APPROVED);
        record(voucher, resource, Action.APPROVE, VoucherStatus.PENDING, step, trimToNull(note));
        Long submitter = voucher.getSubmittedById() != null ? voucher.getSubmittedById() : voucher.getCreatedById();
        publisher.publishEvent(new VoucherApproved(resource, voucher.getId(), voucher.getCode(), submitter));
        return true;
    }

    /** Trả về người lập để sửa. Phiếu về nháp, giữ nguyên số phiếu. */
    public void returnToDraft(SchoolVoucher voucher, String resource, String note) {
        require(voucher, VoucherStatus.PENDING, "trả lại");
        requireTier(voucher);
        String message = requireNote(note, "Ghi rõ cần sửa gì trước khi trả lại");
        ApprovalStep step = voucher.getApprovalStep();
        voucher.setApprovalStep(null);
        voucher.setStatus(VoucherStatus.DRAFT);
        voucher.setReturnNote(message);
        record(voucher, resource, Action.RETURN, VoucherStatus.PENDING, step, message);
        decided(voucher, resource, Decision.RETURNED, message);
    }

    /** Từ chối, phiếu dừng hẳn. */
    public void reject(SchoolVoucher voucher, String resource, String reason) {
        require(voucher, VoucherStatus.PENDING, "từ chối");
        requireTier(voucher);
        String message = requireNote(reason, "Ghi lý do từ chối");
        ApprovalStep step = voucher.getApprovalStep();
        voucher.setApprovalStep(null);
        voucher.setStatus(VoucherStatus.REJECTED);
        voucher.setRejectReason(message);
        record(voucher, resource, Action.REJECT, VoucherStatus.PENDING, step, message);
        decided(voucher, resource, Decision.REJECTED, message);
    }

    /** Báo những người duyệt được bước {@code step}, xem {@link VoucherProgressNotifier}. */
    private void awaiting(SchoolVoucher voucher, String resource, ApprovalStep step) {
        School school = voucher.getSchool();
        publisher.publishEvent(new VoucherAwaiting(resource, voucher.getId(), voucher.getCode(), step,
                school == null ? null : school.getId(), school == null ? "" : school.getName(),
                step == ApprovalStep.SCHOOL ? campus.touchedCampuses(voucher) : Set.of()));
    }

    /** Báo người trình, không có thì người lập, xem {@link VoucherDecisionNotifier}. */
    private void decided(SchoolVoucher voucher, String resource, Decision decision, String message) {
        Long recipient = voucher.getSubmittedById() != null ? voucher.getSubmittedById() : voucher.getCreatedById();
        publisher.publishEvent(new VoucherDecided(resource, voucher.getId(), voucher.getCode(), decision, message,
                recipient));
    }

    /** Người lập huỷ phiếu nháp. */
    public void cancel(SchoolVoucher voucher, String resource, String reason) {
        require(voucher, VoucherStatus.DRAFT, "huỷ");
        voucher.setStatus(VoucherStatus.CANCELLED);
        voucher.setCancelReason(trimToNull(reason));
        record(voucher, resource, Action.CANCEL, VoucherStatus.DRAFT, null, trimToNull(reason));
    }

    /** Chuyển phiếu đã duyệt sang hoàn tất. */
    public void complete(SchoolVoucher voucher, String resource, String note) {
        require(voucher, VoucherStatus.APPROVED, "hoàn tất");
        voucher.setStatus(VoucherStatus.COMPLETED);
        voucher.setCompletedAt(Instant.now());
        voucher.setCompletedById(CurrentUser.id().orElse(null));
        record(voucher, resource, Action.COMPLETE, VoucherStatus.APPROVED, null, trimToNull(note));
    }

    /** Chỉ xoá được phiếu chưa từng được trình. */
    public void requireDeletable(SchoolVoucher voucher, String resource) {
        if (voucher.getStatus() != VoucherStatus.DRAFT && voucher.getStatus() != VoucherStatus.CANCELLED) {
            throw new FieldValidationException("status", "Chỉ xoá được phiếu nháp hoặc phiếu đã huỷ");
        }
        if (voucher.getCode() != null || events.existsByResourceAndVoucherId(resource, voucher.getId())) {
            throw new FieldValidationException("status",
                    "Phiếu đã từng được trình, không xoá được — nó đã có số và nhật ký duyệt. Hãy huỷ phiếu");
        }
    }

    /**
     * Các nút người gọi bấm được trên phiếu, để màn chi tiết chỉ hiện nút dùng được.
     *
     * @param canWrite   phiếu nằm trong phạm vi ghi của người gọi
     * @param canApprove người gọi có mã quyền {@code :approve} của loại phiếu
     */
    public Set<String> actions(SchoolVoucher voucher, boolean canWrite, boolean canApprove) {
        Set<String> actions = new LinkedHashSet<>();
        switch (voucher.getStatus()) {
            case DRAFT -> {
                if (canWrite) {
                    actions.add("edit");
                    if (!approvesOwnSubmission(voucher, canApprove)) {
                        actions.add("submit");
                        // Phiếu không qua cấp duyệt nào thì trình là xong, cờ này để giao diện ghi nút là "Duyệt".
                        if (nextStep(voucher, null) == null) {
                            actions.add("submit_direct");
                        }
                    }
                    actions.add("cancel");
                    if (voucher.getCode() == null) {
                        actions.add("delete");
                    }
                }
            }
            case PENDING -> {
                if (canApprove && inTier(voucher)) {
                    actions.add("approve");
                    actions.add("return");
                    actions.add("reject");
                }
            }
            case APPROVED -> {
                if (canWrite) {
                    actions.add("complete");
                }
            }
            case CANCELLED -> {
                if (canWrite && voucher.getCode() == null) {
                    actions.add("delete");
                }
            }
            default -> {
            }
        }
        return actions;
    }

    /**
     * Người gọi chính là người duyệt bước đầu của phiếu thì không hiện nút Trình, tránh tự trình cho mình.
     * Phiếu không cần duyệt và quản trị viên thì không áp dụng.
     */
    private boolean approvesOwnSubmission(SchoolVoucher voucher, boolean canApprove) {
        if (!canApprove || nextStep(voucher, null) != ApprovalStep.SCHOOL) {
            return false;
        }
        Optional<RowLevelPrincipal> current = principals.current();
        return current.isPresent()
                && !isAdmin(current.get())
                && Objects.equals(current.get().schoolId(), voucher.getSchool().getId());
    }

    /** Người gọi thuộc đúng cấp của bước đang chờ. */
    public boolean inTier(SchoolVoucher voucher) {
        if (voucher.getApprovalStep() == null) {
            return false;
        }
        Optional<RowLevelPrincipal> current = principals.current();
        if (current.isEmpty()) {
            return false;
        }
        // Quản trị viên không thuộc cấp duyệt nào nên không duyệt được.
        RowLevelPrincipal principal = current.get();
        return switch (voucher.getApprovalStep()) {
            // Lãnh đạo một cơ sở chỉ duyệt phiếu chỉ thuộc cơ sở đó, phiếu thuộc nhiều cơ sở do lãnh đạo cả trường
            // duyệt.
            case SCHOOL -> Objects.equals(principal.schoolId(), voucher.getSchool().getId())
                    && (principal.campusId() == null
                            || campus.touchedCampuses(voucher).equals(Set.of(principal.campusId())));
            case MANAGING_BODY -> principal.managingBodyId() != null
                    && Objects.equals(principal.managingBodyId(), bodyId(voucher.getSchool()));
        };
    }

    /** Bộ lọc các phiếu đang chờ người gọi duyệt, theo cấp của tài khoản. */
    public <T extends SchoolVoucher> Specification<T> awaitingMe() {
        Optional<RowLevelPrincipal> current = principals.current();
        return (root, query, cb) -> {
            Predicate pending = cb.equal(root.get("status"), VoucherStatus.PENDING);
            if (current.isEmpty()) {
                return cb.disjunction();
            }
            RowLevelPrincipal principal = current.get();
            List<Predicate> mine = new ArrayList<>();
            if (principal.schoolId() != null) {
                mine.add(cb.and(cb.equal(root.get("approvalStep"), ApprovalStep.SCHOOL),
                        cb.equal(root.get("school").get("id"), principal.schoolId())));
            }
            Set<Long> managed = managedSchools.schoolsOf(principal.managingBodyId());
            if (!managed.isEmpty()) {
                mine.add(cb.and(cb.equal(root.get("approvalStep"), ApprovalStep.MANAGING_BODY),
                        root.get("school").get("id").in(managed)));
            }
            if (mine.isEmpty()) {
                return cb.disjunction();
            }
            return cb.and(pending, cb.or(mine.toArray(Predicate[]::new)));
        };
    }

    public List<VoucherEvent> history(String resource, Long voucherId) {
        return events.findByResourceAndVoucherIdOrderByCreatedAtAscIdAsc(resource, voucherId);
    }

    /**
     * Bước duyệt kế tiếp sau {@code current}, null là hết. Trường chưa gán Sở thì bỏ qua bước Sở.
     * So theo cấp chứ không theo vị trí trong chuỗi, vì quản trị viên có thể đổi cấu hình khi phiếu đang chờ duyệt
     * và bước hiện tại không còn trong chuỗi.
     */
    private ApprovalStep nextStep(SchoolVoucher voucher, ApprovalStep current) {
        List<ApprovalStep> chain = approvalFlows.chainOf(voucher);
        for (ApprovalStep step : chain) {
            if (current != null && step.ordinal() <= current.ordinal()) {
                continue;
            }
            if (step == ApprovalStep.MANAGING_BODY && bodyId(voucher.getSchool()) == null) {
                continue;
            }
            return step;
        }
        return null;
    }

    private void requireTier(SchoolVoucher voucher) {
        if (!inTier(voucher)) {
            throw new FieldValidationException("approvalStep",
                    "Phiếu đang chờ %s duyệt — tài khoản của bạn không thuộc cấp này"
                            .formatted(stepLabel(voucher.getApprovalStep())));
        }
    }

    private static void require(SchoolVoucher voucher, VoucherStatus expected, String action) {
        if (voucher.getStatus() == expected) {
            return;
        }
        throw new FieldValidationException("status",
                "Phiếu đang ở trạng thái \"%s\", không %s được".formatted(statusLabel(voucher.getStatus()), action));
    }

    /** Ghi một dòng vào lịch sử duyệt mà không đổi trạng thái phiếu. Bắt buộc có lời nhắn. */
    public void remark(SchoolVoucher voucher, String resource, Action action, String note) {
        String message = requireNote(note, "Ghi rõ thiếu hoặc sai ở đâu để trường chuyển bổ sung");
        record(voucher, resource, action, voucher.getStatus(), null, message);
    }

    private void record(SchoolVoucher voucher, String resource, Action action, VoucherStatus from,
            ApprovalStep step, String note) {
        log(resource, voucher.getId(), action, from, voucher.getStatus(), step, note);
    }

    /** Ghi lịch sử duyệt cho bản ghi không phải phiếu của trường, ví dụ kế hoạch mua sắm. */
    public void log(String resource, Long id, Action action, VoucherStatus from, VoucherStatus to, ApprovalStep step,
            String note) {
        Long actorId = CurrentUser.id().orElse(null);
        events.save(new VoucherEvent(resource, id, action, from, to, step, note, actorId, actorName(actorId)));
    }

    private String actorName(Long actorId) {
        if (actorId == null) {
            return null;
        }
        List<String> names = jdbc.queryForList(
                "SELECT COALESCE(NULLIF(full_name, ''), username) FROM users WHERE id = ?", String.class, actorId);
        return names.isEmpty() ? null : names.get(0);
    }

    private static boolean isAdmin(RowLevelPrincipal principal) {
        return principal.roleCodes().contains("ADMIN");
    }

    private static Long bodyId(School school) {
        if (school == null) {
            return null;
        }
        DepartmentOfEducation body = school.getDepartmentOfEducation();
        return body == null ? null : body.getId();
    }

    /** Số ký tự tối thiểu của lý do trả lại, từ chối. */
    static final int NOTE_MIN = 5;

    private static String requireNote(String note, String message) {
        String trimmed = trimToNull(note);
        if (trimmed == null) {
            throw new FieldValidationException("note", message);
        }
        String problem = FieldRule.REASON.violation(trimmed, 500, NOTE_MIN);
        if (problem != null) {
            throw new FieldValidationException("note", "Lý do " + problem);
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static String stepLabel(ApprovalStep step) {
        if (step == null) {
            return "";
        }
        return switch (step) {
            case SCHOOL -> "lãnh đạo trường";
            case MANAGING_BODY -> "lãnh đạo Sở";
        };
    }

    static String statusLabel(VoucherStatus status) {
        return switch (status) {
            case DRAFT -> "nháp";
            case PENDING -> "chờ duyệt";
            case APPROVED -> "đã duyệt";
            case COMPLETED -> "hoàn tất";
            case REJECTED -> "bị từ chối";
            case CANCELLED -> "đã huỷ";
        };
    }
}
