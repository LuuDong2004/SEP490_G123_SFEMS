package com.g123.sfems.module.catalog.standard;

import java.time.LocalDate;
import java.util.List;

import com.g123.sfems.domain.catalog.standard.RevisionKind;
import com.g123.sfems.shared.validation.DateRule;
import com.g123.sfems.shared.validation.DateValue;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.Valid;

/**
 * Payload lập bản nháp từ bộ đang áp dụng. {@code kind} là sửa đổi, bổ sung hay đính chính (bắt buộc {@code reason}).
 * Các ô bắt buộc kiểm ở {@code EquipmentStandardService.revise} để báo đúng ô.
 */
public record StandardReviseRequest(
        /** Các bộ cần lập bản nháp, chỉ dùng cho {@code POST /equipment_standards/revise}. */
        List<Long> standardIds,
        RevisionKind kind,
        @Valid Document document,
        @Text(value = FieldRule.NOTE, label = "Lý do", min = 10)
        String reason,
        @Text(value = FieldRule.SHORT_TEXT, label = "Phiên bản", max = 50)
        String standardVersion) {

    /** Văn bản của lần sửa, thành một văn bản căn cứ của bản nháp. */
    public record Document(
            @Text(value = FieldRule.SHORT_TEXT, label = "Số hiệu", max = 50, min = 3)
            String documentNo,
            @Text(value = FieldRule.NOTE, label = "Trích yếu", min = 10)
            String documentName,
            @Text(value = FieldRule.NAME, label = "Cơ quan ban hành", max = 200, min = 2)
            String issuingAuthority,
            @DateValue(value = DateRule.PAST_OR_TODAY, label = "Ngày ban hành")
            LocalDate issueDate,
            @DateValue(value = DateRule.ANY, label = "Ngày hiệu lực")
            LocalDate effectiveDate,
            @Text(value = FieldRule.URL, label = "Đường dẫn", max = 1000)
            String url) {
    }
}
