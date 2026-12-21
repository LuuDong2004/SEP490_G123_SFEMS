package com.g123.sfems.module.school.procurement;

import com.g123.sfems.shared.web.HeavyQuery;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.module.school.voucher.VoucherController;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.CurrentUser;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API đề xuất mua sắm {@code /api/purchase_proposals}, kèm mức đáp ứng định mức ({@code /adequacy},
 * {@code /adequacy-summary}) và lập phiếu ghi tăng từ đề xuất.
 */
@RestController
@RequestMapping("/api/purchase_proposals")
public class PurchaseProposalController
        extends VoucherController<PurchaseProposal, PurchaseProposalApi.Request, PurchaseProposalApi.Patch> {

    public record IntakeCreated(Long intakeId) {
    }

    private static final MediaType XLSX = MediaType
            .parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final PurchaseProposalService proposals;
    private final AdequacyService adequacy;

    public PurchaseProposalController(PurchaseProposalService service, RowLevelSecurity rowLevel,
            AdequacyService adequacy) {
        super(service, rowLevel);
        this.proposals = service;
        this.adequacy = adequacy;
    }

    @GetMapping("/adequacy")
    public AdequacyService.SchoolAdequacy adequacy(@RequestParam(required = false) Long schoolId,
            @RequestParam(required = false) Long campusId) {
        require("read");
        return adequacy.forSchool(resolveSchool(schoolId), campusId);
    }

    @GetMapping("/adequacy.xlsx")
    public ResponseEntity<byte[]> adequacyExcel(@RequestParam(required = false) Long schoolId,
            @RequestParam(required = false) Long campusId) {
        require("read");
        AdequacyService.SchoolAdequacy a = adequacy.forSchool(resolveSchool(schoolId), campusId);
        return xlsx("Thiết bị tối thiểu - " + a.schoolCode() + ".xlsx", AdequacyExcel.school(a));
    }

    @HeavyQuery
    @GetMapping("/adequacy-summary")
    public AdequacyService.Summary adequacySummary(@RequestParam(required = false) Long campusId) {
        require("read");
        return adequacy.summary(campusId);
    }

    @GetMapping("/adequacy-summary.xlsx")
    public ResponseEntity<byte[]> adequacySummaryExcel(@RequestParam(required = false) Long campusId) {
        require("read");
        return xlsx("Đáp ứng thiết bị tối thiểu.xlsx", AdequacyExcel.summary(adequacy.summary(campusId)));
    }

    /** Các thiết bị đang có ở đề xuất khác của trường, để cảnh báo xin trùng. {@code excludeId} là đề xuất đang xem. */
    @GetMapping("/overlaps")
    public List<PurchaseProposalService.Overlap> overlaps(@RequestParam(required = false) Long schoolId,
            @RequestParam(required = false) Long excludeId) {
        require("read");
        return proposals.overlaps(resolveSchool(schoolId), excludeId);
    }

    /** Không nêu trường thì lấy trường duy nhất tài khoản thấy được. */
    private Long resolveSchool(Long schoolId) {
        if (schoolId != null) {
            return schoolId;
        }
        Set<Long> visible = adequacy.visibleSchools();
        if (visible == null || visible.size() != 1) {
            throw new FieldValidationException("schoolId", "Vui lòng chọn trường");
        }
        return visible.iterator().next();
    }

    private static ResponseEntity<byte[]> xlsx(String filename, byte[] body) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                .contentType(XLSX)
                .body(body);
    }

    /** Lập phiếu ghi tăng nháp từ đề xuất. Cần cả quyền ghi phiếu ghi tăng. */
    @PostMapping("/{id}/intake")
    public IntakeCreated createIntake(@PathVariable Long id, @Valid @RequestBody(required = false) IntakeRequest request) {
        require("write");
        if (!CurrentUser.has("equipment_intakes:write")) {
            throw new AccessDeniedException("equipment_intakes:write");
        }
        EquipmentIntake intake = proposals.createIntake(id, request == null ? null : request.lines());
        return new IntakeCreated(intake.getId());
    }

    /** Các dòng và số lượng nhập đợt này, không gửi {@code lines} thì nhập hết phần còn lại. */
    public record IntakeRequest(@Valid List<PurchaseProposalService.IntakePick> lines) {
    }

    /** Các dòng của đề xuất kèm số đã nhập và số còn phải nhập. */
    @GetMapping("/{id}/intake-lines")
    public List<PurchaseProposalService.IntakeLine> intakeLines(@PathVariable Long id) {
        require("read");
        return proposals.intakeLines(id);
    }

    @Override
    protected Object toResponse(PurchaseProposal voucher, Map<String, Boolean> can, Set<String> actions) {
        return PurchaseProposalApi.Response.from(voucher, can, actions);
    }
}
