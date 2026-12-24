package com.g123.sfems.module.school.equipment;

import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.catalog.subject.Subject;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.PhysicalDigitalType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sinh mã thiết bị theo chuẩn {@code TT.TR.MH.LT.ST.NC} của Sở, ví dụ {@code 79.A1.08.PM.0002.25}:
 * tỉnh, mã 2 ký tự của trường, mã môn (không gắn môn là 00), loại (TB, PM, HL), số thứ tự 4 chữ số, 2 số cuối của năm.
 * Số thứ tự đếm riêng theo từng bộ TT.TR.MH.LT.NC, câu upsert khoá dòng đếm nên hai người lưu cùng lúc không trùng số.
 */
@Service
public class EquipmentCodeService {

    private static final Pattern TWO_DIGITS = Pattern.compile("\\d{2}");
    private static final Pattern SCHOOL_CODE = Pattern.compile("[A-Z0-9]{2}");
    private static final String SHARED_SUBJECT = "00";
    /** Số thứ tự lớn nhất của một bộ đếm. */
    private static final int LAST_SEQUENCE = 9999;

    private final JdbcTemplate jdbc;
    private final String province;

    public EquipmentCodeService(
            JdbcTemplate jdbc, @Value("${qltb.equipment-code.province:79}") String province) {
        this.jdbc = jdbc;
        this.province = province.trim();
    }

    /** Các thành phần của mã. {@code counterKey} = TT.TR.MH.LT.NC. */
    public record CodeParts(String province, String school, String subject, String type, String year) {

        String counterKey() {
            return province + "." + school + "." + subject + "." + type + "." + year;
        }

        String format(int number) {
            return province + "." + school + "." + subject + "." + type + "."
                    + String.format("%04d", number) + "." + year;
        }

        /** Bộ mã với số thứ tự để trống, dùng trong câu báo lỗi. */
        String mask() {
            return province + "." + school + "." + subject + "." + type + ".xxx." + year;
        }
    }

    /** Tách các thành phần của mã. Rỗng khi trường chưa có mã 2 ký tự hoặc môn chưa có mã dạy học. */
    public Optional<CodeParts> parts(
            School school, EquipmentCatalog catalog, PhysicalDigitalType type,
            LocalDate receivedDate, LocalDate purchaseDate) {
        if (school == null || catalog == null || !TWO_DIGITS.matcher(province).matches()) {
            return Optional.empty();
        }
        // Thành phần TR là mã hai ký tự của trường, không phải mã định danh của Bộ GD&ĐT (moetCode).
        String schoolCode = normalized(school.getShortCode());
        if (!SCHOOL_CODE.matcher(schoolCode).matches()) {
            return Optional.empty();
        }
        Subject subject = catalog.getSubject();
        String subjectCode = subject == null ? SHARED_SUBJECT : normalized(subject.getTeachingCode());
        if (!TWO_DIGITS.matcher(subjectCode).matches()) {
            return Optional.empty();
        }
        LocalDate date = receivedDate != null ? receivedDate
                : purchaseDate != null ? purchaseDate
                : LocalDate.now();
        return Optional.of(new CodeParts(province, schoolCode, subjectCode, typeCode(type),
                String.format("%02d", date.getYear() % 100)));
    }

    /** Mã kế tiếp, không tăng bộ đếm. Rỗng khi đã hết số. */
    @Transactional(readOnly = true)
    public Optional<String> peek(School school, CodeParts parts) {
        int next = used(school, parts) + 1;
        return next > LAST_SEQUENCE ? Optional.empty() : Optional.of(parts.format(next));
    }

    /** Số mã còn cấp được của bộ đếm, để kiểm từ lúc trình phiếu ghi tăng chứ không đợi tới lúc duyệt. */
    @Transactional(readOnly = true)
    public int remaining(School school, CodeParts parts) {
        return Math.max(0, LAST_SEQUENCE - used(school, parts));
    }

    private int used(School school, CodeParts parts) {
        List<Integer> rows = jdbc.queryForList(
                "SELECT current_number FROM equipment_code_sequences WHERE school_id = ? AND code_prefix = ?",
                Integer.class, school.getId(), parts.counterKey());
        return rows.isEmpty() ? 0 : rows.getFirst();
    }

    /** Lấy số kế tiếp trong giao dịch của người gọi. Rỗng khi đã hết số. */
    @Transactional
    public Optional<String> reserve(School school, CodeParts parts) {
        Integer next = jdbc.queryForObject(
                "INSERT INTO equipment_code_sequences (school_id, code_prefix, current_number)"
                        + " VALUES (?, ?, 1)"
                        + " ON CONFLICT (school_id, code_prefix)"
                        + " DO UPDATE SET current_number = equipment_code_sequences.current_number + 1"
                        + " RETURNING current_number",
                Integer.class, school.getId(), parts.counterKey());
        return next == null || next > LAST_SEQUENCE ? Optional.empty() : Optional.of(parts.format(next));
    }

    /** Lấy {@code count} số liền nhau trong một câu SQL, cho dòng phiếu sinh nhiều thiết bị. Rỗng khi không đủ số. */
    @Transactional
    public Optional<List<String>> reserveBlock(School school, CodeParts parts, int count) {
        if (count <= 0) {
            return Optional.of(List.of());
        }
        Integer last = jdbc.queryForObject(
                "INSERT INTO equipment_code_sequences (school_id, code_prefix, current_number)"
                        + " VALUES (?, ?, ?)"
                        + " ON CONFLICT (school_id, code_prefix)"
                        + " DO UPDATE SET current_number = equipment_code_sequences.current_number + EXCLUDED.current_number"
                        + " RETURNING current_number",
                Integer.class, school.getId(), parts.counterKey(), count);
        if (last == null || last > LAST_SEQUENCE) {
            return Optional.empty();
        }
        List<String> codes = new ArrayList<>(count);
        for (int n = last - count + 1; n <= last; n++) {
            codes.add(parts.format(n));
        }
        return Optional.of(codes);
    }

    private static String typeCode(PhysicalDigitalType type) {
        if (type == PhysicalDigitalType.DIGITAL) {
            return "PM";
        }
        if (type == PhysicalDigitalType.LEARNING_SUPPORT) {
            return "HL";
        }
        return "TB";
    }

    private static String normalized(String value) {
        return value == null ? "" : value.trim().toUpperCase();
    }
}
