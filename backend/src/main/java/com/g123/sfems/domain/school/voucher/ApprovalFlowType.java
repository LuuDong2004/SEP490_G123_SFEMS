package com.g123.sfems.domain.school.voucher;

import static com.g123.sfems.domain.school.voucher.ApprovalStep.MANAGING_BODY;
import static com.g123.sfems.domain.school.voucher.ApprovalStep.SCHOOL;

import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.inventory.InventorySession;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Các loại phiếu có luồng phê duyệt và luồng mặc định của từng loại, dùng khi {@code approval_flows} chưa có cấu hình.
 * Chỉ khai luồng mặc định ở đây: {@code approvalChain()} của phiếu và màn cấu hình đều đọc lại từ đây.
 * Đề xuất mua sắm luôn qua lãnh đạo trường rồi lãnh đạo Sở, không cấu hình được.
 */
public enum ApprovalFlowType {
    EQUIPMENT_INTAKES("equipment_intakes", "Phiếu ghi tăng", "Thiết bị", EquipmentIntake.class,
            List.of(SCHOOL), true),
    INVENTORY_SESSIONS("inventory_sessions", "Biên bản kiểm kê", "Thiết bị", InventorySession.class,
            List.of(SCHOOL), true),
    PURCHASE_PROPOSALS("purchase_proposals", "Đề xuất mua sắm", "Mua sắm", PurchaseProposal.class,
            List.of(SCHOOL, MANAGING_BODY), false);

    private final String resource;
    private final String label;
    private final String module;
    private final Class<? extends SchoolVoucher> entity;
    private final List<ApprovalStep> defaultSteps;
    private final boolean configurable;

    ApprovalFlowType(String resource, String label, String module, Class<? extends SchoolVoucher> entity,
            List<ApprovalStep> defaultSteps, boolean configurable) {
        this.resource = resource;
        this.label = label;
        this.module = module;
        this.entity = entity;
        this.defaultSteps = defaultSteps;
        this.configurable = configurable;
    }

    /** Tên resource, cũng là khoá của dòng cấu hình. */
    public String resource() {
        return resource;
    }

    public String label() {
        return label;
    }

    /** Phân hệ chứa loại phiếu này, màn cấu hình gom nhóm theo đó. */
    public String module() {
        return module;
    }

    /** Lớp entity của loại phiếu. */
    public Class<? extends SchoolVoucher> entity() {
        return entity;
    }

    public List<ApprovalStep> defaultSteps() {
        return defaultSteps;
    }

    /** Quản trị viên đổi được luồng không. {@code false} là luôn chạy {@link #defaultSteps()}. */
    public boolean configurable() {
        return configurable;
    }

    public static Optional<ApprovalFlowType> of(String resource) {
        return Arrays.stream(values()).filter(t -> t.resource.equals(resource)).findFirst();
    }

    /** Loại của một phiếu. Dùng {@code isInstance} vì phiếu nạp lười là lớp con proxy của Hibernate. */
    public static Optional<ApprovalFlowType> of(SchoolVoucher voucher) {
        return Arrays.stream(values()).filter(t -> t.entity.isInstance(voucher)).findFirst();
    }
}
