package com.g123.sfems.module.school.yearprofile;

import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.procurement.PurchaseProposalLine;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.organization.school.service.VisibleSchools;
import com.g123.sfems.module.school.procurement.PurchaseProposalApi;
import com.g123.sfems.module.school.procurement.PurchaseProposalService;
import com.g123.sfems.module.school.procurement.YearAdequacyService;
import com.g123.sfems.module.school.procurement.YearAdequacyService.Row;
import com.g123.sfems.module.school.procurement.YearAdequacyService.SchoolYearResult;
import com.g123.sfems.module.school.procurement.YearAdequacyService.Year;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lập đề xuất mua sắm nháp từ các thiết bị còn thiếu theo chuẩn năm học. Mỗi dòng lưu căn cứ vào
 * {@code proposal_standard_traces} để xem lại từ đề xuất và kế hoạch.
 */
@Service
public class YearGapService {

    public record ProposalLine(Long normId, Long campusId) {
    }

    public record ProposalRequest(Long schoolYearId,
            @Size(max = 500, message = "Tối đa 500 dòng một đề xuất") List<ProposalLine> lines) {
    }

    public record ProposalResult(Long proposalId, String code, int lines) {
    }

    public record Trace(Long proposalId, String proposalCode, String schoolName, String schoolYearName, Long catalogId,
            String catalogCode, String catalogName, String campusName, String normCode, int quantity, Integer requiredTt,
            Integer requiredAdjusted, Integer current, String adjustKind, String adjustReason, String basisText,
            boolean outsideStandard,
            /** Trường đã xác nhận khai năm học chưa. Chưa thì giao diện gắn nhãn cảnh báo, không chặn trình. */
            boolean yearConfirmed) {
    }

    private final JdbcTemplate jdbc;
    private final YearAdequacyService adequacy;
    private final YearStandardService standards;
    private final PurchaseProposalService proposals;
    private final RowLevelPrincipalResolver principals;
    private final VisibleSchools visibleSchools;

    public YearGapService(JdbcTemplate jdbc, YearAdequacyService adequacy, YearStandardService standards,
            PurchaseProposalService proposals,
            RowLevelPrincipalResolver principals, VisibleSchools visibleSchools) {
        this.jdbc = jdbc;
        this.adequacy = adequacy;
        this.standards = standards;
        this.proposals = proposals;
        this.principals = principals;
        this.visibleSchools = visibleSchools;
    }

