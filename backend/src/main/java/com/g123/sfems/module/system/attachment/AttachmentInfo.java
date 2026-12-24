package com.g123.sfems.module.system.attachment;

import java.time.Instant;

/** Thông tin một tệp cho danh sách, không kèm nội dung. */
public record AttachmentInfo(Long id, String resource, Long recordId, String fileName, String contentType,
        Long sizeBytes, String note, Long createdById, Instant createdAt, boolean cover, String coverCrop) {
}
