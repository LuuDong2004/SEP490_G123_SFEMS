package com.g123.sfems.module.system.approvalflow;

import com.g123.sfems.domain.school.voucher.ApprovalFlowType;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.SchoolVoucher;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.domain.system.approvalflow.ApprovalFlow;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import com.g123.sfems.shared.web.portal.PortalRoutes;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Luồng phê duyệt của từng loại phiếu. Mặc định khai ở {@link ApprovalFlowType}, quản trị viên cấu hình đè lên qua bảng
 * {@code approval_flows}. Loại có luồng cố định (đề xuất mua sắm) thì luôn dùng mặc định.
 *
 * <p>{@link #chainOf} được {@code VoucherWorkflow} hỏi ở mỗi lần trình, duyệt và khi dựng danh sách phiếu, nên cả bảng được giữ
 * trong bộ nhớ. Nạp lại khi cấu hình đổi và sau mỗi 60 giây, để node khác cũng thấy thay đổi.
 */
@Service
@Transactional(readOnly = true)
public class ApprovalFlowService {

    private static final long TTL_MILLIS = 60_000;

    private final ApprovalFlowRepository flows;
    private final JdbcTemplate jdbc;

    private volatile Map<String, ApprovalFlow> snapshot;
    private volatile long loadedAt;

    public ApprovalFlowService(ApprovalFlowRepository flows, JdbcTemplate jdbc) {
        this.flows = flows;
        this.jdbc = jdbc;
    }

    /** Một loại phiếu trên màn cấu hình: luồng mặc định và luồng đang áp dụng. */
    public record FlowView(
            String resource,
            String label,
            String module,
            List<ApprovalStep> defaultSteps,
            List<ApprovalStep> steps,
            /** {@code false} là luồng cố định theo nghiệp vụ, màn cấu hình chỉ cho xem. */
            boolean configurable,
            boolean customized,
            String note,
            Instant updatedAt,
            String updatedBy) {
    }

    public record FlowRequest(List<@NotNull(message = "Bước duyệt không hợp lệ") ApprovalStep> steps,
            @Text(value = FieldRule.NOTE, label = "Căn cứ / ghi chú") String note) {
    }


    /** Các cấp mà phiếu này phải qua, theo thứ tự. */
    public List<ApprovalStep> chainOf(SchoolVoucher voucher) {
        ApprovalFlowType type = ApprovalFlowType.of(voucher).orElse(null);
        if (type == null) {
            return voucher.approvalChain();
        }
        ApprovalFlow flow = type.configurable() ? current().get(type.resource()) : null;
        return flow == null ? type.defaultSteps() : parse(flow.getSteps());
    }

    /**
     * Các cấp đang áp dụng cho một loại phiếu. Form lập phiếu dùng để biết nút thứ hai là "Trình" hay "Duyệt" khi phiếu chưa có.
     * Danh sách trống là phiếu xong ngay, {@code Optional} rỗng là loại phiếu không có luồng duyệt.
     */
    public Optional<List<ApprovalStep>> stepsOf(String resource) {
        return ApprovalFlowType.of(resource).map(type -> {
            ApprovalFlow flow = type.configurable() ? current().get(type.resource()) : null;
            return flow == null ? type.defaultSteps() : parse(flow.getSteps());
        });
    }


    public List<FlowView> list() {
        Map<String, ApprovalFlow> byResource = flows.findAll().stream()
                .collect(Collectors.toMap(ApprovalFlow::getResource, Function.identity()));
        return Arrays.stream(ApprovalFlowType.values())
                .map(t -> view(t, t.configurable() ? byResource.get(t.resource()) : null)).toList();
    }

    @Transactional
    public FlowView save(String resource, FlowRequest request) {
        ApprovalFlowType type = configurableType(resource);
        List<ApprovalStep> steps = normalize(request.steps());
        requireApprovers(type, steps);
        ApprovalFlow flow = flows.findByResource(type.resource()).orElseGet(() -> {
            ApprovalFlow created = new ApprovalFlow();
            created.setResource(type.resource());
            return created;
        });
        flow.setSteps(join(steps));
        flow.setNote(request.note() == null || request.note().isBlank() ? null : request.note().trim());
        ApprovalFlow saved = flows.save(flow);
        reloadAfterCommit();
        return view(type, saved);
    }

    /** Bỏ cấu hình, loại phiếu về luồng mặc định. */
    @Transactional
    public FlowView reset(String resource) {
        ApprovalFlowType type = configurableType(resource);
        flows.findByResource(type.resource()).ifPresent(flows::delete);
        reloadAfterCommit();
        return view(type, null);
    }


    private FlowView view(ApprovalFlowType type, ApprovalFlow flow) {
        return new FlowView(
                type.resource(), type.label(), type.module(), type.defaultSteps(),
                flow == null ? type.defaultSteps() : parse(flow.getSteps()),
                type.configurable(),
                flow != null,
                flow == null ? null : flow.getNote(),
                flow == null ? null : (flow.getUpdatedAt() != null ? flow.getUpdatedAt() : flow.getCreatedAt()),
                flow == null ? null : actorName(flow.getUpdatedById() != null ? flow.getUpdatedById() : flow.getCreatedById()));
    }

    private static ApprovalFlowType typeOf(String resource) {
        return ApprovalFlowType.of(resource)
                .orElseThrow(() -> new ResourceNotFoundException("Luồng phê duyệt", resource));
    }

    private static ApprovalFlowType configurableType(String resource) {
        ApprovalFlowType type = typeOf(resource);
        if (!type.configurable()) {
            throw new FieldValidationException("steps",
                    "%s luôn qua lãnh đạo trường rồi lãnh đạo Sở, không đổi được luồng".formatted(type.label()));
        }
        return type;
    }

    /**
     * Mỗi bước phải có ít nhất một vai cùng cấp mang quyền duyệt loại phiếu này, không thì phiếu trình lên sẽ kẹt ở bước đó.
     * Cấp trường là vai loại SCHOOL, cấp Sở là vai loại SO, giống luật chọn người duyệt của VoucherApprovers.
     */
    private void requireApprovers(ApprovalFlowType type, List<ApprovalStep> steps) {
        String permission = type.resource() + ":approve";
        String voucher = type.label().toLowerCase(Locale.ROOT);
        for (ApprovalStep step : steps) {
            UserType tier = step == ApprovalStep.SCHOOL ? UserType.SCHOOL : UserType.SO;
            String level = tier == UserType.SCHOOL ? "trường" : "Sở";
            // Cổng của cấp đó không cho ghi loại phiếu này thì không vai nào của cấp đó mang được quyền duyệt.
            PortalRoutes.Rule rule = PortalRoutes.rule(type.resource());
            if (rule != null && rule.write().stream().noneMatch(p -> p.userType() == tier)) {
                throw new FieldValidationException("steps",
                        "%s không duyệt được %s — bỏ bước %s duyệt khỏi luồng".formatted(
                                tier == UserType.SCHOOL ? "Trường" : "Sở", voucher, level));
            }
            Boolean any = jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM roles r
                                   JOIN role_permissions rp ON rp.role_id = r.id
                                   JOIN permissions p ON p.id = rp.permission_id
                                   WHERE r.role_type = ? AND p.code = ?)""", Boolean.class, tier.name(), permission);
            if (!Boolean.TRUE.equals(any)) {
                throw new FieldValidationException("steps",
                        "Chưa có vai nào của %s có quyền duyệt %s — cấp quyền duyệt cho một vai của %s ở màn Vai trò rồi mới thêm bước %s duyệt"
                                .formatted(level, voucher, level, level));
            }
        }
    }

    /** Bỏ trùng và xếp theo cấp (trường rồi Sở), vì phiếu không thể lên Sở trước khi trường duyệt. */
    static List<ApprovalStep> normalize(List<ApprovalStep> steps) {
        return steps == null ? List.of()
                // Bỏ phần tử null để gọi service trực tiếp cũng không lỗi 500.
                : steps.stream().filter(Objects::nonNull).distinct().sorted(Comparator.comparingInt(Enum::ordinal)).toList();
    }

    private static String join(List<ApprovalStep> steps) {
        return steps.stream().map(Enum::name).collect(Collectors.joining(","));
    }

    /** Mã bước không còn dùng thì bỏ qua, không làm hỏng việc duyệt. */
    private static List<ApprovalStep> parse(String steps) {
        if (steps == null || steps.isBlank()) {
            return List.of();
        }
        return Arrays.stream(steps.split(","))
                .map(String::trim)
                .flatMap(code -> Arrays.stream(ApprovalStep.values()).filter(s -> s.name().equals(code)))
                .distinct()
                .sorted(Comparator.comparingInt(Enum::ordinal))
                .toList();
    }

    private Map<String, ApprovalFlow> current() {
        Map<String, ApprovalFlow> map = snapshot;
        if (map == null || System.currentTimeMillis() - loadedAt > TTL_MILLIS) {
            synchronized (this) {
                map = snapshot;
                if (map == null || System.currentTimeMillis() - loadedAt > TTL_MILLIS) {
                    map = flows.findAll().stream()
                            .collect(Collectors.toUnmodifiableMap(ApprovalFlow::getResource, Function.identity()));
                    snapshot = map;
                    loadedAt = System.currentTimeMillis();
                }
            }
        }
        return map;
    }

    /** Nạp lại sau commit. Nạp trước thì yêu cầu khác có thể đọc lại bản cũ. */
    private void reloadAfterCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            snapshot = null;
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                snapshot = null;
            }
        });
    }

    private String actorName(Long actorId) {
        if (actorId == null) {
            return null;
        }
        List<String> names = jdbc.queryForList(
                "SELECT COALESCE(NULLIF(full_name, ''), username) FROM users WHERE id = ?", String.class, actorId);
        return names.isEmpty() ? null : names.get(0);
    }
}
