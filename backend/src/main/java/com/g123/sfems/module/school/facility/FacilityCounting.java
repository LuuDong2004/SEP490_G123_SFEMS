package com.g123.sfems.module.school.facility;

/**
 * Định nghĩa chung cho mọi số tổng hợp CSVC: phòng nào được tính, đếm lớp và học sinh, cơ sở của phòng.
 * Nơi dùng không tự viết lại điều kiện, sửa luật ở đây là đổi cho tất cả. Lớp và học sinh chỉ lấy từ năm học hiện hành,
 * trường chưa có lớp năm nay thì số là null và nơi dùng báo {@link #NO_CLASSES}.
 */
public final class FacilityCounting {

    /** Phòng được tính: còn dùng, không ngừng sử dụng. Bí danh {@code r}, có khoảng trắng hai đầu. */
    public static final String COUNTED_ROOM =
            " r.active AND r.usage_status IS DISTINCT FROM 'NGUNG_SU_DUNG' ";

    /** Câu báo khi trường chưa có lớp năm học hiện hành. */
    public static final String NO_CLASSES = "Chưa có danh sách lớp năm học hiện hành";

    /**
     * Số lớp, số học sinh năm nay, mỗi trường một dòng. Trường chưa có lớp thì không có dòng.
     * {@code missing_size} là số lớp chưa có sĩ số, các lớp này không cộng vào số học sinh.
     */
    public static final String CLASS_COUNTS = """
            SELECT k.school_id, count(*) AS classes, sum(nullif(k.student_count, 0)) AS students,
                   count(*) FILTER (WHERE COALESCE(k.student_count, 0) = 0) AS missing_size
            FROM school_classes k
            JOIN school_years y ON y.id = k.school_year_id AND y.is_current
            WHERE k.active
            GROUP BY k.school_id""";

    /**
     * JOIN để suy ra cơ sở: cơ sở ghi trên bản ghi nếu còn dùng và cùng trường, không thì cơ sở chính.
     * Giá trị đọc bằng {@link #EFFECTIVE_CAMPUS}, null khi trường chưa có cơ sở chính.
     */
    public static String campusJoins(String campusIdExpr, String schoolIdExpr) {
        return " LEFT JOIN campuses own ON own.id = " + campusIdExpr + " AND own.school_id = " + schoolIdExpr
                + " AND own.active"
                + " LEFT JOIN campuses main ON main.school_id = " + schoolIdExpr + " AND main.is_primary AND main.active ";
    }

    /** Cơ sở suy ra được sau {@link #campusJoins}. */
    public static final String EFFECTIVE_CAMPUS = "COALESCE(own.id, main.id)";

    /** Như {@link #CLASS_COUNTS} nhưng chia theo cơ sở của phòng học. Lớp chưa gán phòng thì tính ở cơ sở chính. */
    public static final String CLASS_COUNTS_BY_CAMPUS = """
            SELECT k.school_id, COALESCE(own.id, main.id) AS campus_id, count(*) AS classes,
                   sum(nullif(k.student_count, 0)) AS students,
                   count(*) FILTER (WHERE COALESCE(k.student_count, 0) = 0) AS missing_size
            FROM school_classes k
            JOIN school_years y ON y.id = k.school_year_id AND y.is_current
            LEFT JOIN rooms kr ON kr.id = k.room_id
            LEFT JOIN buildings kb ON kb.id = kr.building_id
            """ + campusJoins("COALESCE(kr.campus_id, kb.campus_id)", "k.school_id") + """
            WHERE k.active
            GROUP BY k.school_id, COALESCE(own.id, main.id)""";

    /** Cơ sở của từng phòng, theo {@link #campusJoins}. */
    public static final String ROOM_CAMPUS = """
            SELECT kr.id AS room_id, kr.school_id, COALESCE(own.id, main.id) AS campus_id
            FROM rooms kr
            LEFT JOIN buildings kb ON kb.id = kr.building_id
            """ + campusJoins("COALESCE(kr.campus_id, kb.campus_id)", "kr.school_id");

    /** Cơ sở của từng khối nhà. */
    public static final String BUILDING_CAMPUS = """
            SELECT kb.id AS building_id, kb.school_id, COALESCE(own.id, main.id) AS campus_id
            FROM buildings kb
            """ + campusJoins("kb.campus_id", "kb.school_id");

    /** Cơ sở còn dùng thì là chính nó, cơ sở đã ngừng thì quy về cơ sở chính. */
    public static final String CAMPUS_CAMPUS = """
            SELECT kc.id AS campus_id, kc.school_id, COALESCE(own.id, main.id) AS effective_id
            FROM campuses kc
            """ + campusJoins("kc.id", "kc.school_id");

    /** Câu con SQL trả về cơ sở của một phòng, phòng trống thì là cơ sở chính. */
    public static String campusOfRoomSql(String roomIdExpr, String schoolIdExpr) {
        return "(SELECT COALESCE(own.id, main.id) FROM (SELECT 1) one"
                + " LEFT JOIN rooms kr ON kr.id = " + roomIdExpr
                + " LEFT JOIN buildings kb ON kb.id = kr.building_id"
                + campusJoins("COALESCE(kr.campus_id, kb.campus_id)", schoolIdExpr) + ")";
    }

    /** Điều kiện {@code AND ...} lọc bản ghi theo cơ sở của phòng. {@code campusParam} là tham số hoặc id. */
    public static String roomInCampusSql(String roomIdExpr, String schoolIdExpr, String campusParam) {
        return " AND " + campusOfRoomSql(roomIdExpr, schoolIdExpr) + " = " + campusParam + " ";
    }

    /** Điều kiện {@code AND ...} lọc bản ghi tự mang cơ sở (khối nhà, cơ sở, cán bộ). */
    public static String ownCampusInSql(String campusIdExpr, String schoolIdExpr, String campusParam) {
        return " AND (SELECT " + EFFECTIVE_CAMPUS + " FROM (SELECT 1) one" + campusJoins(campusIdExpr, schoolIdExpr)
                + ") = " + campusParam + " ";
    }

    /** {@link #CLASS_COUNTS} của riêng một cơ sở, cùng cột. */
    public static String classCountsOf(long campusId) {
        return "SELECT * FROM (" + CLASS_COUNTS_BY_CAMPUS + ") z WHERE z.campus_id = " + campusId;
    }

    private FacilityCounting() {
    }
}
