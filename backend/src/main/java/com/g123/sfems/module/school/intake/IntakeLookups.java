package com.g123.sfems.module.school.intake;

import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.school.intake.EquipmentIntakeDocument;
import com.g123.sfems.domain.school.intake.EquipmentIntakeLine;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.base.dto.RefSummary;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gợi ý khi lập phiếu ghi tăng, đọc từ các phiếu cũ của trường: nhà cung cấp, hoá đơn trùng, lần nhập trước.
 * Trường đọc qua {@link SchoolService#get} nên ngoài phạm vi thì không có gợi ý.
 */
@Service
@Transactional(readOnly = true)
public class IntakeLookups {

    public record SupplierHint(String name, String taxCode, FundingSource fundingSource, RefSummary acquisitionMethod,
            LocalDate lastDate, String contact) {
    }

    public record DuplicateDocument(Long intakeId, String code, VoucherStatus status, LocalDate intakeDate, Integer docNo) {
    }

    public record CatalogHistory(Long catalogId, BigDecimal unitPrice, String model, String manufacturer,
            Integer warrantyMonths, String intakeCode, LocalDate intakeDate) {
    }

    private static final List<VoucherStatus> LIVE = List.of(VoucherStatus.DRAFT, VoucherStatus.PENDING,
            VoucherStatus.APPROVED, VoucherStatus.COMPLETED);

    private final EntityManager entityManager;
    private final SchoolService schools;
    private final RowLevelPrincipalResolver principals;

    public IntakeLookups(EntityManager entityManager, SchoolService schools, RowLevelPrincipalResolver principals) {
        this.entityManager = entityManager;
        this.schools = schools;
        this.principals = principals;
    }

    /** Nhà cung cấp trường đã mua, gần nhất trước, tối đa 20. {@code q} tìm theo tên, mã số thuế hoặc liên hệ. */
    public List<SupplierHint> suppliers(Long schoolId, String q) {
        Long school = school(schoolId);
        String like = ListParams.contains(q == null ? "" : ListParams.fold(q.trim()));
        List<EquipmentIntakeDocument> rows = entityManager.createQuery("""
                        select d from EquipmentIntakeDocument d join fetch d.intake i
                        where i.school.id = :school and d.supplier is not null and i.status in :live
                          and (cast(function('translate', lower(d.supplier), :accented, :plain) as String) like :like
                               or coalesce(d.taxCode, '') like :like
                               or cast(function('translate', lower(coalesce(d.contact, '')), :accented, :plain) as String)
                                  like :like)
                        order by i.intakeDate desc, i.id desc""", EquipmentIntakeDocument.class)
                .setParameter("school", school)
                .setParameter("live", LIVE)
                .setParameter("like", like)
                .setParameter("accented", ListParams.VN_ACCENTED)
                .setParameter("plain", ListParams.VN_PLAIN)
                .setMaxResults(200)
                .getResultList();
        Map<String, SupplierHint> out = new LinkedHashMap<>();
        for (EquipmentIntakeDocument d : rows) {
            String key = d.getTaxCode() != null ? d.getTaxCode() : d.getSupplier().trim().toLowerCase(Locale.ROOT);
            out.putIfAbsent(key, new SupplierHint(d.getSupplier(), d.getTaxCode(), d.getFundingSource(),
                    RefSummary.of(d.getAcquisitionMethod()), d.getIntake().getIntakeDate(), d.getContact()));
            if (out.size() >= 20) {
                break;
            }
        }
        return new ArrayList<>(out.values());
    }

    /** Phiếu khác có cùng số hoá đơn của cùng nhà cung cấp, so theo mã số thuế, không có thì theo tên. */
    public List<DuplicateDocument> duplicates(Long schoolId, String documentNo, String taxCode, String supplier, Long excludeId) {
        Long school = school(schoolId);
        String no = documentNo == null ? "" : documentNo.trim().toLowerCase(Locale.ROOT);
        if (no.isEmpty()) {
            return List.of();
        }
        String tax = taxCode == null ? "" : taxCode.trim();
        String name = supplier == null ? "" : supplier.trim().toLowerCase(Locale.ROOT);
        if (tax.isEmpty() && name.isEmpty()) {
            return List.of();
        }
        List<EquipmentIntakeDocument> rows = entityManager.createQuery("""
                        select d from EquipmentIntakeDocument d join fetch d.intake i
                        where i.school.id = :school and lower(trim(d.documentNo)) = :no and i.status in :live
                        order by i.intakeDate desc""", EquipmentIntakeDocument.class)
                .setParameter("school", school)
                .setParameter("no", no)
                .setParameter("live", LIVE)
                .getResultList();
        List<DuplicateDocument> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (EquipmentIntakeDocument d : rows) {
            Long intakeId = d.getIntake().getId();
            if (intakeId.equals(excludeId) || !seen.add(intakeId)) {
                continue;
            }
            boolean sameSupplier = (!tax.isEmpty() && tax.equals(d.getTaxCode()))
                    || (!name.isEmpty() && d.getSupplier() != null && name.equals(d.getSupplier().trim().toLowerCase(Locale.ROOT)));
            if (sameSupplier) {
                out.add(new DuplicateDocument(intakeId, d.getIntake().getCode(), d.getIntake().getStatus(),
                        d.getIntake().getIntakeDate(), d.getDocNo()));
            }
        }
        return out;
    }

    /** Lần ghi tăng đã duyệt gần nhất của từng thiết bị ở trường. */
    public List<CatalogHistory> history(Long schoolId, List<Long> catalogIds) {
        Long school = school(schoolId);
        if (catalogIds == null || catalogIds.isEmpty()) {
            return List.of();
        }
        List<EquipmentIntakeLine> rows = entityManager.createQuery("""
                        select l from EquipmentIntakeLine l join fetch l.intake i
                        where i.school.id = :school and l.catalog.id in :ids and i.status in :done
                          and l.receivedQuantity > 0
                        order by i.intakeDate desc, i.id desc, l.lineNo asc""", EquipmentIntakeLine.class)
                .setParameter("school", school)
                .setParameter("ids", catalogIds.stream().limit(200).toList())
                .setParameter("done", List.of(VoucherStatus.APPROVED, VoucherStatus.COMPLETED))
                .setMaxResults(1000)
                .getResultList();
        Map<Long, CatalogHistory> out = new LinkedHashMap<>();
        for (EquipmentIntakeLine l : rows) {
            out.putIfAbsent(l.getCatalog().getId(), new CatalogHistory(l.getCatalog().getId(), l.getUnitPrice(),
                    l.modelOf(0), l.manufacturerOf(0), l.warrantyMonthsOf(0), l.getIntake().getCode(),
                    l.getIntake().getIntakeDate()));
        }
        return new ArrayList<>(out.values());
    }

    /** Trường cần hỏi, không gửi thì lấy trường của tài khoản. */
    private Long school(Long schoolId) {
        if (schoolId != null) {
            return schools.get(schoolId).getId();
        }
        Long own = principals.current().map(RowLevelPrincipal::schoolId).orElse(null);
        if (own == null) {
            throw new FieldValidationException("schoolId", "Vui lòng chọn trường");
        }
        return own;
    }
}
