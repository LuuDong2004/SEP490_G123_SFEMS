package com.g123.sfems.module.system.approvalflow;

import com.g123.sfems.module.system.approvalflow.ApprovalFlowService.FlowRequest;
import com.g123.sfems.module.system.approvalflow.ApprovalFlowService.FlowView;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API luồng phê duyệt của từng loại phiếu {@code /api/approval_flows}. Trả đủ mọi loại phiếu, không phân trang. Loại chưa cấu
 * hình thì mang luồng mặc định, {@code customized = false}.
 */
@RestController
@RequestMapping("/api/approval_flows")
public class ApprovalFlowController {

    private final ApprovalFlowService flows;

    public ApprovalFlowController(ApprovalFlowService flows) {
        this.flows = flows;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('approval_flows:read')")
    public List<FlowView> list() {
        return flows.list();
    }

    @PutMapping("/{resource}")
    @PreAuthorize("hasAuthority('approval_flows:write')")
    public FlowView save(@PathVariable String resource, @Valid @RequestBody FlowRequest request) {
        return flows.save(resource, request);
    }

    /** Trả loại phiếu này về luồng mặc định. */
    @DeleteMapping("/{resource}")
    @PreAuthorize("hasAuthority('approval_flows:write')")
    public FlowView reset(@PathVariable String resource) {
        return flows.reset(resource);
    }
}
