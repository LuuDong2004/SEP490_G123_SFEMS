package com.g123.sfems.module.catalog.norm;

import com.g123.sfems.domain.catalog.standard.EquipmentNorm;
import com.g123.sfems.module.catalog.base.CatalogController;
import com.g123.sfems.module.catalog.norm.EquipmentNormService.SubjectGroup;
import com.g123.sfems.module.catalog.norm.EquipmentNormService.TopicOption;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.PathVariable;
import com.g123.sfems.module.system.datachange.DataChangeResponse;
import com.g123.sfems.module.system.datachange.DataChangeService;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import org.springframework.http.HttpStatus;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** API danh mục thiết bị tối thiểu {@code /api/equipment_norms}. */
@RestController
@RequestMapping("/api/equipment_norms")
public class EquipmentNormController extends CatalogController<
        EquipmentNorm, EquipmentNormRequest, EquipmentNormPatchRequest> {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final long MAX_UPLOAD = 10L * 1024 * 1024;

    private final EquipmentNormService norms;
    private final EquipmentNormExcel excel;
    private final EquipmentNormDocumentImport documents;
    private final DataChangeService dataChanges;

    public EquipmentNormController(EquipmentNormService service, RowLevelSecurity rowLevel, EquipmentNormExcel excel,
            EquipmentNormDocumentImport documents, DataChangeService dataChanges) {
        super(service, rowLevel);
        this.norms = service;
        this.excel = excel;
        this.documents = documents;
        this.dataChanges = dataChanges;
    }

    /** Xuất Excel theo mẫu phụ lục mọi dòng khớp bộ lọc của danh sách, không phân trang. */
    @GetMapping("/export.xlsx")
    @PreAuthorize("hasAuthority(#root.this.authority('read'))")
    public ResponseEntity<byte[]> export(@RequestParam MultiValueMap<String, String> query,
            @RequestParam("standard.id") Long standardId) {
        EquipmentNormExcel.Export file = excel.export(new ListParams(query), standardId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename(), StandardCharsets.UTF_8).build()
                                .toString())
                .contentType(XLSX)
                .body(file.body());
    }

    /** Nhập tệp Excel vào một bộ, có dòng lỗi thì không ghi dòng nào. Trả {@code {"created": n}}. */
    @PostMapping("/import")
    @PreAuthorize("hasAuthority(#root.this.authority('write'))")
    public Map<String, Integer> importFile(@RequestParam("file") MultipartFile file,
            @RequestParam("standardId") Long standardId) {
        if (file.isEmpty()) {
            throw new FieldValidationException("file", "Vui lòng chọn tệp để nhập");
        }
        if (file.getSize() > MAX_UPLOAD) {
            throw new FieldValidationException("file", "Tệp tối đa 10 MB");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new FieldValidationException("file", "Không đọc được tệp tải lên");
        }
        return Map.of("created", excel.importFile(standardId, file.getOriginalFilename(), content));
    }

    /** Số dòng theo môn, cùng bộ lọc với danh sách. Màn danh mục vẽ đầu nhóm từ đây và chỉ tải dòng của môn đang mở. */
    @GetMapping("/groups")
    @PreAuthorize("hasAuthority(#root.this.authority('read'))")
    public List<SubjectGroup> groups(@RequestParam MultiValueMap<String, String> query) {
        return norms.groups(new ListParams(query));
    }

    /**
     * Đọc phụ lục thông tư từ tệp Word. {@code dryRun=true} chỉ so với bộ (Mới / Đổi / Không đổi / Bỏ), không ghi gì.
     * Ngược lại thì thay toàn bộ dòng của các môn có trong văn bản.
     */
    @PostMapping("/import-document")
    @PreAuthorize("hasAuthority(#root.this.authority('write'))")
    public EquipmentNormDocumentImport.Result importDocument(@RequestParam("file") MultipartFile file,
            @RequestParam("standardId") Long standardId,
            @RequestParam(value = "dryRun", defaultValue = "false") boolean dryRun) {
        if (file.isEmpty()) {
            throw new FieldValidationException("file", "Vui lòng chọn tệp để đọc");
        }
        if (file.getSize() > MAX_UPLOAD) {
            throw new FieldValidationException("file", "Tệp tối đa 10 MB");
        }
        try {
            return documents.run(standardId, file.getOriginalFilename(), file.getBytes(), dryRun);
        } catch (IOException e) {
            throw new FieldValidationException("file", "Không đọc được tệp tải lên");
        }
    }

    /**
     * Sửa nhiều dòng trong một transaction, trả {@code {"updated": n}}. Gộp một yêu cầu để màn Ma trận định mức lưu
     * cả trăm dòng mà không vấp giới hạn tần suất.
     */
    @PatchMapping("/batch")
    @PreAuthorize("hasAuthority(#root.this.authority('write'))")
    public Map<String, Integer> batch(@Valid @RequestBody EquipmentNormBatchRequest body) {
        return Map.of("updated", norms.updateAll(body.items()));
    }

    /** Xoá một dòng khỏi danh mục theo văn bản căn cứ. */
    @PostMapping("/{id}/remove")
    @PreAuthorize("hasAuthority(#root.this.authority('delete'))")
    public Object remove(@PathVariable Long id, @Valid @RequestBody RemoveRequest body) {
        return EquipmentNormResponse.from(norms.remove(id, body.legalDocument()), null);
    }

    /** Văn bản căn cứ của lần xoá. */
    public record RemoveRequest(IdRef legalDocument) {
    }

    /**
     * Ngừng áp dụng một dòng từ một năm học theo văn bản căn cứ, dùng cho dòng đã có trường dùng nên không xoá được.
     */
    @PostMapping("/{id}/stop")
    @PreAuthorize("hasAuthority(#root.this.authority('write'))")
    public Object stop(@PathVariable Long id, @Valid @RequestBody StopRequest body) {
        return EquipmentNormResponse.from(norms.stop(id, body.legalDocument(), body.schoolYear()), null);
    }

    /** Văn bản căn cứ và năm học bắt đầu ngừng. */
    public record StopRequest(@NotNull(message = "Vui lòng chọn văn bản căn cứ") IdRef legalDocument,
            @NotNull(message = "Vui lòng chọn năm học") IdRef schoolYear) {
    }

    /** Thiết bị của dòng đã được trường dùng chưa. Đã dùng thì màn hình ẩn nút Xoá, chỉ còn Ngừng áp dụng. */
    @GetMapping("/{id}/usage")
    @PreAuthorize("hasAuthority(#root.this.authority('read'))")
    public Map<String, Boolean> usage(@PathVariable Long id) {
        return Map.of("inUse", norms.inUse(id));
    }

    /**
     * Gợi ý điều chỉnh đọc từ ghi chú của phụ lục, {@code kind} trống là không nhận ra. Người dùng bấm "Dùng gợi ý" mới áp.
     */
    @GetMapping("/adjustment-suggestion")
    @PreAuthorize("hasAuthority(#root.this.authority('read'))")
    public NormAdjustments.Suggestion suggestion(@RequestParam(value = "note", required = false) String note) {
        return NormAdjustments.suggest(note);
    }

    /** Các nhóm "chọn trong nhóm" của một môn. */
    @GetMapping("/adjust-groups")
    @PreAuthorize("hasAuthority(#root.this.authority('read'))")
    public List<EquipmentNormService.AdjustGroup> adjustGroups(@RequestParam("standard.id") Long standardId,
            @RequestParam(value = "subject.id", required = false) Long subjectId) {
        return norms.adjustGroups(standardId, subjectId);
    }

    /** Nhật ký của một dòng (thêm / sửa từng trường / xoá), mới trước. */
    @GetMapping("/{id}/changes")
    @PreAuthorize("hasAuthority(#root.this.authority('read'))")
    public List<DataChangeResponse> changes(@PathVariable Long id) {
        return dataChanges.ofRecord("equipment_norms", id);
    }

    /** Các lựa chọn của ô lọc Chủ đề. */
    @GetMapping("/topics")
    @PreAuthorize("hasAuthority(#root.this.authority('read'))")
    public List<TopicOption> topics(@RequestParam("standard.id") Long standardId) {
        return norms.topics(standardId);
    }

    @Override
    protected String resource() {
        return "equipment_norms";
    }

    @Override
    protected Object respond(EquipmentNorm item, RowLevelSecurity rowLevel) {
        return EquipmentNormResponse.from(item, rowLevel);
    }

}
