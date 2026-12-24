package com.g123.sfems.shared.web.portal;

import static com.g123.sfems.shared.web.portal.Portal.ADMIN;
import static com.g123.sfems.shared.web.portal.Portal.SCHOOL;
import static com.g123.sfems.shared.web.portal.Portal.SO;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Khai resource nào mở ở cổng nào (Admin, Sở, Trường), để đọc (GET / HEAD) hay ghi (phương thức khác). Khoá là đoạn đầu
 * sau {@code /api/}, {@link PortalHandlerMapping} đăng ký đường dẫn theo bảng này.
 * Cổng Admin đọc được mọi resource trừ những cái khai bằng {@link #own}, nhưng không ghi được {@link #BUSINESS_DATA}.
 * Bảng này chỉ chặn theo loại tài khoản, sau đó vẫn kiểm mã quyền và phạm vi dòng. Thêm controller mà quên khai ở đây
 * thì {@code PortalRoutesTest} báo lỗi.
 */
public final class PortalRoutes {

    public record Rule(Set<Portal> read, Set<Portal> write) {
    }

    /** Không qua cổng, vì dùng trước khi biết loại tài khoản (đăng nhập, chọn trường lúc đăng nhập…). */
    public static final Set<String> UNGATED = Set.of("auth");

    private static final Set<Portal> NONE = EnumSet.noneOf(Portal.class);
    private static final Set<Portal> ALL = EnumSet.allOf(Portal.class);
    /** Hai cổng nghiệp vụ. */
    private static final Set<Portal> BUSINESS = EnumSet.of(SO, SCHOOL);
    private static final Set<Portal> ADMIN_ONLY = EnumSet.of(ADMIN);

    private static final Map<String, Rule> RULES = new LinkedHashMap<>();

    /** Dữ liệu nghiệp vụ, chỉ người của trường / Sở được lập, sửa, duyệt. Cổng Admin chỉ xem. */
    private static final Set<String> BUSINESS_DATA = Set.of("buildings", "campuses", "rooms", "facility_info",
            "facility_todo", "equipment", "equipment_items", "inventory_sessions", "school_classes", "staff",
            "subject_teams", "data_transfer", "equipment_intakes", "purchase_proposals", "inventory_campaigns",
            "procurement_plans", "data_imports", "staff_assignments", "year_standards", "school_norm_adjustments",
            "school_year_profiles");

    /** Khai cổng mà không mở thêm cổng Admin, dùng cho resource gắn với đơn vị của người gọi. */
    private static void own(Set<Portal> read, Set<Portal> write, String... segments) {
        for (String segment : segments) {
            if (RULES.put(segment, new Rule(Set.copyOf(read), Set.copyOf(write))) != null) {
                throw new IllegalStateException("Khai trùng cổng cho /api/" + segment);
            }
        }
    }

    private static void put(Set<Portal> read, Set<Portal> write, String... segments) {
        Set<Portal> r = EnumSet.copyOf(read.isEmpty() ? ADMIN_ONLY : read);
        r.add(ADMIN);
        for (String segment : segments) {
            Set<Portal> w = write.isEmpty() ? NONE : EnumSet.copyOf(write);
            if (!w.isEmpty() && !BUSINESS_DATA.contains(segment)) {
                w.add(ADMIN);
            }
            if (RULES.put(segment, new Rule(Set.copyOf(r), Set.copyOf(w))) != null) {
                throw new IllegalStateException("Khai trùng cổng cho /api/" + segment);
            }
        }
    }

    static {
        // Quản trị hệ thống, chỉ cổng Admin.
        put(ADMIN_ONLY, ADMIN_ONLY, "users", "roles", "permissions", "row_level_policies",
                "data_changes", "notification_type_settings", "mail_config");
        // Luồng phê duyệt: chưa cấu hình thì dùng luồng mặc định trong code.
        put(ADMIN_ONLY, ADMIN_ONLY, "approval_flows");
        // Đóng ở mọi cổng: tài khoản cán bộ cấp ở tab Nhân sự (staff_accounts), tài khoản khác cấp ở màn Người dùng.
        own(NONE, NONE, "school_users");
        // Admin quản lý quy tắc mã, các form tạo mới đọc mã kế tiếp (code_rules/next).
        put(ALL, ADMIN_ONLY, "code_rules");
        // Admin xem nhật ký, mọi người ghi lần xuất dữ liệu (activity_logs/exports).
        put(ADMIN_ONLY, ALL, "activity_logs");
        // Mọi người đã đăng nhập.
        put(ALL, ALL, "notifications", "notification_preferences");
        put(ALL, NONE, "enum_catalogs");
        // Admin đọc để gán tài khoản vào trường / cơ quan.
        put(EnumSet.of(ADMIN, SO, SCHOOL), EnumSet.of(SO), "schools", "departments_of_education", "wards",
                "education_levels");
        // Danh mục, chuẩn: Sở ghi, các cổng nghiệp vụ đọc.
        put(BUSINESS, EnumSet.of(SO), "acquisition_methods", "equipment_catalogs",
                "equipment_norms", "equipment_standards", "equipment_types", "facility_groups",
                "facility_standard_rules", "grades", "legal_documents", "room_types", "school_years",
                "subjects", "units");
        put(BUSINESS, NONE, "origin_sources", "voucher_forms");
        // Dữ liệu của trường: trường ghi, Sở xem.
        put(BUSINESS, EnumSet.of(SCHOOL), "buildings", "campuses", "rooms", "facility_info", "facility_todo",
                "equipment", "equipment_items", "inventory_sessions", "school_classes", "staff", "subject_teams",
                "data_transfer", "staff_assignments");
        // Chuẩn tối thiểu theo năm học: trường đưa số thiếu vào đề xuất.
        put(BUSINESS, EnumSet.of(SCHOOL), "year_standards");
        // Hồ sơ năm học: trường xác nhận, chốt. Sở xem tiến độ, mở lại, khởi tạo cho nhiều trường.
        put(BUSINESS, BUSINESS, "school_year_profiles");
        // Điều chỉnh chuẩn của trường: trường áp dụng, Sở xem.
        put(BUSINESS, EnumSet.of(SCHOOL), "school_norm_adjustments");
        // Cả hai bên cùng ghi: lập ở trường, duyệt ở trường / Sở.
        put(BUSINESS, BUSINESS, "equipment_intakes", "purchase_proposals", "attachments", "report_snapshots",
                "reports");
        // Sở lập, trường xem.
        put(BUSINESS, EnumSet.of(SO), "inventory_campaigns", "procurement_plans");
        // Chỉ xem. Trường xem đánh giá CSVC của trường mình, Sở xem toàn ngành.
        put(BUSINESS, NONE, "facility-standard");
        put(BUSINESS, NONE, "school_overview", "voucher_events", "voucher_links");
        // Lãnh đạo trường thao tác trên trường mình. Quản trị viên không gắn với trường nào nên không mở ở cổng Admin.
        own(EnumSet.of(SCHOOL), EnumSet.of(SCHOOL), "school_code_rules", "school_profile");
        // Danh sách học sinh là dữ liệu cá nhân của trẻ vị thành niên nên chỉ mở ở cổng trường.
        own(EnumSet.of(SCHOOL), EnumSet.of(SCHOOL), "students");
        // Nhập dữ liệu: trường nhập của mình, Sở nhập danh sách trường, quản trị viên chỉ xem.
        put(EnumSet.of(SO, SCHOOL), EnumSet.of(SO, SCHOOL), "data_imports");
    }

    /**
     * Cổng được ghi thêm ở một đường dẫn con. Danh mục thiết bị chỉ Sở ghi, nhưng trường được thêm / sửa thiết bị ngoài danh
     * mục của mình khi ghi tăng.
     */
    private static final Map<String, Set<Portal>> EXTRA_WRITE = Map.of(
            "/api/equipment_catalogs/school-items", EnumSet.of(SCHOOL));

    /** Cổng ghi thêm cho đường dẫn {@code pattern}, là chính nó hoặc nằm dưới một khoá của {@link #EXTRA_WRITE}. */
    public static Set<Portal> extraWrite(String pattern) {
        for (Map.Entry<String, Set<Portal>> e : EXTRA_WRITE.entrySet()) {
            if (pattern.equals(e.getKey()) || pattern.startsWith(e.getKey() + "/")) {
                return e.getValue();
            }
        }
        return NONE;
    }

    private PortalRoutes() {
    }

    /** Quy định của đoạn đầu {@code segment}, {@code null} nếu chưa khai. */
    public static Rule rule(String segment) {
        return RULES.get(segment);
    }

    /** Toàn bộ bảng, dùng cho test. */
    public static Map<String, Rule> all() {
        return Map.copyOf(RULES);
    }
}
