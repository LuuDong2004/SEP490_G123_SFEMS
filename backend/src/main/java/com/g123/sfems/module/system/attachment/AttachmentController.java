package com.g123.sfems.module.system.attachment;

import com.g123.sfems.domain.system.attachment.Attachment;
import com.g123.sfems.shared.data.RecordAccessRegistry;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.storage.ObjectStorage;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.FileSignature;
import com.g123.sfems.shared.validation.TextNormalizer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * API tệp đính kèm {@code /api/attachments} của phiếu, thiết bị và các bản ghi khác.
 *
 * <p>Không có mã quyền riêng. Xem tệp cần quyền xem bản ghi gốc, thêm hoặc xoá tệp cần quyền sửa bản ghi gốc, kiểm qua
 * {@link RecordAccessRegistry}. Nếu có mã quyền riêng thì người không xem được phiếu vẫn tải được hoá đơn của nó.
 *
 * <p>Nội dung tệp nằm ở MinIO ({@link ObjectStorage}). Dòng cũ còn nội dung trong CSDL vẫn đọc được.
 */
@RestController
@RequestMapping("/api/attachments")
public class AttachmentController {

    /** 10 MB, đủ cho một bản scan nhiều trang. */
    private static final long MAX_BYTES = 10L * 1024 * 1024;

    /** Số ảnh tối đa của một bản ghi, không tính PDF và tài liệu. Giao diện hiện cùng con số này. */
    static final int MAX_IMAGES = 10;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "png", "jpg", "jpeg", "webp", "gif",
            "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "txt", "csv", "zip", "xml");

    private final AttachmentRepository repository;
    private final RecordAccessRegistry records;
    private final ObjectStorage storage;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;

