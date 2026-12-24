package com.g123.sfems.module.school.voucher;

import com.g123.sfems.module.system.approvalflow.ApprovalFlowService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * API cấu hình form của một loại phiếu, kèm các cấp duyệt đang áp dụng. Không chứa dữ liệu nên ai đăng nhập cũng đọc
 * được. {@code approvalSteps} rỗng là phiếu không cần duyệt, form dựa vào đó để đặt tên nút.
 */
@RestController
public class VoucherFormController {

    private final VoucherForms forms;
    private final ApprovalFlowService approvalFlows;

    public VoucherFormController(VoucherForms forms, ApprovalFlowService approvalFlows) {
        this.forms = forms;
        this.approvalFlows = approvalFlows;
    }

    @GetMapping("/api/voucher_forms/{resource}")
    public Map<String, Object> form(@PathVariable String resource) {
        Map<String, Object> form = new LinkedHashMap<>(forms.form(resource));
        approvalFlows.stepsOf(resource).ifPresent(steps -> form.put("approvalSteps", steps));
        return form;
    }
}
