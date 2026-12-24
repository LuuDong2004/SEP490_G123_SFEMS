package com.g123.sfems.module.school.intake;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.security.rowlevel.DefaultScope;
import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.RowLevelPolicySet;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Phân quyền dòng của phiếu ghi tăng.
 * Luật "chỉ sửa phiếu nháp" để ở service, vì chặn ghi theo {@code status} sẽ chặn luôn việc chuyển trạng thái.
 */
@Component
public class EquipmentIntakePolicies implements RowLevelPolicySet<EquipmentIntake> {

    @Override
    public String resource() {
        return "equipment_intakes";
    }

    @Override
    public Class<EquipmentIntake> entityClass() {
        return EquipmentIntake.class;
    }

    @Override
    public DefaultScope defaultScope() {
        return DefaultScope.NONE;
    }

    @Override
    public List<FieldDescriptor> fields() {
        return List.of(
                FieldDescriptor.id("id"),
                FieldDescriptor.reference("school", School.class),
                FieldDescriptor.column("status", VoucherStatus.class, false),
                // Có lời nhắn trả lại nghĩa là phiếu đã từng được trình.
                FieldDescriptor.column("returnNote", String.class, true),
                // Cấp duyệt cao nhất phiếu từng lên tới.
                FieldDescriptor.column("reachedStep", ApprovalStep.class, true),
                FieldDescriptor.column("intakeDate", LocalDate.class, false),
                FieldDescriptor.column("createdAt", Instant.class, false));
    }

    @Override
    public Set<String> notCheckSafe() {
        return Set.of("id", "createdAt", "updatedAt");
    }
}