    public AttachmentController(AttachmentRepository repository, RecordAccessRegistry records, ObjectStorage storage,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.records = records;
        this.storage = storage;
        this.tx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    @GetMapping
    public List<AttachmentInfo> list(@RequestParam String resource, @RequestParam Long recordId) {
        records.checkReadable(resource, recordId);
        return repository.listOf(resource, recordId);
    }

    /**
     * Tải một tệp lên. Không chạy trong một giao dịch bao ngoài, vì đẩy tệp lên MinIO có thể lâu và sẽ giữ kết nối CSDL.
     * Thứ tự: kiểm quyền, đẩy tệp lên kho, rồi mở giao dịch ngắn kiểm quyền lần nữa và lưu dòng. Lưu hỏng thì gỡ tệp vừa đẩy.
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AttachmentInfo upload(
            @RequestParam String resource,
            @RequestParam Long recordId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String note) throws IOException {
        // Kiểm trước để người không có quyền không đẩy được gì lên kho.
        readTx.executeWithoutResult(status -> records.checkAttachmentsEditable(resource, recordId));
        if (file.isEmpty()) {
            throw new FieldValidationException("file", "Tệp rỗng");
        }
        // Resource có thể có giới hạn riêng, ví dụ ảnh đại diện cán bộ chỉ nhận ảnh tối đa 2 MB.
        var rules = records.rulesOf(resource);
        long maxBytes = rules.maxBytes() > 0 ? Math.min(rules.maxBytes(), MAX_BYTES) : MAX_BYTES;
        if (file.getSize() > maxBytes) {
            throw new FieldValidationException("file", "Tệp tối đa " + (maxBytes / (1024 * 1024)) + " MB");
        }
        String name = fileName(file.getOriginalFilename());
        String extension = extension(name);
        Set<String> allowed = rules.allowedExtensions() != null ? rules.allowedExtensions() : ALLOWED_EXTENSIONS;
        if (!allowed.contains(extension) || !ALLOWED_EXTENSIONS.contains(extension)) {
            throw new FieldValidationException("file", rules.allowedExtensions() != null
                    ? "Chỉ nhận tệp " + String.join(", ", allowed.stream().sorted().map(e -> e.toUpperCase(Locale.ROOT)).toList())
                    : "Chỉ nhận PDF, ảnh, tài liệu văn phòng, TXT, CSV, ZIP hoặc XML hoá đơn điện tử");
        }
        // Người gửi đổi được đuôi tệp nên phải kiểm cả nội dung.
        byte[] head;
        try (InputStream in = file.getInputStream()) {
            head = in.readNBytes(8192);
        }
        if (!FileSignature.matches(extension, head)) {
            throw new FieldValidationException("file",
                    "Nội dung tệp không đúng định dạng ." + extension + " — tệp có thể bị đổi đuôi hoặc hỏng");
        }
        String contentTypeOf = FileSignature.CONTENT_TYPES.get(extension);
        if (contentTypeOf != null && contentTypeOf.startsWith("image/")
                && Boolean.TRUE.equals(readTx.execute(status -> repository.countImages(resource, recordId) >= MAX_IMAGES))) {
            throw new FieldValidationException("file", "Mỗi bản ghi tối đa " + MAX_IMAGES + " ảnh — xoá bớt ảnh cũ trước");
        }
        String trimmedNote = note == null ? null : TextNormalizer.normalize(note);
        String noteProblem = FieldRule.NOTE.violation(trimmedNote, 0);
        if (noteProblem != null) {
            throw new FieldValidationException("note", "Ghi chú " + noteProblem);
        }

        Attachment attachment = new Attachment();
        attachment.setResource(resource);
        attachment.setRecordId(recordId);
        attachment.setFileName(name);
        // Content-Type suy từ đuôi đã kiểm, không nhận của trình duyệt. Nếu nhận thì tệp tự khai "text/html" sẽ được trả về
        // đúng như vậy khi tải xuống.
        String contentType = FileSignature.CONTENT_TYPES.get(extension);
        attachment.setContentType(contentType);
        attachment.setSizeBytes(file.getSize());
        attachment.setNote(trimmedNote == null || trimmedNote.isEmpty() ? null : trimmedNote);
        // Đẩy lên kho trước khi lưu dòng, ngoài mọi giao dịch.
        String key = objectKey(resource, recordId, name);
        storage.put(key, file.getInputStream(), file.getSize(), contentType);
        attachment.setStorageKey(key);
        try {
            return tx.execute(status -> {
                // Kiểm lại vì quyền có thể đã đổi trong lúc tệp đang truyền.
                records.checkAttachmentsEditable(resource, recordId);
                Attachment saved = repository.save(attachment);
                return repository.info(saved.getId()).orElseThrow();
            });
        } catch (RuntimeException | Error e) {
            // Không lưu được dòng thì gỡ tệp, để kho không có tệp thừa.
            storage.discard(key);
            throw e;
        }
    }

    @GetMapping("/{id}/content")
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        Attachment attachment = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", id));
        records.checkReadable(attachment.getResource(), attachment.getRecordId());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(attachment.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(attachment.getFileName(), StandardCharsets.UTF_8).build().toString())
                .contentLength(attachment.getSizeBytes())
                .body(attachment.getStorageKey() != null
                        ? new InputStreamResource(storage.get(attachment.getStorageKey()))
                        : new ByteArrayResource(attachment.getData()));
    }

    public record CoverRequest(
            @Size(max = 100, message = "Vùng cắt không hợp lệ")
            String crop) {
    }

    /** Đặt một ảnh làm ảnh đại diện, kèm vùng cắt vuông ("x,y,zoom"). Ảnh đại diện cũ bị bỏ dấu trong cùng giao dịch. */
    @PostMapping("/{id}/cover")
    @Transactional
    public AttachmentInfo cover(@PathVariable Long id, @Valid @RequestBody CoverRequest request) {
        Attachment attachment = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", id));
        records.checkWritable(attachment.getResource(), attachment.getRecordId());
        if (attachment.getContentType() == null || !attachment.getContentType().startsWith("image/")) {
            throw new FieldValidationException("file", "Chỉ ảnh mới đặt làm ảnh đại diện được");
        }
        String crop = request == null ? null : request.crop();
        if (crop != null && !crop.matches("\\d{1,3}(\\.\\d+)?,\\d{1,3}(\\.\\d+)?,\\d(\\.\\d+)?")) {
            throw new FieldValidationException("crop", "Vùng cắt không hợp lệ");
        }
        repository.clearCover(attachment.getResource(), attachment.getRecordId(), id);
        attachment.setCover(true);
        attachment.setCoverCrop(crop);
        repository.save(attachment);
        return repository.info(id).orElseThrow();
    }

    /** Trả lại tệp vừa xoá vì giao diện đọc nội dung phản hồi của lệnh DELETE. */
    @DeleteMapping("/{id}")
    @Transactional
    public AttachmentInfo delete(@PathVariable Long id) {
        AttachmentInfo info = repository.info(id).orElseThrow(() -> new ResourceNotFoundException("Attachment", id));
        records.checkAttachmentsEditable(info.resource(), info.recordId());
        String key = repository.storageKeyOf(id);
        repository.deleteById(id);
        // Xoá trong kho sau commit. Giao dịch lùi lại thì tệp còn nguyên.
        storage.deleteAfterCommit(key);
        return info;
    }

    /** Khoá trong kho, ví dụ {@code equipment/60/3f2a….jpg}. Tên ngẫu nhiên nên không đè nhau. */
    static String objectKey(String resource, Long recordId, String fileName) {
        String ext = extension(fileName);
        return resource + "/" + recordId + "/" + UUID.randomUUID() + (ext.isEmpty() ? "" : "." + ext);
    }

    /**
     * Tên tệp để lưu: bỏ phần đường dẫn (trình duyệt cũ gửi cả "C:\...\a.pdf"), chuẩn hoá Unicode, bỏ ký tự không hợp lệ. Dài quá
     * 255 ký tự thì giữ phần cuối để còn đuôi.
     */
    static String fileName(String original) {
        String name = original == null ? "" : original;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        name = TextNormalizer.normalize(name).replaceAll("[\\p{Cc}<>:\"|?*]", "");
        if (name.isBlank()) {
            name = "tep";
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
