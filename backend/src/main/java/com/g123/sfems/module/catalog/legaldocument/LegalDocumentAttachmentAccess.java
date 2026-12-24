package com.g123.sfems.module.catalog.legaldocument;

import com.g123.sfems.shared.data.RecordAccess;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Tệp đính kèm của văn bản quy định ({@code resource = legal_documents}), đọc / ghi theo quyền của danh mục. Dung lượng
 * theo mức chung của {@code AttachmentController} (10 MB mỗi tệp, như mọi tệp đính kèm).
 */
@Component
public class LegalDocumentAttachmentAccess implements RecordAccess {

    private final LegalDocumentService service;

    public LegalDocumentAttachmentAccess(LegalDocumentService service) {
        this.service = service;
    }

    @Override
    public String resource() {
        return "legal_documents";
    }

    @Override
    public Set<String> allowedExtensions() {
        return Set.of("pdf", "doc", "docx");
    }

    @Override
    public void checkReadable(Long id) {
        service.get(id);
    }

    @Override
    public void checkWritable(Long id) {
        service.getWritable(id);
    }
}