    /** Lập đề xuất nháp với số lượng bằng số còn thiếu, cộng nhu cầu ngoài thông tư nếu có. */
    @Transactional
    public ProposalResult toProposal(ProposalRequest in) {
        Long school = ownSchool();
        if (in == null || in.lines() == null || in.lines().isEmpty()) {
            throw new FieldValidationException("lines", "Vui lòng chọn thiết bị còn thiếu");
        }
        Year year = adequacy.year(in.schoolYearId());
        SchoolYearResult r = standards.result(school, year);
        record Pick(Row row, int quantity, boolean outside) {
        }
        List<Pick> picks = new ArrayList<>();
        // Không chọn cơ sở thì lấy mọi cơ sở đang thiếu. Dòng cộng cả trường gộp theo thiết bị nên phải khớp cả theo
        // thiết bị.
        List<Row> matched = new ArrayList<>();
        for (ProposalLine l : in.lines()) {
            Set<Long> catalogs = new HashSet<>();
            if (l.campusId() == null) {
                r.campusRows().stream().filter(x -> Objects.equals(x.normId(), l.normId()) && x.catalogId() != null)
                        .forEach(x -> catalogs.add(x.catalogId()));
            }
            r.campusRows().stream()
                    .filter(x -> x.catalogId() != null && (l.campusId() == null
                            ? Objects.equals(x.normId(), l.normId()) || catalogs.contains(x.catalogId())
                            : Objects.equals(x.normId(), l.normId()) && Objects.equals(x.campusId(), l.campusId())))
                    .filter(x -> !matched.contains(x))
                    .forEach(matched::add);
        }
        for (Row row : matched) {
            if (row.shortageAdjusted() != null && row.shortageAdjusted() > 0) {
                picks.add(new Pick(row, row.shortageAdjusted(), false));
            }
            if (row.outsideNeed() != null && row.outsideNeed() > 0 && row.adjustment() != null
                    && "OUTSIDE".equals(row.adjustment().kind()) && !"EXPIRED".equals(row.adjustment().status())) {
                picks.add(new Pick(row, row.outsideNeed(), true));
            }
        }
        if (picks.isEmpty()) {
            throw new FieldValidationException("lines", "Các dòng đã chọn không còn thiếu");
        }
        // Đề xuất không được có hai dòng cùng thiết bị, nên gộp số lượng thành một dòng. Căn cứ vẫn ghi riêng từng
        // phần.
        Map<Long, List<Pick>> byCatalog = new LinkedHashMap<>();
        for (Pick p : picks) {
            byCatalog.computeIfAbsent(p.row().catalogId(), k -> new ArrayList<>()).add(p);
        }
        List<PurchaseProposalApi.LineInput> lines = new ArrayList<>();
        for (List<Pick> group : byCatalog.values()) {
            Row first = group.get(0).row();
            int quantity = group.stream().mapToInt(Pick::quantity).sum();
            Set<String> parts = new LinkedHashSet<>();
            for (Pick p : group) {
                parts.add((p.outside() ? "Ngoài thông tư" : "Theo chuẩn tối thiểu")
                        + (p.row().campusName() == null ? "" : " · " + p.row().campusName()));
            }
            String note = String.join("; ", parts);
            lines.add(new PurchaseProposalApi.LineInput(new IdRef(first.catalogId()), PurchaseProposalLine.Kind.NEW,
                    first.name(), first.unitName(), quantity, null,
                    note.length() > 255 ? note.substring(0, 255) : note, null));
        }
        PurchaseProposal created = proposals.create(new PurchaseProposalApi.Request(new IdRef(school), LocalDate.now(),
                null, "Bổ sung thiết bị còn thiếu theo chuẩn tối thiểu " + year.name().toLowerCase(), null,
                lines, null), new IdRef(school));
        for (Pick p : picks) {
            Row row = p.row();
            jdbc.update("""
                    INSERT INTO proposal_standard_traces (proposal_id, school_id, school_year_id, catalog_id, campus_id,
                        campus_name, norm_id, norm_code, quantity, required_tt, required_adjusted, current_qty, adjust_kind,
                        adjust_reason, basis_text, outside_standard)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", created.getId(), school, year.id(),
                    row.catalogId(), row.campusId(), row.campusName(), row.normId(), row.normCode(), p.quantity(),
                    row.requiredTt(), row.requiredAdjusted(), row.current(),
                    row.adjustment() == null ? null : row.adjustment().kind(),
                    row.adjustment() == null ? null : row.adjustment().reason(), row.basisText(), p.outside());
        }
        return new ProposalResult(created.getId(), created.getCode(), lines.size());
    }

    /** Căn cứ của các dòng trong một đề xuất hoặc trong mọi đề xuất của một kế hoạch. */
    @Transactional(readOnly = true)
    public List<Trace> traces(Long proposalId, Long planId) {
        if (proposalId == null && planId == null) {
            throw new FieldValidationException("proposalId", "Vui lòng chọn đề xuất hoặc kế hoạch");
        }
        String where = proposalId != null ? "p.id = ?" : "p.plan_id = ?";
        return jdbc.query("""
                SELECT t.*, p.code AS proposal_code, s.name AS school_name, y.name AS year_name, c.code AS catalog_code,
                       c.name AS catalog_name,
                       EXISTS (SELECT 1 FROM school_year_profiles yp WHERE yp.school_id = t.school_id
                               AND yp.school_year_id = t.school_year_id AND yp.campus_id IS NULL
                               AND yp.status = 'CONFIRMED') AS year_confirmed
                FROM proposal_standard_traces t JOIN purchase_proposals p ON p.id = t.proposal_id
                JOIN schools s ON s.id = t.school_id JOIN school_years y ON y.id = t.school_year_id
                JOIN equipment_catalogs c ON c.id = t.catalog_id
                WHERE %s%sORDER BY s.name, c.code, t.campus_name NULLS FIRST""".formatted(where,
                visibleSchools.sqlFilter("t.school_id")), (rs, i) -> new Trace(rs.getLong("proposal_id"),
                rs.getString("proposal_code"), rs.getString("school_name"), rs.getString("year_name"),
                rs.getLong("catalog_id"), rs.getString("catalog_code"), rs.getString("catalog_name"),
                rs.getString("campus_name"), rs.getString("norm_code"), rs.getInt("quantity"),
                (Integer) rs.getObject("required_tt"), (Integer) rs.getObject("required_adjusted"),
                (Integer) rs.getObject("current_qty"), rs.getString("adjust_kind"), rs.getString("adjust_reason"),
                rs.getString("basis_text"), rs.getBoolean("outside_standard"), rs.getBoolean("year_confirmed")),
                proposalId != null ? proposalId : planId);
    }

    private Long ownSchool() {
        RowLevelPrincipal p = principals.current().orElseThrow(() -> new AccessDeniedException("Chưa đăng nhập"));
        if (p.schoolId() == null) {
            throw new AccessDeniedException("Chỉ tài khoản của trường");
        }
        return p.schoolId();
    }
}
