package com.g123.sfems.module.school.voucher;

import com.g123.sfems.domain.organization.School;
import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cấp số phiếu dạng {@code NK-79000805-26-0042}: tiền tố, mã trường, hai số cuối của năm, số thứ tự.
 * Đếm riêng theo trường, loại phiếu và năm. Câu INSERT ... ON CONFLICT khoá dòng đếm nên không trùng số,
 * giao dịch bị huỷ thì dãy số có thể khuyết.
 */
@Service
public class DocumentNumberService {

    private final JdbcTemplate jdbc;

    public DocumentNumberService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public String reserve(School school, String prefix, LocalDate date) {
        String series = prefix + "-" + (date == null ? LocalDate.now() : date).getYear();
        Integer next = jdbc.queryForObject(
                "INSERT INTO document_number_sequences (school_id, prefix, current_number)"
                        + " VALUES (?, ?, 1)"
                        + " ON CONFLICT (school_id, prefix)"
                        + " DO UPDATE SET current_number = document_number_sequences.current_number + 1"
                        + " RETURNING current_number",
                Integer.class, school.getId(), series);
        int year = (date == null ? LocalDate.now() : date).getYear();
        return prefix + "-" + school.getCode() + "-" + String.format("%02d", year % 100) + "-"
                + String.format("%04d", next == null ? 1 : next);
    }
}
