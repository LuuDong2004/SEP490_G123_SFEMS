package com.g123.sfems.module.school.yearprofile;

import com.g123.sfems.module.school.facility.FacilityCounting;
import com.g123.sfems.module.school.staff.StaffAssignmentService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ghi nhận việc sửa dữ liệu năm học (lớp, học sinh, phân công, điều chỉnh) sau khi trường đã xác nhận.
 * Không khoá dữ liệu, chỉ ghi lần sửa cuối để Sở thấy.
 */
@Component
public class SchoolYearLock implements StaffAssignmentService.YearGuard {

    private final JdbcTemplate jdbc;

    public SchoolYearLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Ghi lần sửa cuối. {@code campusId} không dùng vì xác nhận là của cả trường. */
    @Override
    public void touched(Long schoolId, Long schoolYearId, Long campusId) {
        if (schoolId == null || schoolYearId == null) {
            return;
        }
        jdbc.update("""
                UPDATE school_year_profiles SET updated_at = now()
                WHERE school_id = ? AND school_year_id = ? AND campus_id IS NULL AND status = 'CONFIRMED'""",
                schoolId, schoolYearId);
    }

    /** Cơ sở của một phòng, không có phòng thì là cơ sở chính. */
    public Long campusOfRoom(Long roomId, Long schoolId) {
        if (roomId == null) {
            return mainCampus(schoolId);
        }
        return jdbc.queryForObject("SELECT " + FacilityCounting.campusOfRoomSql("?", "?"), Long.class, roomId,
                schoolId, schoolId);
    }

    Long mainCampus(Long schoolId) {
        return jdbc.queryForList("SELECT id FROM campuses WHERE school_id = ? AND is_primary AND active", Long.class,
                schoolId).stream().findFirst().orElse(null);
    }
}
