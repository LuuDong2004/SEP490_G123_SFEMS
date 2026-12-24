package com.g123.sfems.module.school.voucher;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.SchoolVoucher;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.security.rowlevel.DefaultScope;
import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.RowLevelPolicySet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Các trường dùng được trong phân quyền dòng của phiếu. Vai trò không có chính sách thì không thấy phiếu nào. */
public abstract class VoucherPolicies<V extends SchoolVoucher> implements RowLevelPolicySet<V> {

    @Override
    public DefaultScope defaultScope() {
        return DefaultScope.NONE;
    }

    @Override
    public List<FieldDescriptor> fields() {
        List<FieldDescriptor> fields = new ArrayList<>(List.of(
                FieldDescriptor.id("id"),
                FieldDescriptor.reference("school", School.class),
                FieldDescriptor.column("status", VoucherStatus.class, false),
                // Có lời nhắn trả lại nghĩa là phiếu đã từng được trình. Phiếu bị trả về DRAFT nên chỉ xét status thì
                // không phân biệt được.
                FieldDescriptor.column("returnNote", String.class, true),
                // Cấp duyệt cao nhất phiếu từng lên tới, để Sở chỉ thấy phiếu đã trình tới mình.
                FieldDescriptor.column("reachedStep", ApprovalStep.class, true),
                // Người lập, để ẩn nháp của người khác mà vẫn thấy nháp của chính mình.
                FieldDescriptor.column("createdById", Long.class, true),
                FieldDescriptor.column("createdAt", Instant.class, false)));
        fields.addAll(extraFields());
        return fields;
    }

    protected List<FieldDescriptor> extraFields() {
        return List.of();
    }

    @Override
    public Set<String> notCheckSafe() {
        return Set.of("id", "createdAt", "updatedAt");
    }
}
