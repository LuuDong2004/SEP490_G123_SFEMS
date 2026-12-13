package com.g123.sfems.module.system.attachment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.system.attachment.Attachment;
import com.g123.sfems.shared.data.RecordAccess;
import com.g123.sfems.shared.data.RecordAccessRegistry;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.storage.ObjectStorage;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Loại tệp đính kèm chung (GBR-13, MSG46): TXT được nhận, và câu báo khi sai loại kể đủ các loại nhận — có TXT
 * (quyết định 13/12/2026, trước đây câu báo bỏ sót TXT dù máy chủ vẫn nhận).
 */
class AttachmentFormatTest {

    static final String MSG46 = "Chỉ nhận PDF, ảnh, tài liệu văn phòng, TXT, CSV, ZIP hoặc XML hoá đơn điện tử";

    AttachmentRepository repository;
    RecordAccessRegistry records;
    ObjectStorage storage;
    AttachmentController controller;

    @BeforeEach
    void setUp() {
        repository = mock(AttachmentRepository.class);
        records = mock(RecordAccessRegistry.class);
        storage = mock(ObjectStorage.class);
        // Tài nguyên không siết luật riêng (allowedExtensions() mặc định null): dùng bộ loại tệp chung.
        when(records.rulesOf(anyString())).thenReturn(new RecordAccess() {
            @Override
            public String resource() {
                return "equipment_intakes";
            }

            @Override
            public void checkReadable(Long id) {
            }

            @Override
            public void checkWritable(Long id) {
            }
        });
        controller = new AttachmentController(repository, records, storage, mock(PlatformTransactionManager.class));
    }

    @Test
    @DisplayName("Tệp .txt văn bản thuần → nhận, lưu với kiểu text/plain")
    void textFileIsAccepted() throws Exception {
        when(repository.save(any(Attachment.class))).thenAnswer(inv -> inv.getArgument(0));
        AttachmentInfo info = new AttachmentInfo(1L, "equipment_intakes", 7L, "bien-ban-giao-nhan.txt",
                "text/plain; charset=UTF-8", 30L, null, null, Instant.now(), false, null);
        when(repository.info(any())).thenReturn(Optional.of(info));
        MockMultipartFile file = new MockMultipartFile("file", "bien-ban-giao-nhan.txt", "text/plain",
                "Biên bản giao nhận thiết bị".getBytes(StandardCharsets.UTF_8));

        assertThat(controller.upload("equipment_intakes", 7L, file, null)).isSameAs(info);
        verify(storage).put(anyString(), any(), anyLong(), eq("text/plain; charset=UTF-8"));
    }

    @Test
    @DisplayName("Tệp .exe → MSG46 kể đủ loại nhận, có TXT; không đẩy byte nào lên kho")
    void wrongTypeListsTxt() {
        MockMultipartFile file = new MockMultipartFile("file", "cai-dat.exe", "application/octet-stream",
                new byte[] {'M', 'Z', 0, 0});

        assertThatThrownBy(() -> controller.upload("equipment_intakes", 7L, file, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(MSG46);
        verify(storage, never()).put(anyString(), any(), anyLong(), anyString());
    }
}
