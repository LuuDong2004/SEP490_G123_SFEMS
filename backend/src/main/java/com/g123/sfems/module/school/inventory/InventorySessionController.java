package com.g123.sfems.module.school.inventory;

import com.g123.sfems.domain.school.inventory.InventorySession;
import com.g123.sfems.module.school.voucher.VoucherController;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API phiếu kiểm kê {@code /api/inventory_sessions}, gồm kiểm đếm, kiểm kê CSVC, chênh lệch và lập phiếu xử lý. */
@RestController
@RequestMapping("/api/inventory_sessions")
public class InventorySessionController
        extends VoucherController<InventorySession, InventorySessionApi.Request, InventorySessionApi.Patch> {

    private final InventorySessionService sessions;
    private final InventoryDiscrepancies discrepancies;
    private final InventoryFacilityService facilities;

    public InventorySessionController(InventorySessionService service, RowLevelSecurity rowLevel,
            InventoryDiscrepancies discrepancies, InventoryFacilityService facilities) {
        super(service, rowLevel);
        this.sessions = service;
        this.discrepancies = discrepancies;
        this.facilities = facilities;
    }

    /** Danh sách hạng mục CSVC của phiếu. */
    @GetMapping("/{id}/facility-lines")
    public InventoryFacilityApi.Lines facilityLines(@PathVariable Long id) {
        require("read");
        return facilities.list(id);
    }

    /** Lập hoặc bổ sung danh sách hạng mục CSVC khi phiếu còn nháp. */
    @PostMapping("/{id}/facility-lines/generate")
    public InventoryFacilityApi.Lines generateFacilityLines(@PathVariable Long id) {
        require("write");
        return facilities.generate(id);
    }

    @PutMapping("/{id}/facility-lines/{lineId}")
    public InventoryFacilityApi.Lines updateFacilityLine(@PathVariable Long id, @PathVariable Long lineId,
            @Valid @RequestBody InventoryFacilityApi.LineUpdate request) {
        require("write");
        return facilities.update(id, lineId, request);
    }

    /** Ghi kết quả kiểm kê CSVC của phiếu đã duyệt vào hồ sơ. */
    @PostMapping("/{id}/facility-lines/apply")
    public InventoryFacilityApi.Applied applyFacilityLines(@PathVariable Long id) {
        require("read");
        return facilities.apply(id);
    }

    /** Các phiếu kiểm kê đang mở của trường. Phiếu người gọi không đọc được thì không kèm đường dẫn. */
    @GetMapping("/active")
    public List<InventorySessionService.ActiveInventory> active() {
        require("read");
        return sessions.activeForMySchool();
    }

    /** Chênh lệch của phiếu theo phòng và theo môn. */
    @GetMapping("/{id}/breakdown")
    public InventoryDiscrepancies.SessionBreakdown breakdown(@PathVariable Long id) {
        require("read");
        return discrepancies.session(id);
    }

    @PostMapping("/{id}/count")
    public Object count(@PathVariable Long id, @Valid @RequestBody InventorySessionApi.Count request) {
        require("write");
        return respond(sessions.count(id, request));
    }

    /** Các nhóm chênh lệch của phiếu đã duyệt và số thiết bị chưa có phiếu xử lý. */
    @GetMapping("/{id}/follow-ups")
    public List<InventorySessionService.FollowUpState> followUps(@PathVariable Long id) {
        require("read");
        return sessions.followUps(id);
    }

    /** Lập nhanh phiếu nháp xử lý một nhóm chênh lệch. Cần quyền ghi của loại phiếu được lập. */
    @PostMapping("/{id}/follow-ups")
    public InventorySessionService.FollowUpResult followUp(@PathVariable Long id,
            @RequestParam InventorySessionService.FollowUp kind) {
        require("read");
        String code = kind.resource() + ":write";
        if (!CurrentUser.has(code)) {
            throw new AccessDeniedException(code);
        }
        return sessions.followUp(id, kind);
    }

    /** Đếm số tóm tắt của cả trang bằng một câu SQL, không nạp các dòng của phiếu. */
    @Override
    protected List<Object> listRows(List<InventorySession> vouchers) {
        Map<Long, InventorySessionApi.Summary> summaries =
                sessions.summaries(vouchers.stream().map(InventorySession::getId).toList());
        return vouchers.stream()
                .map(v -> withoutLines(respond(v, (session, can, actions) ->
                        InventorySessionApi.Response.listRow(session, can, actions, summaries.get(session.getId())))))
                .toList();
    }

    @Override
    protected Object toResponse(InventorySession voucher, Map<String, Boolean> can, Set<String> actions) {
        return InventorySessionApi.Response.from(voucher, can, actions);
    }
}
