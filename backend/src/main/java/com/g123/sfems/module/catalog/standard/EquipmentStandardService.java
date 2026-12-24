package com.g123.sfems.module.catalog.standard;

import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.domain.catalog.standard.EquipmentNorm;
import com.g123.sfems.domain.catalog.standard.EquipmentStandard;
import com.g123.sfems.domain.catalog.standard.EquipmentStandardDocument;
import com.g123.sfems.domain.catalog.standard.DocumentRole;
import com.g123.sfems.domain.catalog.standard.RevisionKind;
import com.g123.sfems.domain.catalog.standard.StandardStatus;
import com.g123.sfems.module.catalog.base.CatalogService;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.organization.school.service.CallerSchoolLevel;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.educationlevel.service.EducationLevelService;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bộ tiêu chuẩn thiết bị theo cấp học. Vòng đời: nháp, đang áp dụng, hết hiệu lực, mỗi cấp học có một bộ đang áp dụng.
 * Văn bản căn cứ đồng bộ theo id để các dòng định mức trỏ tới văn bản cũ không mất liên kết.
 */
@Service
public class EquipmentStandardService extends CatalogService<
        EquipmentStandard, EquipmentStandardRequest, EquipmentStandardPatchRequest> {

    @Override
    protected boolean codeLocked() {
        return true;
    }

    private final EducationLevelService educationLevels;
    private final SchoolYearService schoolYears;
    private final CallerSchoolLevel callerLevel;
    private final EquipmentCatalogService catalogs;
    private final StandardChanges changes;

    public EquipmentStandardService(
            EquipmentStandardRepository repository,
            RowLevelSecurity rowLevel,
            EducationLevelService educationLevels,
            SchoolYearService schoolYears,
            CallerSchoolLevel callerLevel,
            EquipmentCatalogService catalogs,
            StandardChanges changes) {
        super(repository, rowLevel, EquipmentStandard.class, EquipmentStandard::new,
                "Bộ tiêu chuẩn");
        this.catalogs = catalogs;
        this.changes = changes;
        this.educationLevels = educationLevels;
        this.schoolYears = schoolYears;
        this.callerLevel = callerLevel;
    }

    /**
     * Sửa bộ. Bộ đang áp dụng chỉ sửa được năm học áp dụng và ghi chú, bộ hết hiệu lực không sửa được.
     * Phải kiểm trước khi gọi {@code super.update} vì lớp nền sẽ gán giá trị mới.
     */
    @Override
    @Transactional
    public EquipmentStandard update(Long id, EquipmentStandardPatchRequest request) {
        EquipmentStandard current = get(id);
        if (current.getStatus() == StandardStatus.RETIRED) {
            throw new FieldValidationException("status", "Bộ đã hết hiệu lực — chỉ còn để xem lại, không sửa được.");
        }
        if (current.getStatus() == StandardStatus.ACTIVE) {
            requireUnchangedRoot(current, request);
        } else if (current.getPreviousStandard() != null) {
            requireRevisionDraftLocks(current, request);
        }
        // Văn bản của lần sửa là căn cứ của cả bản nháp nên không xoá được.
        Long revision = current.getRevisionDocumentId();
        if (revision != null && request.documents() != null
                && request.documents().stream().noneMatch(d -> revision.equals(d.id()))) {
            throw new FieldValidationException("documents",
                    "Văn bản của lần sửa này không xoá được — lập nhầm thì xoá bản nháp và lập lại.");
        }
        return super.update(id, request);
    }

    private static void requireUnchangedRoot(EquipmentStandard current, EquipmentStandardPatchRequest request) {
        String locked = " của bộ đang áp dụng không đổi được — cần đổi thì Lập bộ mới.";
        if (request.code() != null && !request.code().trim().equals(current.getCode())) {
            throw new FieldValidationException("code", "Mã" + locked);
        }
        if (request.name() != null && !sameText(request.name(), current.getName())) {
            throw new FieldValidationException("name", "Tên bộ" + locked);
        }
        if (request.standardVersion() != null && !sameText(request.standardVersion(), current.getStandardVersion())) {
            throw new FieldValidationException("standardVersion", "Phiên bản" + locked);
        }
        if (request.endSchoolYear() != null && !sameId(request.endSchoolYear(), current.getEndSchoolYear() == null
                ? null : current.getEndSchoolYear().getId())) {
            throw new FieldValidationException("endSchoolYear",
                    "Năm học kết thúc của bộ đang áp dụng tự đặt khi áp dụng bộ mới thay nó.");
        }
        if (request.educationLevel() != null && !sameId(request.educationLevel(), current.getEducationLevel() == null
                ? null : current.getEducationLevel().getId())) {
            throw new FieldValidationException("educationLevel", "Cấp học" + locked);
        }
        if (request.previousStandard() != null && !sameId(request.previousStandard(), current.getPreviousStandard() == null
                ? null : current.getPreviousStandard().getId())) {
            throw new FieldValidationException("previousStandard", "Bộ được thay thế" + locked);
        }
        if (request.documents() == null) {
            return;
        }
        Map<Long, EquipmentStandardDocument> existing = new HashMap<>();
        for (EquipmentStandardDocument doc : current.getDocuments()) {
            existing.put(doc.getId(), doc);
        }
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int i = 0; i < request.documents().size(); i++) {
            StandardDocumentInput input = request.documents().get(i);
            EquipmentStandardDocument doc = input.id() == null ? null : existing.get(input.id());
            if (doc == null) {
                throw new FieldValidationException("documents", "Không thêm văn bản vào bộ đang áp dụng — Lập bộ mới theo văn bản mới.");
            }
            seen.add(doc.getId());
            if (input.documentNo() == null || !input.documentNo().trim().equals(doc.getDocumentNo())) {
                throw new FieldValidationException("documents." + i + ".documentNo", "Số hiệu" + locked);
            }
            if (input.documentRole() != doc.getDocumentRole()) {
                throw new FieldValidationException("documents." + i + ".documentRole", "Vai trò" + locked);
            }
            String at = "documents." + i + ".";
            if (!sameText(input.documentName(), doc.getDocumentName())) {
                throw new FieldValidationException(at + "documentName", "Trích yếu" + locked);
            }
            if (!sameText(input.issuingAuthority(), doc.getIssuingAuthority())) {
                throw new FieldValidationException(at + "issuingAuthority", "Cơ quan ban hành" + locked);
            }
            if (!java.util.Objects.equals(input.issueDate(), doc.getIssueDate())) {
                throw new FieldValidationException(at + "issueDate", "Ngày ban hành" + locked);
            }
            if (!java.util.Objects.equals(input.effectiveDate(), doc.getEffectiveDate())) {
                throw new FieldValidationException(at + "effectiveDate", "Ngày hiệu lực" + locked);
            }
            if (!sameText(input.url(), doc.getUrl())) {
                throw new FieldValidationException(at + "url", "Đường dẫn" + locked);
            }
        }
        if (seen.size() != existing.size()) {
            throw new FieldValidationException("documents", "Không xoá văn bản của bộ đang áp dụng — Lập bộ mới theo văn bản mới.");
        }
    }

    /**
     * Bản nháp lập từ bộ trước: khoá mã, cấp học, phiên bản, bộ được thay, năm học kết thúc và các văn bản chép từ bộ cũ.
     * Còn sửa được tên, năm học bắt đầu, ghi chú, văn bản của lần sửa và văn bản hướng dẫn / tham khảo thêm vào.
     */
    private static void requireRevisionDraftLocks(EquipmentStandard current, EquipmentStandardPatchRequest request) {
        String locked = " do hệ thống đặt khi lập bộ — không sửa.";
        if (request.code() != null && !request.code().trim().equals(current.getCode())) {
            throw new FieldValidationException("code", "Mã bộ" + locked);
        }
        if (request.standardVersion() != null && !sameText(request.standardVersion(), current.getStandardVersion())) {
            throw new FieldValidationException("standardVersion", "Phiên bản" + locked);
        }
        if (request.educationLevel() != null && !sameId(request.educationLevel(), current.getEducationLevel() == null
                ? null : current.getEducationLevel().getId())) {
            throw new FieldValidationException("educationLevel", "Cấp học" + locked);
        }
        if (request.previousStandard() != null && !sameId(request.previousStandard(), current.getPreviousStandard().getId())) {
            throw new FieldValidationException("previousStandard", "Bộ được thay thế" + locked);
        }
        if (request.endSchoolYear() != null && request.endSchoolYear().id() != null) {
            throw new FieldValidationException("endSchoolYear", "Năm học kết thúc tự đặt khi có bộ mới thay bộ này.");
        }
        if (request.startSchoolYear() != null && !sameId(request.startSchoolYear(), current.getStartSchoolYear() == null
                ? null : current.getStartSchoolYear().getId())) {
            throw new FieldValidationException("startSchoolYear", "Năm học áp dụng tự ghi lúc bấm Áp dụng.");
        }
        if (request.name() != null && !sameText(request.name(), current.getName())) {
            throw new FieldValidationException("name", "Tên bộ" + locked);
        }
        if (request.documents() == null) {
            return;
        }
        // Văn bản chép từ bộ cũ là văn bản có số hiệu trùng một văn bản của bộ được thay.
        java.util.Set<String> previousNos = new java.util.HashSet<>();
        for (EquipmentStandardDocument d : current.getPreviousStandard().getDocuments()) {
            previousNos.add(d.getDocumentNo().trim().toLowerCase(java.util.Locale.ROOT));
        }
        Map<String, EquipmentStandardDocument> inherited = new HashMap<>();
        for (EquipmentStandardDocument d : current.getDocuments()) {
            String no = d.getDocumentNo().trim().toLowerCase(java.util.Locale.ROOT);
            if (previousNos.contains(no) && !d.getId().equals(current.getRevisionDocumentId())) {
                inherited.put(no, d);
            }
        }
        Long revision = current.getRevisionDocumentId();
        DocumentRole revisionRole = current.getDocuments().stream().filter(d -> d.getId().equals(revision))
                .map(EquipmentStandardDocument::getDocumentRole).findFirst().orElse(null);
        java.util.Set<String> kept = new java.util.HashSet<>();
        for (int i = 0; i < request.documents().size(); i++) {
            StandardDocumentInput input = request.documents().get(i);
            String at = "documents." + i + ".";
            String key = input.documentNo() == null ? "" : input.documentNo().trim().toLowerCase(java.util.Locale.ROOT);
            EquipmentStandardDocument old = inherited.get(key);
            if (old != null && (revision == null || !revision.equals(input.id()))) {
                kept.add(key);
                String fixed = " của văn bản chép từ bộ cũ không sửa được.";
                if (input.documentRole() != old.getDocumentRole()) {
                    throw new FieldValidationException(at + "documentRole", "Vai trò" + fixed);
                }
                if (!sameText(input.documentName(), old.getDocumentName())) {
                    throw new FieldValidationException(at + "documentName", "Trích yếu" + fixed);
                }
                if (!sameText(input.issuingAuthority(), old.getIssuingAuthority())) {
                    throw new FieldValidationException(at + "issuingAuthority", "Cơ quan ban hành" + fixed);
                }
                if (!java.util.Objects.equals(input.issueDate(), old.getIssueDate())
                        || !java.util.Objects.equals(input.effectiveDate(), old.getEffectiveDate())) {
                    throw new FieldValidationException(at + "issueDate", "Ngày" + fixed);
                }
                if (!sameText(input.url(), old.getUrl())) {
                    throw new FieldValidationException(at + "url", "Đường dẫn" + fixed);
                }
                continue;
            }
            if (revision != null && revision.equals(input.id())) {
                if (revisionRole != null && input.documentRole() != revisionRole) {
                    throw new FieldValidationException(at + "documentRole", "Vai trò của văn bản lần sửa không đổi được.");
                }
                continue;
            }
            if (input.documentRole() == DocumentRole.MAIN) {
                throw new FieldValidationException(at + "documentRole",
                        "Bộ chỉ có MỘT văn bản căn cứ chính — văn bản thêm vào chỉ là hướng dẫn hoặc tham khảo.");
            }
        }
        if (kept.size() != inherited.size()) {
            throw new FieldValidationException("documents", "Không xoá văn bản chép từ bộ cũ.");
        }
    }

    /** Hai chuỗi như nhau sau khi bỏ khoảng trắng hai đầu, trống và {@code null} là một. */
    private static boolean sameText(String a, String b) {
        String x = a == null || a.isBlank() ? null : a.trim();
        String y = b == null || b.isBlank() ? null : b.trim();
        return java.util.Objects.equals(x, y);
    }

    private static boolean sameId(IdRef ref, Long id) {
        return java.util.Objects.equals(ref.id(), id);
    }

    /**
     * Kiểm bộ và văn bản căn cứ khi thêm và sửa: bắt buộc cấp học, phiên bản, đúng một văn bản căn cứ chính.
     * Văn bản hợp nhất / tham khảo được để trống ngày hiệu lực. Số hiệu không trùng trong bộ.
     */
    private static void requireComplete(EquipmentStandard item, List<StandardDocumentInput> documents) {
        if (item.getEducationLevel() == null) {
            throw new FieldValidationException("educationLevel", "Vui lòng chọn cấp học");
        }
        if (item.getStandardVersion() == null || item.getStandardVersion().isBlank()) {
            throw new FieldValidationException("standardVersion", "Vui lòng nhập phiên bản");
        }
        if (documents == null) {
            return;
        }
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        java.util.Set<String> numbers = new java.util.HashSet<>();
        int main = 0;
        for (int i = 0; i < documents.size(); i++) {
            StandardDocumentInput d = documents.get(i);
            String at = "documents." + i + ".";
            if (d.documentRole() == null) {
                throw new FieldValidationException(at + "documentRole", "Vui lòng chọn vai trò");
            }
            if (d.documentRole() == DocumentRole.MAIN) {
                main++;
            }
            if (!numbers.add(d.documentNo().trim().toLowerCase(java.util.Locale.ROOT))) {
                throw new FieldValidationException(at + "documentNo", "Số hiệu trùng với văn bản khác trong bộ");
            }
            if (d.documentName() == null || d.documentName().isBlank()) {
                throw new FieldValidationException(at + "documentName", "Vui lòng nhập trích yếu");
            }
            if (d.issueDate() == null) {
                throw new FieldValidationException(at + "issueDate", "Vui lòng nhập ngày ban hành");
            }
            if (d.issueDate().isAfter(today)) {
                throw new FieldValidationException(at + "issueDate", "Ngày ban hành không được sau hôm nay");
            }
            if (d.effectiveDate() == null && d.documentRole() != DocumentRole.REFERENCE) {
                throw new FieldValidationException(at + "effectiveDate", "Vui lòng nhập ngày hiệu lực");
            }
            if (d.effectiveDate() != null && d.effectiveDate().isBefore(d.issueDate())) {
                throw new FieldValidationException(at + "effectiveDate", "Ngày hiệu lực không được trước ngày ban hành");
            }
        }
        if (main != 1) {
            throw new FieldValidationException("documents",
                    main == 0 ? "Bộ phải có một văn bản căn cứ chính" : "Bộ chỉ có MỘT văn bản căn cứ chính");
        }
    }

    /** Bộ tạo tay luôn là nháp, muốn dùng phải gọi {@link #apply}. */
    @Override
    protected void applyCreate(EquipmentStandard item, EquipmentStandardRequest request) {
        item.setStatus(StandardStatus.DRAFT);
        item.setStandardVersion(blankToNull(request.standardVersion()));
        if (present(request.educationLevel())) {
            item.setEducationLevel(educationLevels.get(request.educationLevel().id()));
        }
        if (present(request.startSchoolYear())) {
            item.setStartSchoolYear(schoolYears.get(request.startSchoolYear().id()));
        }
        if (present(request.endSchoolYear())) {
            item.setEndSchoolYear(schoolYears.get(request.endSchoolYear().id()));
        }
        if (present(request.previousStandard())) {
            item.setPreviousStandard(get(request.previousStandard().id()));
        }
        requireYearRange(item);
        requireComplete(item, request.documents());
        if (request.documents() != null) {
            syncDocuments(item, request.documents());
        }
    }

    @Override
    protected void applyUpdate(EquipmentStandard item, EquipmentStandardPatchRequest request) {
        if (request.standardVersion() != null) {
            item.setStandardVersion(blankToNull(request.standardVersion()));
        }
        // Không gửi là để nguyên, id null là xoá.
        if (request.educationLevel() != null) {
            item.setEducationLevel(request.educationLevel().id() == null
                    ? null : educationLevels.get(request.educationLevel().id()));
        }
        if (request.startSchoolYear() != null) {
            item.setStartSchoolYear(yearOf(request.startSchoolYear()));
        }
        if (request.endSchoolYear() != null) {
            item.setEndSchoolYear(yearOf(request.endSchoolYear()));
        }
        if (request.previousStandard() != null) {
            Long previousId = request.previousStandard().id();
            if (previousId != null && previousId.equals(item.getId())) {
                throw new FieldValidationException(
                        "previousStandard", "Bộ tiêu chuẩn không thể thay thế chính nó");
            }
            item.setPreviousStandard(previousId == null ? null : get(previousId));
        }
        requireYearRange(item);
        requireComplete(item, request.documents());
        if (request.documents() != null) {
            syncDocuments(item, request.documents());
        }
        // Phiên bản của bản nháp đi theo số hiệu các văn bản nên sửa số hiệu thì đổi theo.
        if (item.getStatus() == StandardStatus.DRAFT && item.getPreviousStandard() != null && request.documents() != null) {
            item.setStandardVersion(versionOf(item.getDocuments()));
        }
        // Cờ hoạt động do trạng thái quyết định, bỏ qua giá trị form gửi.
        item.setActive(item.getStatus() == StandardStatus.ACTIVE);
    }

    /** Bộ đã áp dụng là căn cứ của dữ liệu đã có nên không xoá được. Xoá bộ nháp thì xoá luôn các dòng của nó. */
    @Override
    protected void beforeDelete(EquipmentStandard item) {
        if (item.getStatus() != StandardStatus.DRAFT) {
            throw new FieldValidationException("status",
                    "Bộ đã áp dụng không xoá được — đó là căn cứ của dữ liệu đã có. Chỉ bộ nháp xoá được.");
        }
        entityManager().createQuery("DELETE FROM EquipmentNorm n WHERE n.standard = :s")
                .setParameter("s", item).executeUpdate();
    }

    /**
     * Lập bản nháp cho nhiều bộ theo cùng một văn bản, trong một transaction. Bộ nào không đang áp dụng hoặc đã có bản nháp
     * thì từ chối tất cả.
     */
    @Transactional
    public List<EquipmentStandard> reviseMany(List<Long> ids, StandardReviseRequest request) {
        List<Long> distinct = ids == null ? List.of() : ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            throw new FieldValidationException("standardIds", "Vui lòng chọn thông tư cần điều chỉnh");
        }
        List<String> busy = new ArrayList<>();
        for (Long id : distinct) {
            EquipmentStandard source = get(id);
            if (source.getStatus() != StandardStatus.ACTIVE) {
                throw new FieldValidationException("standardIds", "Chỉ điều chỉnh được bộ đang áp dụng.");
            }
            boolean hasDraft = !entityManager().createQuery(
                    "SELECT s.id FROM EquipmentStandard s WHERE s.previousStandard = :p AND s.status = :d", Long.class)
                    .setParameter("p", source).setParameter("d", StandardStatus.DRAFT).getResultList().isEmpty();
            if (hasDraft) {
                busy.add(source.getEducationLevel() == null ? source.getCode() : source.getEducationLevel().getName());
            }
        }
        if (!busy.isEmpty()) {
            throw new FieldValidationException("standardIds", String.join(", ", busy)
                    + " đang có bản nháp chưa áp dụng — áp dụng hoặc xoá bản nháp đó trước.");
        }
        List<EquipmentStandard> drafts = new ArrayList<>();
        for (Long id : distinct) {
            drafts.add(revise(id, request));
        }
        return drafts;
    }

    /**
     * Chép bộ đang áp dụng {@code id} (văn bản căn cứ và các dòng còn áp dụng) thành bộ nháp, {@code previousStandard} trỏ
     * về bộ cũ. Bộ cũ giữ nguyên cho tới khi {@link #apply} bản nháp.
     * Lần sửa phải có văn bản căn cứ, đính chính ({@code CORRECTION}) phải có thêm lý do.
     */
    @Transactional
    public EquipmentStandard revise(Long id, StandardReviseRequest request) {
        RevisionKind kind = request.kind();
        if (kind == null) {
            throw new FieldValidationException("kind", "Vui lòng chọn sửa đổi, bổ sung hay đính chính");
        }
        StandardReviseRequest.Document doc = request.document();
        boolean hasDoc = doc != null && doc.documentNo() != null && !doc.documentNo().isBlank();
        String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().trim();
        if (kind == RevisionKind.CORRECTION && reason == null) {
            throw new FieldValidationException("reason", "Vui lòng nhập lý do đính chính");
        }
        // Đính chính cũng phải có văn bản, chỉ không bắt trích yếu và ngày hiệu lực.
        requireRevisionDocument(doc, kind == RevisionKind.AMENDMENT);
        String standardVersion = request.standardVersion();
        EquipmentStandard source = get(id);
        if (source.getStatus() == StandardStatus.DRAFT) {
            throw new FieldValidationException("status", "Đây đã là bộ nháp — sửa thẳng trên bộ này.");
        }
        if (source.getStatus() == StandardStatus.RETIRED) {
            throw new FieldValidationException("status", "Bộ đã hết hiệu lực — lập bộ mới từ bộ đang áp dụng.");
        }
        boolean hasDraft = !entityManager().createQuery(
                "SELECT s.id FROM EquipmentStandard s WHERE s.previousStandard = :p AND s.status = :d", Long.class)
                .setParameter("p", source).setParameter("d", StandardStatus.DRAFT)
                .getResultList().isEmpty();
        if (hasDraft) {
            throw new FieldValidationException("status", "Bộ này đã có một bản nháp đang soạn — mở bản nháp đó.");
        }

        EquipmentStandard draft = new EquipmentStandard();
        draft.setCode(nextRevisionCode(source.getCode()));
        draft.setName(source.getName());
        draft.setSortOrder(source.getSortOrder());
        draft.setNote(source.getNote());
        draft.setEducationLevel(source.getEducationLevel());
        draft.setPreviousStandard(source);
        draft.setStatus(StandardStatus.DRAFT);
        int order = 1;
        for (EquipmentStandardDocument d : source.getDocuments()) {
            EquipmentStandardDocument copy = new EquipmentStandardDocument(draft);
            copy.setDocumentRole(d.getDocumentRole());
            copy.setDocumentNo(d.getDocumentNo());
            copy.setDocumentName(d.getDocumentName());
            copy.setIssuingAuthority(d.getIssuingAuthority());
            copy.setIssueDate(d.getIssueDate());
            copy.setEffectiveDate(d.getEffectiveDate());
            copy.setUrl(d.getUrl());
            copy.setSortOrder(order++);
            draft.getDocuments().add(copy);
        }
        EquipmentStandardDocument revision = null;
        if (hasDoc) {
            String no = doc.documentNo().trim();
            if (source.getDocuments().stream().anyMatch(d -> no.equalsIgnoreCase(d.getDocumentNo()))) {
                throw new FieldValidationException("document.documentNo", "Văn bản này đã có trong căn cứ của bộ");
            }
            revision = new EquipmentStandardDocument(draft);
            revision.setDocumentRole(kind == RevisionKind.AMENDMENT ? DocumentRole.AMENDMENT : DocumentRole.CORRECTION);
            revision.setDocumentNo(no);
            revision.setDocumentName(doc.documentName() == null ? null : doc.documentName().trim());
            revision.setIssuingAuthority(doc.issuingAuthority() == null || doc.issuingAuthority().isBlank()
                    ? "Bộ Giáo dục và Đào tạo" : doc.issuingAuthority().trim());
            revision.setIssueDate(doc.issueDate());
            revision.setEffectiveDate(doc.effectiveDate());
            revision.setUrl(doc.url() == null || doc.url().isBlank() ? null : doc.url().trim());
            revision.setSortOrder(order++);
            draft.getDocuments().add(revision);
        }
        // Chưa đặt năm học áp dụng ở đây, apply() lấy theo ngày áp dụng.
        draft.setRevisionKind(kind);
        draft.setRevisionNote(reason);
        draft.setStandardVersion(standardVersion == null || standardVersion.isBlank()
                ? versionOf(draft.getDocuments()) : standardVersion.trim());
        entityManager().persist(draft);
        entityManager().flush();
        if (revision != null) {
            draft.setRevisionDocumentId(revision.getId());
        }

        // Chép các dòng thiết bị, giữ nguyên mã vì mã chỉ duy nhất trong một bộ.
        // Văn bản nguồn và văn bản ngừng của dòng trỏ sang bản chép có cùng số hiệu.
        // Dòng đã ngừng từ một năm học sau thì giữ ngày ngừng, nếu không bộ mới sẽ cho áp dụng lại.
        entityManager().createNativeQuery("""
                INSERT INTO equipment_norms (code, name, sort_order, active, note, standard_id, equipment_type_id,
                    subject_id, grade_id, room_type_id, min_quantity, unit_id, norm_basis, source_document_id,
                    created_at, catalog_id, basis_size, quantity_text, unit_text, grade_levels, item_no,
                    section_name, topic, purpose, description, for_teacher, for_student, optional, effective_from,
                    effective_to, end_document_id, adjust_kind, adjust_quantity, adjust_basis, adjust_basis_size,
                    adjust_condition, adjust_substitute_catalog_id, adjust_substitute_text, adjust_substitute_required,
                    adjust_group, adjust_group_pick, adjust_basis_text)
                SELECT n.code, n.name, n.sort_order, n.active, n.note, :draft, n.equipment_type_id,
                    n.subject_id, n.grade_id, n.room_type_id, n.min_quantity, n.unit_id, n.norm_basis,
                    (SELECT nd.id FROM equipment_standard_documents od
                     JOIN equipment_standard_documents nd ON nd.standard_id = :draft AND nd.document_no = od.document_no
                     WHERE od.id = n.source_document_id LIMIT 1),
                    now(), n.catalog_id, n.basis_size, n.quantity_text, n.unit_text, n.grade_levels, n.item_no,
                    n.section_name, n.topic, n.purpose, n.description, n.for_teacher, n.for_student, n.optional,
                    n.effective_from, n.effective_to,
                    (SELECT nd.id FROM equipment_standard_documents od
                     JOIN equipment_standard_documents nd ON nd.standard_id = :draft AND nd.document_no = od.document_no
                     WHERE od.id = n.end_document_id LIMIT 1),
                    n.adjust_kind, n.adjust_quantity, n.adjust_basis, n.adjust_basis_size, n.adjust_condition,
                    n.adjust_substitute_catalog_id, n.adjust_substitute_text, n.adjust_substitute_required,
                    n.adjust_group, n.adjust_group_pick, n.adjust_basis_text
                FROM equipment_norms n WHERE n.standard_id = :source
                  AND (n.effective_to IS NULL OR n.effective_to > CURRENT_DATE)""")
                .setParameter("draft", draft.getId())
                .setParameter("source", source.getId())
                .executeUpdate();
        // Danh sách thiết bị dùng chung nằm ở bảng nối, ghép dòng cũ với dòng mới theo mã và ngày bắt đầu.
        entityManager().createNativeQuery("""
                INSERT INTO equipment_norm_adjust_shared (norm_id, catalog_id)
                SELECT c.id, sh.catalog_id
                FROM equipment_norm_adjust_shared sh
                JOIN equipment_norms n ON n.id = sh.norm_id AND n.standard_id = :source
                JOIN equipment_norms c ON c.standard_id = :draft AND c.code = n.code
                  AND c.effective_from = n.effective_from""")
                .setParameter("draft", draft.getId())
                .setParameter("source", source.getId())
                .executeUpdate();
        return draft;
    }

    /**
     * Các dòng phụ lục khác bộ trước. Bộ đã áp dụng đọc danh sách ghi lúc áp dụng, không có thì so lại. Bộ nháp so ngay.
     * Bộ không có bộ trước thì trả rỗng.
     */
    @Transactional(readOnly = true)
    public List<StandardChange> changes(Long id) {
        EquipmentStandard standard = get(id);
        if (standard.getStatus() != StandardStatus.DRAFT) {
            List<StandardChange> recorded = changes.recorded(standard.getId());
            if (recorded != null) {
                return recorded;
            }
        }
        if (standard.getPreviousStandard() == null) {
            return List.of();
        }
        return changes.compare(standard.getId(), standard.getPreviousStandard().getId()).changes();
    }

    /**
     * Áp dụng bộ nháp: bộ đang áp dụng cùng cấp học chuyển hết hiệu lực, cờ thuộc danh mục tối thiểu của thiết bị tính lại.
     * Bản nháp lập từ bộ trước phải có căn cứ và phải khác bộ trước. Dòng thêm / đổi do sửa đổi, bổ sung được gắn văn bản
     * sửa đổi làm căn cứ, đính chính thì giữ căn cứ cũ.
     */
    @Transactional
    public EquipmentStandard apply(Long id) {
        EquipmentStandard draft = get(id);
        if (draft.getStatus() != StandardStatus.DRAFT) {
            throw new FieldValidationException("status", "Chỉ bộ nháp mới áp dụng được.");
        }
        if (draft.getDocuments().isEmpty()) {
            throw new FieldValidationException("documents", "Bộ chưa có văn bản căn cứ — khai văn bản trước khi áp dụng.");
        }
        Long norms = entityManager().createQuery(
                "SELECT count(n) FROM EquipmentNorm n WHERE n.standard = :s", Long.class)
                .setParameter("s", draft).getSingleResult();
        if (norms == 0) {
            throw new FieldValidationException("status", "Bộ chưa có thiết bị nào.");
        }
        // Văn bản chưa có hiệu lực thì chưa áp dụng được. Đính chính không ghi ngày hiệu lực thì lấy ngày ban hành.
        EquipmentStandardDocument basis = revisionDocument(draft);
        LocalDate inForce = basis == null ? null
                : basis.getEffectiveDate() != null ? basis.getEffectiveDate() : basis.getIssueDate();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        if (inForce != null && inForce.isAfter(today)) {
            throw new FieldValidationException("status", "Văn bản " + basis.getDocumentNo() + " có hiệu lực từ "
                    + inForce.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " — chưa áp dụng được.");
        }
        // Dùng chung một mốc cho lúc bộ mới áp dụng và bộ cũ hết hiệu lực.
        java.time.Instant confirmedAt = java.time.Instant.now();
        // Năm học áp dụng là năm chứa ngày áp dụng. Bộ tạo tay đã khai năm học thì giữ.
        if (draft.getPreviousStandard() != null || draft.getStartSchoolYear() == null) {
            draft.setStartSchoolYear(schoolYearFrom(today));
        }
        StandardChanges.Diff diff = null;
        if (draft.getPreviousStandard() != null) {
            if (draft.getRevisionKind() == null) {
                throw new FieldValidationException("revisionKind",
                        "Bản nháp chưa khai căn cứ của lần sửa (sửa đổi, bổ sung hay đính chính) — xoá bản nháp và lập lại.");
            }
            if (draft.getRevisionKind() == RevisionKind.AMENDMENT && revisionDocument(draft) == null) {
                throw new FieldValidationException("documents",
                        "Văn bản sửa đổi của lần này không còn trong căn cứ của bộ — xoá bản nháp và lập lại.");
            }
            entityManager().flush();
            diff = changes.compare(draft.getId(), draft.getPreviousStandard().getId());
            if (diff.changes().isEmpty()) {
                throw new FieldValidationException("status", "Bản nháp chưa khác bộ đang áp dụng — chưa có gì để áp dụng.");
            }
        }
        for (EquipmentStandard current : entityManager().createQuery(
                "SELECT s FROM EquipmentStandard s WHERE s.educationLevel = :lv AND s.status = :a", EquipmentStandard.class)
                .setParameter("lv", draft.getEducationLevel()).setParameter("a", StandardStatus.ACTIVE)
                .getResultList()) {
            current.setStatus(StandardStatus.RETIRED);
            current.setRetiredAt(confirmedAt);
            // Năm kết thúc của bộ cũ là năm học liền trước năm bộ mới bắt đầu, đã khai tay thì giữ.
            // Năm đó sớm hơn năm bắt đầu của bộ cũ thì để trống để không ghi khoảng ngược.
            if (current.getEndSchoolYear() == null && draft.getStartSchoolYear() != null) {
                SchoolYear started = current.getStartSchoolYear();
                entityManager().createQuery(
                        "SELECT y FROM SchoolYear y WHERE y.startDate < :d ORDER BY y.startDate DESC", SchoolYear.class)
                        .setParameter("d", draft.getStartSchoolYear().getStartDate()).setMaxResults(1)
                        .getResultStream().findFirst()
                        .filter(y -> started == null || !y.getStartDate().isBefore(started.getStartDate()))
                        .ifPresent(current::setEndSchoolYear);
            }
        }
        // Flush trước vì unique index chỉ cho mỗi cấp học một bộ đang áp dụng.
        entityManager().flush();
        draft.setStatus(StandardStatus.ACTIVE);
        draft.setAppliedAt(confirmedAt);
        entityManager().flush();
        // Dòng chưa gắn thiết bị (thêm tay hoặc nhập Excel) thì gắn hoặc tạo thiết bị chuẩn lúc áp dụng.
        String legalBasis = draft.getDocuments().stream().map(EquipmentStandardDocument::getDocumentNo)
                .filter(no -> no != null && !no.isBlank()).collect(Collectors.joining(", "));
        for (EquipmentNorm norm : entityManager().createQuery(
                "SELECT n FROM EquipmentNorm n WHERE n.standard = :s AND n.catalog IS NULL ORDER BY n.id", EquipmentNorm.class)
                .setParameter("s", draft).getResultList()) {
            norm.setCatalog(catalogs.ensureForStandard(draft.getEducationLevel(), norm.getSubject(), norm.getName(),
                    norm.getEquipmentType(), norm.getUnit(), norm.getDescription(), norm.isForTeacher(), norm.isForStudent(),
                    legalBasis));
        }
        entityManager().flush();
        entityManager().createNativeQuery("""
                UPDATE equipment_catalogs c SET minimum_required = EXISTS (
                    SELECT 1 FROM equipment_norms n JOIN equipment_standards s ON s.id = n.standard_id
                    WHERE n.catalog_id = c.id AND n.active AND s.status = 'ACTIVE'
                      AND (n.effective_to IS NULL OR n.effective_to > CURRENT_DATE))
                WHERE c.owner_school_id IS NULL""").executeUpdate();
        if (diff != null) {
            EquipmentStandardDocument revision = revisionDocument(draft);
            if (draft.getRevisionKind() == RevisionKind.AMENDMENT && revision != null) {
                changes.tagSource(diff.touchedNormIds(), revision.getId());
            }
            changes.record(draft.getId(), diff.changes());
        }
        return draft;
    }


    /** Rút gọn số hiệu thông tư: "37/2021/TT-BGDĐT" thành "37/2021". Số không theo khuôn này giữ nguyên. */
    private static final Pattern CIRCULAR_NO = Pattern.compile("^(\\d+/\\d{4})(?:/.*)?$");

    /**
     * Phiên bản của bộ là chuỗi số thông tư: căn cứ chính, các văn bản sửa đổi, đính chính (thêm "ĐC"), ví dụ
     * "TT 37/2021 + 26/2023 + 16/2026". Bỏ văn bản hướng dẫn / tham khảo, cắt còn 50 ký tự theo cột.
     */
    static String versionOf(Collection<EquipmentStandardDocument> docs) {
        String chain = docs.stream()
                .filter(d -> d.getDocumentRole() == DocumentRole.MAIN || d.getDocumentRole() == DocumentRole.AMENDMENT
                        || d.getDocumentRole() == DocumentRole.CORRECTION)
                .sorted(Comparator.comparing(EquipmentStandardDocument::getSortOrder,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(d -> {
                    String no = d.getDocumentNo().trim();
                    Matcher m = CIRCULAR_NO.matcher(no);
                    String shortNo = m.matches() ? m.group(1) : no;
                    return d.getDocumentRole() == DocumentRole.CORRECTION ? "ĐC " + shortNo : shortNo;
                })
                .collect(Collectors.joining(" + "));
        if (chain.isEmpty()) {
            return null;
        }
        String label = "TT " + chain;
        return label.length() <= 50 ? label : label.substring(0, 50);
    }

    /** Văn bản của lần sửa, nếu còn trong căn cứ của bộ. */
    private static EquipmentStandardDocument revisionDocument(EquipmentStandard item) {
        Long id = item.getRevisionDocumentId();
        return id == null ? null : item.getDocuments().stream().filter(d -> id.equals(d.getId())).findFirst().orElse(null);
    }

    /**
     * Kiểm văn bản của lần sửa: luôn cần số hiệu và ngày ban hành, sửa đổi, bổ sung cần thêm trích yếu và ngày hiệu lực.
     */
    private static void requireRevisionDocument(StandardReviseRequest.Document doc, boolean amendment) {
        if (doc == null || doc.documentNo() == null || doc.documentNo().isBlank()) {
            throw new FieldValidationException("document.documentNo", "Vui lòng nhập số hiệu văn bản");
        }
        if (amendment && (doc.documentName() == null || doc.documentName().isBlank())) {
            throw new FieldValidationException("document.documentName", "Vui lòng nhập trích yếu");
        }
        if (doc.issueDate() == null) {
            throw new FieldValidationException("document.issueDate", "Vui lòng nhập ngày ban hành");
        }
        if (doc.issueDate().isAfter(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")))) {
            throw new FieldValidationException("document.issueDate", "Ngày ban hành không được sau hôm nay");
        }
        if (amendment && doc.effectiveDate() == null) {
            throw new FieldValidationException("document.effectiveDate", "Vui lòng nhập ngày hiệu lực");
        }
        if (doc.effectiveDate() != null && doc.effectiveDate().isBefore(doc.issueDate())) {
            throw new FieldValidationException("document.effectiveDate", "Không được trước ngày ban hành");
        }
    }

    /** Năm học chứa ngày {@code date}. Ngày rơi vào kỳ nghỉ hè thì lấy năm học kế tiếp, không có thì {@code null}. */
    private SchoolYear schoolYearFrom(LocalDate date) {
        if (date == null) {
            return null;
        }
        return entityManager().createQuery(
                "SELECT y FROM SchoolYear y WHERE y.endDate >= :d ORDER BY y.startDate ASC", SchoolYear.class)
                .setParameter("d", date).setMaxResults(1).getResultStream().findFirst().orElse(null);
    }

    /** Mã của bản nháp: {@code STD-TH} thành {@code STD-TH-2}, lấy số nhỏ nhất còn trống. */
    private String nextRevisionCode(String code) {
        String base = code.replaceFirst("-\\d+$", "");
        for (int n = 2; ; n++) {
            String candidate = base + "-" + n;
            Long taken = entityManager().createQuery(
                    "SELECT count(s) FROM EquipmentStandard s WHERE lower(s.code) = lower(:c)", Long.class)
                    .setParameter("c", candidate).getSingleResult();
            if (taken == 0) {
                return candidate;
            }
        }
    }

    @Override
    protected Specification<EquipmentStandard> extraFilters(ListParams params) {
        Specification<EquipmentStandard> byParam = CatalogSpecifications.referenceFilter(params, "educationLevel");
        // Tài khoản trường chỉ thấy bộ tiêu chuẩn của cấp học trường mình.
        Long levelId = callerLevel.educationLevelId();
        if (levelId == null) {
            return byParam;
        }
        return byParam.and((root, q, cb) -> cb.equal(root.get("educationLevel").get("id"), levelId));
    }

    private SchoolYear yearOf(IdRef ref) {
        return ref.id() == null ? null : schoolYears.get(ref.id());
    }

    private static boolean present(IdRef ref) {
        return ref != null && ref.id() != null;
    }

    private static void requireYearRange(EquipmentStandard item) {
        SchoolYear start = item.getStartSchoolYear();
        SchoolYear end = item.getEndSchoolYear();
        if (start != null && end != null && end.getStartDate().isBefore(start.getStartDate())) {
            throw new FieldValidationException(
                    "endSchoolYear", "Năm học kết thúc phải từ năm học bắt đầu trở đi");
        }
    }

    private void syncDocuments(EquipmentStandard item, List<StandardDocumentInput> inputs) {
        Map<Long, EquipmentStandardDocument> existing = new HashMap<>();
        for (EquipmentStandardDocument doc : item.getDocuments()) {
            existing.put(doc.getId(), doc);
        }

        List<EquipmentStandardDocument> keep = new ArrayList<>();
        int order = 1;
        for (StandardDocumentInput input : inputs) {
            EquipmentStandardDocument doc = input.id() == null ? null : existing.get(input.id());
            if (doc == null) {
                doc = new EquipmentStandardDocument(item);
                item.getDocuments().add(doc);
            }
            doc.setDocumentRole(input.documentRole());
            doc.setDocumentNo(input.documentNo().trim());
            doc.setDocumentName(blankToNull(input.documentName()));
            doc.setIssuingAuthority(blankToNull(input.issuingAuthority()));
            doc.setIssueDate(input.issueDate());
            doc.setEffectiveDate(input.effectiveDate());
            doc.setUrl(blankToNull(input.url()));
            doc.setSortOrder(order++);
            keep.add(doc);
        }
        // Phải sửa trên chính tập Hibernate đang theo dõi, không gán tập mới.
        item.getDocuments().retainAll(keep);
    }
}
