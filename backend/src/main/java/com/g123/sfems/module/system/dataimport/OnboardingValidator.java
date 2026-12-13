package com.g123.sfems.module.system.dataimport;

import com.g123.sfems.shared.validation.DateRule;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.TextNormalizer;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.enums.StaffPosition;
import com.g123.sfems.domain.catalog.originsource.OriginRule;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.EquipmentCondition;
import com.g123.sfems.domain.school.facility.FacilityCondition;
import com.g123.sfems.domain.school.facility.FacilityStructure;
import com.g123.sfems.domain.school.facility.RoomUsageStatus;
import com.g123.sfems.domain.school.staff.StaffType;
import com.g123.sfems.domain.school.student.StudentGender;
import com.g123.sfems.module.school.equipment.EquipmentService;
import com.g123.sfems.module.school.facility.RoomService;
import com.g123.sfems.module.school.student.StudentService;
import com.g123.sfems.shared.security.CurrentUser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra cả một lô dữ liệu đầu vào và hiểu từng dòng thành thứ ghi được.
 *
 * <p>Kiểm CẢ LÔ một lần chứ không từng dòng: mã ở trang sau tra trong trang trước của chính tệp (phòng nằm
 * trong khối nhà nào, thiết bị đặt ở phòng nào), cộng với dữ liệu trường đã có trên hệ thống. Sửa một ô là kiểm
 * lại cả lô — một mã phòng vừa đổi có thể làm hỏng hay chữa lành vài chục dòng thiết bị.
 *
 * <p>Hai mức: LỖI chặn việc ghi; CẢNH BÁO thì ghi được nhưng người nhập nên đọc (thiết bị sẽ thành ngoài danh
 * mục, hồ sơ thiếu nguyên giá, môn hệ thống chưa có…). Dòng mang mã đã có trên hệ thống là {@code EXISTS}: không
 * tạo lại, nhưng các trang sau vẫn tham chiếu được tới nó — nhờ vậy tệp gửi lại lần hai chỉ thêm phần mới.
 */
@Component
public class OnboardingValidator {

    public static final String OK = "OK";
    public static final String WARNING = "WARNING";
    public static final String ERROR = "ERROR";
    public static final String EXISTS = "EXISTS";

    /** Quyền ghi danh sách học sinh — chỉ vai loại trường mang (304). */
    static final String STUDENTS_WRITE = "students:write";

    /** Lời của dòng học sinh khi người mở lô không phải tài khoản của trường. */
    static final String STUDENTS_SCHOOL_ONLY = "Danh sách học sinh chỉ tài khoản của trường ghi được — dòng này không ghi";

    /** Lời của dòng thiết bị khi trường đã khoá khai thiết bị ban đầu. */
    static final String EQUIPMENT_LOCKED = "Trường đã khoá khai thiết bị ban đầu — dòng này không ghi. Thiết bị mới lập "
            + "phiếu ghi tăng";
    public static final String SKIPPED = "SKIPPED";

    /** Thiết bị bền khai gộp tối đa ngần này cái một dòng — quá thì gần như chắc là gõ nhầm. */
    static final int MAX_COPIES = 9999;

    /** "Năm nay", "hôm nay" theo giờ Việt Nam, như các luật ngày của form. */
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    /** Số thứ tự trong mã tài sản có ba chữ số (`EquipmentCodeService.LAST_SEQUENCE`). */
    private static final int LAST_SEQUENCE = 9999;

    /** Đơn vị bao bì của vật tư dùng hết: ngoài danh mục, để trống Cách quản lý thì hiểu là theo lô. "Hộp" không vào —
     *  có hộp là thiết bị bền (hộp quả treo). */
    private static final Set<String> PACK_UNITS = Set.of("LO", "CHAI", "GOI", "TUI", "CUON", "BICH", "RAM", "VI", "TUYP");

    /** Một dòng của vùng chờ. */
    public record Staged(long id, OnboardingSheet sheet, int rowNo, Map<String, String> data, boolean skipped) {
    }

    public record Message(String level, String field, String text) {
    }

    /** Kết quả kiểm một dòng: trạng thái, lời nhắn, thứ hiện cho người nhập, và thứ để ghi. */
    public record Result(String status, List<Message> messages, Map<String, Object> resolved, Object payload) {
        /**
         * Lỗi đứng TRƯỚC lưu ý: dòng vừa có lưu ý vừa có lỗi từng hiện câu lưu ý ở đầu, lỗi thật bị khuất
         * phía sau — nhìn như một dòng "chỉ có lưu ý" mà vẫn không qua.
         */
        public Result {
            messages = messages.stream()
                    .sorted(Comparator.comparingInt((Message m) -> "error".equals(m.level()) ? 0 : 1))
                    .toList();
        }
    }

    // ------------------------------------------------------------------ thứ để ghi, mỗi trang một kiểu

    record CampusRow(String code, String name, String address, String phone, boolean primary, String note) {
    }

    record StaffRow(String code, String name, StaffType type, StaffPosition position, String team, Long mainSubject,
            List<Long> subjects, String department, String phone, String email, String note) {
    }

    record BuildingRow(String code, String name, String campus, Integer floors, Integer year, BigDecimal area,
            FacilityCondition condition, String manager, String note) {
    }

    record RoomRow(String code, String name, String building, String floor, Long roomType, Long subject,
            BigDecimal area, Integer capacity, FacilityCondition condition, RoomUsageStatus usage, String manager,
            String unit, String note, FacilityStructure structure) {
    }

    record ClassRow(String code, Long grade, Long year, Integer students, String teacher, String room, String note) {
    }

    /** Một học sinh: lớp là tên lớp ({@code classCode}) của năm học {@code year} — năm suy ra từ lớp. */
    record StudentRow(String code, String name, String classCode, Long year, LocalDate birthDate, StudentGender gender,
            String note) {
    }

    /**
     * Một dòng thiết bị. {@code catalog} là thiết bị trong danh mục đã ghép; {@code null} thì {@code newItem} là
     * thiết bị ngoài danh mục sẽ tạo cho trường (nhiều dòng cùng tên dùng chung một thiết bị).
     */
    record EquipmentRow(String legacy, String name, Long catalog, NewItem newItem, String aliasCode,
            BigDecimal quantity, int copies, String serial, String room, String manager, BigDecimal originalValue,
            LocalDate receivedDate, Integer year, Long originSource, OriginRule origin,
            FundingSource funding, EquipmentCondition condition, String note) {
    }

    /** Thiết bị ngoài danh mục sẽ tạo: khoá là tên đã chuẩn hoá. */
    record NewItem(String key, String name, Long unit, boolean bulk, boolean chemical, Long subject) {
    }

    // ------------------------------------------------------------------ từ điển

    private static final Map<String, String> SUBJECT_ALIASES = Map.ofEntries(
            Map.entry("TOAN_HOC", "TOAN"),
            Map.entry("ANH_VAN", "TIENG_ANH"),
            Map.entry("NGOAI_NGU", "TIENG_ANH"),
            Map.entry("NGOAI_NGU_TIENG_ANH", "TIENG_ANH"),
            Map.entry("VAN", "NGU_VAN"),
            Map.entry("THE_DUC", "GIAO_DUC_THE_CHAT"),
            Map.entry("GDTC", "GIAO_DUC_THE_CHAT"),
            Map.entry("GIAO_DUC_KINH_TE_PHAP_LUAT", "GIAO_DUC_KINH_TE_VA_PHAP_LUAT"),
            Map.entry("GDKT_PL", "GIAO_DUC_KINH_TE_VA_PHAP_LUAT"),
            Map.entry("HOAT_DONG_TRAI_NGHIEM_HUONG_NGHIEP", "HOAT_DONG_TRAI_NGHIEM"),
            Map.entry("HOAT_DONG_TRAI_NGHIEM_VA_HUONG_NGHIEP", "HOAT_DONG_TRAI_NGHIEM"),
            Map.entry("TIENG_NHAT", "NGOAI_NGU_KHAC"),
            Map.entry("TIENG_TRUNG", "NGOAI_NGU_KHAC"),
            Map.entry("TIENG_PHAP", "NGOAI_NGU_KHAC"),
            Map.entry("TIENG_DUC", "NGOAI_NGU_KHAC"),
            Map.entry("TIENG_HAN", "NGOAI_NGU_KHAC"),
            Map.entry("TIENG_NGA", "NGOAI_NGU_KHAC"),
            Map.entry("GIAO_DUC_QUOC_PHONG", "GIAO_DUC_QUOC_PHONG_VA_AN_NINH"),
            Map.entry("GIAO_DUC_QUOC_PHONG_AN_NINH", "GIAO_DUC_QUOC_PHONG_VA_AN_NINH"),
            Map.entry("QUOC_PHONG", "GIAO_DUC_QUOC_PHONG_VA_AN_NINH"),
            Map.entry("QUOC_PHONG_AN_NINH", "GIAO_DUC_QUOC_PHONG_VA_AN_NINH"),
            Map.entry("GDQP", "GIAO_DUC_QUOC_PHONG_VA_AN_NINH"),
            Map.entry("GDQP_AN", "GIAO_DUC_QUOC_PHONG_VA_AN_NINH"),
            Map.entry("GDQPAN", "GIAO_DUC_QUOC_PHONG_VA_AN_NINH"));

    /** Cách ghi tình trạng thường gặp trên sổ cũ → tình trạng của hệ thống. Không có tình trạng hỏng: hư, hỏng ghi Kém. */
    private static final Map<String, EquipmentCondition> CONDITION_ALIASES = Map.ofEntries(
            Map.entry("KHA", EquipmentCondition.TRUNG_BINH),
            Map.entry("BINH_THUONG", EquipmentCondition.TRUNG_BINH),
            Map.entry("HONG_NHE", EquipmentCondition.KEM),
            Map.entry("HONG_NANG", EquipmentCondition.KEM),
            Map.entry("MOI", EquipmentCondition.TOT),
            Map.entry("MOI_100", EquipmentCondition.TOT),
            Map.entry("CON_TOT", EquipmentCondition.TOT),
            Map.entry("TOT_SU_DUNG_DUOC", EquipmentCondition.TOT),
            Map.entry("CON_SU_DUNG_DUOC", EquipmentCondition.TRUNG_BINH),
            Map.entry("SU_DUNG_DUOC", EquipmentCondition.TRUNG_BINH),
            Map.entry("DUNG_DUOC", EquipmentCondition.TRUNG_BINH),
            Map.entry("TB", EquipmentCondition.TRUNG_BINH),
            Map.entry("CU", EquipmentCondition.KEM),
            Map.entry("XUONG_CAP", EquipmentCondition.KEM),
            Map.entry("HONG", EquipmentCondition.KEM),
            Map.entry("HU", EquipmentCondition.KEM),
            Map.entry("HU_HONG", EquipmentCondition.KEM),
            Map.entry("HU_HONG_NANG", EquipmentCondition.KEM),
            Map.entry("HONG_HOAN_TOAN", EquipmentCondition.KEM),
            Map.entry("KHONG_SU_DUNG", EquipmentCondition.KEM),
            Map.entry("KHONG_SU_DUNG_DUOC", EquipmentCondition.KEM),
            Map.entry("KHONG_DUNG", EquipmentCondition.KEM),
            Map.entry("KHONG_SD", EquipmentCondition.KEM),
            Map.entry("NGUNG_SU_DUNG", EquipmentCondition.KEM));

    /**
     * Cách ghi hay gặp ở tệp của trường → tên hằng của lựa chọn, theo từng loại lựa chọn. Khoá đã bỏ dấu
     * ({@link #fold}). Không thấy ở đây và không khớp nhãn thì vẫn báo lỗi như cũ.
     */
    private static final Map<Class<?>, Map<String, String>> CHOICE_SYNONYMS = Map.of(
            OriginRule.class, pairs(
                    "MUA", "MUA_SAM", "MUA_MOI", "MUA_SAM", "MUA_SAM_MOI", "MUA_SAM", "TU_MUA", "MUA_SAM",
                    "TRUONG_MUA", "MUA_SAM", "CAP_PHAT", "PHAN_BO", "DUOC_CAP", "PHAN_BO", "SO_CAP", "PHAN_BO",
                    "CAP_TREN_CAP", "PHAN_BO", "TREN_CAP", "PHAN_BO", "PHONG_GD_CAP", "PHAN_BO",
                    "PHAN_BO", "PHAN_BO", "DIEU_CHUYEN", "PHAN_BO", "DUOC_SO_PHAN_BO", "PHAN_BO", "SO_PHAN_BO", "PHAN_BO", "TIEP_NHAN", "PHAN_BO",
                    "DUOC_DIEU_CHUYEN", "PHAN_BO", "BAN_GIAO", "PHAN_BO", "DUOC_BAN_GIAO", "PHAN_BO", "DUOC_CAP_PHAT", "PHAN_BO",
                    "CAP_TREN_BAN_GIAO", "PHAN_BO",
                    "TANG", "TANG_TAI_TRO", "DUOC_TANG", "TANG_TAI_TRO", "TAI_TRO", "TANG_TAI_TRO",
                    "XA_HOI_HOA", "TANG_TAI_TRO", "XHH", "TANG_TAI_TRO", "TAI_TRO_XA_HOI_HOA", "TANG_TAI_TRO",
                    "TU_LAM", "TU_LAM", "TU_TAO", "TU_LAM", "TU_CHE", "TU_LAM", "THUA", "KIEM_KE_THUA",
                    "PHAT_HIEN_THUA", "KIEM_KE_THUA"),
            FundingSource.class, pairs(
                    "NSNN", "STATE_BUDGET", "NS", "STATE_BUDGET", "NGAN_SACH_NHA_NUOC", "STATE_BUDGET",
                    "NGAN_SACH_CAP", "STATE_BUDGET", "NGUON_NGAN_SACH", "STATE_BUDGET", "VON_NGAN_SACH", "STATE_BUDGET",
                    "NGAN_SACH_DIA_PHUONG", "STATE_BUDGET", "NGAN_SACH_TINH", "STATE_BUDGET",
                    "NGAN_SACH_HUYEN", "STATE_BUDGET", "NSDP", "STATE_BUDGET",
                    "XA_HOI_HOA", "SPONSORSHIP", "XHH", "SPONSORSHIP", "NGUON_XA_HOI_HOA", "SPONSORSHIP",
                    "VAN_DONG", "SPONSORSHIP", "TAI_TRO", "SPONSORSHIP",
                    "HOC_PHI", "TUITION", "NGUON_HOC_PHI", "TUITION", "THU_SU_NGHIEP", "REVENUE",
                    "NGUON_THU", "REVENUE", "QUY_PTSN", "DEVELOPMENT_FUND", "QUY_PHAT_TRIEN", "DEVELOPMENT_FUND",
                    "CHUA_XAC_DINH", "UNDETERMINED", "KHONG_RO", "UNDETERMINED", "KHAC", "OTHER", "NGUON_KHAC", "OTHER"),
            FacilityCondition.class, pairs(
                    "CON_TOT", "TOT", "MOI", "TOT", "KHA", "BINH_THUONG", "TRUNG_BINH", "BINH_THUONG",
                    "SU_DUNG_DUOC", "BINH_THUONG", "ON_DINH", "BINH_THUONG", "CAN_SUA", "CAN_SUA_CHUA",
                    "HONG_NHE", "CAN_SUA_CHUA", "XUONG_CAP_NHE", "XUONG_CAP", "CU", "XUONG_CAP", "KEM", "XUONG_CAP",
                    "HONG", "HU_HONG_NANG", "HONG_NANG", "HU_HONG_NANG", "HU_HONG", "HU_HONG_NANG",
                    "NGUY_HIEM", "HU_HONG_NANG"),
            RoomUsageStatus.class, pairs(
                    "DANG_DUNG", "DANG_SU_DUNG", "SU_DUNG", "DANG_SU_DUNG", "CO_SU_DUNG", "DANG_SU_DUNG",
                    "HOAT_DONG", "DANG_SU_DUNG", "DANG_HOAT_DONG", "DANG_SU_DUNG",
                    "TRONG", "BO_TRONG", "CHUA_SU_DUNG", "BO_TRONG", "PHONG_TRONG", "BO_TRONG",
                    "SUA_CHUA", "DANG_SUA_CHUA", "DANG_SUA", "DANG_SUA_CHUA", "KHONG_SU_DUNG", "NGUNG_SU_DUNG",
                    "NGUNG_HOAT_DONG", "NGUNG_SU_DUNG"),
            StaffPosition.class, pairs(
                    "HT", "HIEU_TRUONG", "PHT", "PHO_HIEU_TRUONG", "P_HIEU_TRUONG", "PHO_HIEU_TRUONG",
                    "TTCM", "TO_TRUONG", "TO_TRUONG", "TO_TRUONG", "TO_TRUONG_CM", "TO_TRUONG", "TO_PHO", "GIAO_VIEN",
                    "TO_PHO_CHUYEN_MON", "GIAO_VIEN", "GV", "GIAO_VIEN", "GIAO_VIEN_BO_MON", "GIAO_VIEN",
                    "GIAO_VIEN_CHU_NHIEM", "GIAO_VIEN", "GVCN", "GIAO_VIEN", "TONG_PHU_TRACH", "GIAO_VIEN",
                    "NHAN_VIEN_THIET_BI", "CAN_BO_THIET_BI", "CB_THIET_BI", "CAN_BO_THIET_BI",
                    "THIET_BI", "CAN_BO_THIET_BI", "NV_THIET_BI", "CAN_BO_THIET_BI",
                    "THU_VIEN", "NHAN_VIEN_THU_VIEN", "CAN_BO_THU_VIEN", "NHAN_VIEN_THU_VIEN",
                    "NV_THU_VIEN", "NHAN_VIEN_THU_VIEN", "NHAN_VIEN_KE_TOAN", "KE_TOAN", "KE_TOAN_TRUONG", "KE_TOAN",
                    "NHAN_VIEN_VAN_THU", "VAN_THU", "VAN_THU_THU_QUY", "VAN_THU",
                    "NV", "NHAN_VIEN", "BAO_VE", "NHAN_VIEN", "PHUC_VU", "NHAN_VIEN", "Y_TE", "NHAN_VIEN",
                    "NHAN_VIEN_Y_TE", "NHAN_VIEN", "NHAN_VIEN_BAO_VE", "NHAN_VIEN", "NHAN_VIEN_PHUC_VU", "NHAN_VIEN",
                    "THU_QUY", "NHAN_VIEN", "TAP_VU", "NHAN_VIEN", "CAP_DUONG", "NHAN_VIEN"));

    private static Map<String, String> pairs(String... kv) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return Map.copyOf(m);
    }

    private static final Map<EquipmentCondition, String> CONDITION_LABELS = Map.of(
            EquipmentCondition.TOT, "Tốt", EquipmentCondition.TRUNG_BINH, "Trung bình",
            EquipmentCondition.KEM, "Kém");

    /** Viết tắt đơn vị → tên đơn vị trong danh mục (đã chuẩn hoá). */
    private static final Map<String, String> UNIT_ALIASES = Map.of(
            "G", "GAM", "GRAM", "GAM", "ML", "MILILIT", "L", "LIT", "KILOGAM", "KG", "M", "MET", "CHIEC", "CHIEC");

    /** Đổi được giữa hai đơn vị: hệ số nhân để đổi từ đơn vị trái sang đơn vị phải. */
    private static final Map<String, BigDecimal> UNIT_FACTORS = Map.of(
            "KG>GAM", new BigDecimal("1000"), "GAM>KG", new BigDecimal("0.001"),
            "LIT>MILILIT", new BigDecimal("1000"), "MILILIT>LIT", new BigDecimal("0.001"));

    /** Tên bắt đầu bằng những chữ này là dụng cụ, dù có công thức trong tên ("Bộ dụng cụ điện phân CuSO4"). */
    private static final Pattern TOOL_WORDS = Pattern.compile(
            "^(BO|DUNG_CU|MO_HINH|TRANH|MAY|TU|ONG|BINH|COC|LO|GIA|HOP|BANG|THIET_BI|PHAN_MEM|VIDEO|PHIM)(_|$)");
    /** Tên hoá chất không ghi công thức: "Thuốc thử phenolphtalein", "Kali kim loại", "Nước cất". */
    private static final Pattern CHEMICAL_WORDS = Pattern.compile("^(THUOC_THU|DUNG_DICH|HOA_CHAT|AXIT|ACID|NUOC_CAT"
            + "|NUOC_JAVEN|NUOC_GIA_VEN|NUOC_VOI|CON_|ETHANOL|ETANOL|GLUCOZO|SACCAROZO|KALI|NATRI|CANXI|MAGIE|NHOM_"
            + "|BARI|AMONI|MANGAN|IOT|PHENOL|GIAY_DO_PH|DAU_|PARAFIN|VASELIN)");
    private static final Pattern CODE = Pattern.compile("^[A-Za-z0-9._-]+$");
    /** Tên lớp: 6A1, 10 CĐIA, và kiểu tiểu học 1/1, 2/3. */
    private static final Pattern CLASS_CODE = Pattern.compile("^[\\p{L}\\p{N}._-][\\p{L}\\p{N}._ /-]*$");
    /** Một công thức hoá học đứng riêng: NaOH, H2SO4, Ca(OH)2, CaCl2.6H2O, KI. */
    private static final Pattern FORMULA = Pattern.compile("(?<![\\p{L}\\d])((?:[A-Z][a-z]?\\d*|\\((?:[A-Z][a-z]?\\d*)+\\)\\d*)"
            + "(?:[A-Z][a-z]?\\d*|\\((?:[A-Z][a-z]?\\d*)+\\)\\d*|[.·]\\d*(?=[A-Z]))+)(?![\\p{L}\\d])");
    private static final Set<String> ELEMENTS = Set.of("H", "He", "Li", "Be", "B", "C", "N", "O", "F", "Ne", "Na", "Mg",
            "Al", "Si", "P", "S", "Cl", "Ar", "K", "Ca", "Cr", "Mn", "Fe", "Co", "Ni", "Cu", "Zn", "Br", "Ag", "Sn", "I",
            "Ba", "Pb", "Hg", "Sr", "Au", "Pt");
    /** Hai chữ hoa không số thường là viết tắt (HS, GV, CN); chỉ mấy chất này là công thức thật. */
    private static final Set<String> TWO_LETTER = Set.of("KI", "HI", "HF", "KF", "CO", "NO");
    private static final Pattern ELEMENT = Pattern.compile("[A-Z][a-z]?");
    private static final Pattern EXCEL_SERIAL = Pattern.compile("\\d{4,6}(\\.\\d+)?");
    private static final LocalDate EXCEL_EPOCH = LocalDate.of(1899, 12, 30);
    /**
     * Năm học về dạng mã "2026-2027": nhận "2026/2027", "2026 – 2027", "Năm học 2026-2027", "26-27", "2026"
     * (một năm = năm bắt đầu). Không ra được thì {@code null}.
     */
    static String schoolYearKey(String text) {
        Matcher full = Pattern.compile("((?:19|20)\\d{2})\\D{1,5}((?:19|20)\\d{2})").matcher(text);
        if (full.find()) {
            return full.group(1) + "-" + full.group(2);
        }
        Matcher shortForm = Pattern.compile("(?<!\\d)(\\d{2})\\s*[-–—/]\\s*(\\d{2})(?!\\d)").matcher(text);
        if (shortForm.find()) {
            return "20" + shortForm.group(1) + "-20" + shortForm.group(2);
        }
        Matcher one = Pattern.compile("(?<!\\d)((?:19|20)\\d{2})(?!\\d)").matcher(text);
        if (one.find()) {
            int y = Integer.parseInt(one.group(1));
            return y + "-" + (y + 1);
        }
        return null;
    }

    /**
     * Năm học như người dùng đọc và ghi trong tệp — cặp năm "2026-2027" lấy từ tên ("Năm học 2026-2027"), không phải mã
     * do quy tắc sinh mã đặt ("NH006"). Dùng cho danh sách chọn ở ô Năm học.
     */
    static String schoolYearLabel(String code, String name) {
        String key = name == null ? null : schoolYearKey(name);
        if (key == null && code != null) {
            key = schoolYearKey(code);
        }
        return key != null ? key : name != null ? name : code;
    }

    /** Số nguyên kèm chữ trước / sau: "3 tầng", "40 chỗ", "Năm 2015". Nhóm 1 là phần số. */
    private static final Pattern NUMBER_WITH_WORDS =
            Pattern.compile("^(?:\\p{L}[\\p{L}\\s]*\\s)?(-?\\d[\\d.,]*)(?:\\s*\\p{L}[\\p{L}\\s.²]*)?$");
    // Lượng từ chiếm hữu (*+): phần số và khoảng trắng không phải nhả lại, tránh thử lui bậc hai trên ô dài.
    private static final Pattern NUMBER_TAIL = Pattern.compile("^(-?\\d[\\d.,]*+)\\s*+(.*)$");

    /** Một số đọc được từ ô, kèm phần chữ đã bỏ (để cảnh báo) — {@code null} khi không có chữ thừa. */
    record ParsedNumber(BigDecimal value, String droppedWords) {
    }

    /**
     * Đọc số kiểu Việt Nam lẫn kiểu Anh: "1.500.000", "1.500.000,5", "1,500,000.50", "1 500 000", "12,5 m²",
     * "15 triệu", "15tr", "200 nghìn", "1.500.000 đ". Chữ đơn vị tiền / diện tích bỏ lặng lẽ; chữ khác sau số
     * ("10 cái") thì bỏ và trả lại để cảnh báo. Không đọc được → {@code null}.
     */
    static ParsedNumber parseNumber(String raw) {
        String s = raw.strip().toLowerCase(Locale.ROOT).replaceAll("(?<=\\d)\\s+(?=\\d{3}(\\D|$))", "");
        // Không có \s* ở đầu (strip() ngay sau bỏ khoảng trắng còn lại): \s* đầu mẫu khiến replaceAll thử lại ở mọi
        // vị trí trong dãy khoảng trắng, thời gian bậc hai.
        String money = "(vnđ|vnd|đồng|đ|₫|m²|m2)\\.?$";
        s = s.replaceAll(money, "").strip();
        BigDecimal multiplier = BigDecimal.ONE;
        Matcher unit = Pattern.compile("^(.*?\\d)\\s*(tỷ|tỉ|triệu|tr|nghìn|ngàn|ng|k)\\.?$").matcher(s);
        if (unit.matches()) {
            String u = unit.group(2);
            multiplier = u.startsWith("t") && !u.equals("tr") && !u.equals("triệu") ? new BigDecimal("1000000000")
                    : u.equals("tr") || u.equals("triệu") ? new BigDecimal("1000000") : new BigDecimal("1000");
            s = unit.group(1);
        }
        s = s.replaceAll(money, "").strip();
        Matcher m = NUMBER_TAIL.matcher(s);
        if (!m.matches()) {
            return null;
        }
        String np = m.group(1);
        String words = m.group(2).strip();
        if (!words.isEmpty() && (hasAsciiDigit(words) || words.codePoints().noneMatch(Character::isLetter))) {
            return null;
        }
        int dot = np.lastIndexOf('.');
        int comma = np.lastIndexOf(',');
        if (dot >= 0 && comma >= 0) {
            char decimal = dot > comma ? '.' : ',';
            char group = decimal == '.' ? ',' : '.';
            np = np.replace(String.valueOf(group), "").replace(decimal, '.');
        } else if (dot >= 0 || comma >= 0) {
            char sep = dot >= 0 ? '.' : ',';
            long count = np.chars().filter(c -> c == sep).count();
            int after = np.length() - np.lastIndexOf(sep) - 1;
            boolean thousands = count > 1 || (after == 3 && multiplier.compareTo(BigDecimal.ONE) == 0
                    && !np.matches("-?0[.,].*"));
            np = thousands ? np.replace(String.valueOf(sep), "") : np.replace(sep, '.');
        }
        try {
            BigDecimal value = new BigDecimal(np).multiply(multiplier);
            return new ParsedNumber(value, words.isEmpty() ? null : words);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private final JdbcTemplate jdbc;

    public OnboardingValidator(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ kiểm cả lô

    public Map<Long, Result> validate(long schoolId, List<Staged> rows) {
        Context ctx = new Context(schoolId);
        // Danh sách học sinh chỉ tài khoản của trường ghi được (304) — lô do Sở mở thì dòng học sinh không ghi.
        boolean studentsAllowed = CurrentUser.has(STUDENTS_WRITE);
        // Trường đã khoá khai thiết bị ban đầu (chốt số dư đầu kỳ): dòng thiết bị không ghi nữa, nhưng không chặn cả lô —
        // phòng, cán bộ, lớp vẫn ghi được. Thiết bị mới vào sổ qua phiếu ghi tăng.
        boolean locked = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM school_opening_balances WHERE school_id = ?)", Boolean.class, schoolId));
        Map<Long, Result> results = new LinkedHashMap<>();
        Map<OnboardingSheet, List<Staged>> bySheet = new LinkedHashMap<>();
        for (OnboardingSheet s : OnboardingSheet.values()) {
            bySheet.put(s, new ArrayList<>());
        }
        rows.forEach(r -> bySheet.get(r.sheet()).add(r));

        // Mã của từng trang trong lô (bỏ dòng đã bỏ qua) — để trang sau tra tới, và để bắt trùng.
        for (OnboardingSheet s : OnboardingSheet.values()) {
            // Thiết bị không có mã do trường đặt; mã học sinh chỉ duy nhất trong một lớp (gom riêng ở dưới).
            if (s.equipment() || s == OnboardingSheet.STUDENT) {
                continue;
            }
            for (Staged r : bySheet.get(s)) {
                if (!r.skipped()) {
                    String key = s == OnboardingSheet.CLASS ? classKey(r.data()) : upper(text(r.data(), "code"));
                    if (key != null) {
                        ctx.batchCodes.computeIfAbsent(s, k -> new LinkedHashMap<>())
                                .computeIfAbsent(key, k -> new ArrayList<>()).add(r.rowNo());
                    }
                }
            }
        }
        // Năm học của từng tên lớp trong trang Lớp học — trang Học sinh chỉ ghi tên lớp, năm học suy ra từ đây.
        for (Staged r : bySheet.get(OnboardingSheet.CLASS)) {
            String code = text(r.data(), "code");
            String yearText = text(r.data(), "year");
            if (r.skipped() || code == null || yearText == null) {
                continue;
            }
            String key = schoolYearKey(yearText);
            Long year = key != null ? ctx.years.get(key) : ctx.years.get(upper(yearText.replaceAll("\\s", "")));
            if (year != null) {
                ctx.batchClassYears.computeIfAbsent(upper(code), k -> new LinkedHashSet<>()).add(year);
            }
        }
        // Mã học sinh trong cùng lớp — trùng là lỗi; hai lớp khác nhau cùng một mã thì không sao.
        for (Staged r : bySheet.get(OnboardingSheet.STUDENT)) {
            String code = text(r.data(), "code");
            String cls = text(r.data(), "class");
            if (!r.skipped() && code != null && cls != null) {
                ctx.batchStudents.computeIfAbsent(upper(cls) + "|" + upper(code), k -> new ArrayList<>()).add(r.rowNo());
            }
        }
        // Tên phòng trong cùng khối nhà — bước ghi (`RoomService.requireNameFree`) từ chối trùng, nên bắt ngay ở đây.
        for (Staged r : bySheet.get(OnboardingSheet.ROOM)) {
            String name = text(r.data(), "name");
            if (!r.skipped() && name != null) {
                ctx.batchRoomNames.computeIfAbsent(roomNameKey(text(r.data(), "building"), name), k -> new ArrayList<>())
                        .add(r.rowNo());
            }
        }
        // Số serial trong hai trang thiết bị — trùng giữa hai dòng của lô cũng là lỗi.
        for (Staged r : concat(bySheet.get(OnboardingSheet.EQUIPMENT), bySheet.get(OnboardingSheet.EQUIPMENT_OUTSIDE))) {
            String serial = serialKey(text(r.data(), "serial"));
            if (!r.skipped() && serial != null) {
                ctx.batchSerials.computeIfAbsent(serial, k -> new ArrayList<>()).add(r.rowNo());
            }
        }
        int campusCount = ctx.existing(OnboardingSheet.CAMPUS).size()
                + ctx.batchCodes.getOrDefault(OnboardingSheet.CAMPUS, Map.of()).size();
        ctx.onlyCampus = campusCount == 1
                ? ctx.batchCodes.getOrDefault(OnboardingSheet.CAMPUS, Map.of()).keySet().stream().findFirst()
                        .orElse(ctx.existing(OnboardingSheet.CAMPUS).keySet().stream().findFirst().orElse(null))
                : null;

        for (OnboardingSheet s : OnboardingSheet.values()) {
            for (Staged r : bySheet.get(s)) {
                if (r.skipped()) {
                    results.put(r.id(), new Result(SKIPPED, List.of(), Map.of(), null));
                    continue;
                }
                if (locked && s.equipment()) {
                    results.put(r.id(), new Result(SKIPPED, List.of(new Message("warning", null, EQUIPMENT_LOCKED)),
                            Map.of(), null));
                    continue;
                }
                if (s == OnboardingSheet.STUDENT && !studentsAllowed) {
                    results.put(r.id(), new Result(SKIPPED, List.of(new Message("warning", null, STUDENTS_SCHOOL_ONLY)),
                            Map.of(), null));
                    continue;
                }
                Row row = new Row(r, ctx);
                Object payload = switch (s) {
                    case CAMPUS -> campus(row);
                    case STAFF -> staff(row);
                    case BUILDING -> building(row);
                    case ROOM -> room(row);
                    case CLASS -> schoolClass(row);
                    case STUDENT -> student(row);
                    case EQUIPMENT, EQUIPMENT_OUTSIDE -> equipment(row);
                };
                results.put(r.id(), row.result(payload));
            }
        }
        classSizes(bySheet.get(OnboardingSheet.CLASS), results, ctx);
        primaryCampus(bySheet.get(OnboardingSheet.CAMPUS), results, ctx);
        crossRows(bySheet, results, ctx);
        codeCapacity(results, ctx);
        return results;
    }

    // ------------------------------------------------------------------ từng trang

    private CampusRow campus(Row r) {
        String code = r.code("code", "Mã cơ sở");
        String name = r.name("name", "Tên cơ sở");
        String address = r.text("address", 500);
        if (address == null) {
            r.warn("address", "Chưa có địa chỉ");
        }
        String phone = r.ruled("phone", "Số điện thoại", FieldRule.PHONE);
        Boolean primary = r.yesNo("primary", "Cơ sở chính");
        r.existsIn(OnboardingSheet.CAMPUS, code);
        return new CampusRow(code, name, address, phone, Boolean.TRUE.equals(primary), r.text("note", 500));
    }

    private StaffRow staff(Row r) {
        String code = r.code("code", "Mã cán bộ");
        // Cùng trần với form cán bộ (`StaffRequest`): mã 20, họ tên 2–50.
        r.length("code", "Mã cán bộ", code, 0, 20);
        String name = r.required("name", "Họ và tên", 255);
        if (r.check("name", "Họ và tên", FieldRule.PERSON_NAME, name)) {
            r.length("name", "Họ và tên", name, 2, 50);
        }
        StaffPosition position = r.choice("position", "Chức vụ", StaffPosition.values(), StaffPosition::label);
        // Chức vụ lãnh đạo cần quyền riêng (`155`, `StaffService.requireMayAssignPosition`). Cán bộ thiết bị đổ dữ liệu
        // không có quyền đó: tạo cán bộ với chức vụ trống thay vì để cả lô đổ ở bước ghi. Chữ trong ô giữ nguyên —
        // người có quyền kiểm lại / ghi thì chức vụ được giữ.
        if ((position == StaffPosition.HIEU_TRUONG || position == StaffPosition.PHO_HIEU_TRUONG)
                && CurrentUser.id().isPresent() && !CurrentUser.has("staff:assign_leadership")) {
            r.warn("position", "Chức vụ " + position.label() + " sẽ để trống vì bạn không có quyền đặt. Lãnh đạo trường đặt lại sau");
            position = null;
        }
        StaffType type = null;
        String typeText = r.text("type", 50);
        if (typeText != null) {
            String t = fold(typeText);
            type = t.startsWith("GIAO_VIEN") ? StaffType.TEACHER
                    : t.startsWith("CAN_BO") || t.startsWith("NHAN_VIEN") ? StaffType.STAFF : null;
            if (type == null) {
                r.error("type", "Loại phải là Giáo viên hoặc Cán bộ");
            }
        }
        if (type == null) {
            type = position == StaffPosition.GIAO_VIEN || position == StaffPosition.TO_TRUONG
                    || (position == null && r.text("mainSubject", 255) != null) ? StaffType.TEACHER : StaffType.STAFF;
        }
        // Cùng luật với màn cán bộ (`StaffService.requireTypeMatchesPosition`, `requireNoTeachingSubjects`), báo ngay
        // ở vùng chờ thay vì đổ ở bước ghi.
        if (position != null && position != StaffPosition.HIEU_TRUONG && position != StaffPosition.PHO_HIEU_TRUONG) {
            boolean teaching = position == StaffPosition.GIAO_VIEN || position == StaffPosition.TO_TRUONG;
            if (teaching && type != StaffType.TEACHER) {
                r.error("position", "Chức vụ " + position.label() + " chỉ dành cho Giáo viên — đổi loại hoặc ghi chức vụ Khác");
            } else if (!teaching && type == StaffType.TEACHER) {
                r.error("position", "Giáo viên không mang chức vụ " + position.label() + " — đổi loại thành Cán bộ hoặc đổi chức vụ");
            }
        }
        Long main = r.subject("mainSubject", "Môn chính");
        List<Long> subjects = new ArrayList<>();
        String list = r.text("subjects", 500);
        if (list != null) {
            for (String part : list.split("[;,]")) {
                Long id = r.subjectName("subjects", part.trim());
                if (id != null && !subjects.contains(id)) {
                    subjects.add(id);
                }
            }
        }
        if (main != null && !subjects.contains(main)) {
            subjects.add(0, main);
        }
        if (type != StaffType.TEACHER && !subjects.isEmpty()) {
            r.error("subjects", "Cán bộ không mang môn giảng dạy — đổi loại thành Giáo viên hoặc xoá môn");
        }
        String phone = r.ruled("phone", "Số điện thoại", FieldRule.PHONE);
        String email = r.ruled("email", "Email", FieldRule.EMAIL);
        String team = r.text("team", 255);
        if (team != null) {
            r.resolved.put("team", team);
        }
        r.existsIn(OnboardingSheet.STAFF, code);
        return new StaffRow(code, name, type, position, team, main, subjects, r.text("department", 255), phone, email,
                r.text("note", 500));
    }

    private BuildingRow building(Row r) {
        String code = r.code("code", "Mã khối nhà");
        String name = r.name("name", "Tên khối nhà");
        String campus = r.text("campus", 64);
        if (campus == null) {
            campus = r.ctx.onlyCampus;
            if (campus == null) {
                r.error("campus", "Ghi mã cơ sở — trường có nhiều cơ sở (hoặc chưa có cơ sở nào ở trang Cơ sở)");
            }
        } else {
            r.reference("campus", OnboardingSheet.CAMPUS, campus, "cơ sở");
        }
        // Cùng luật form khối nhà (`BuildingRequest`, `BuildingService.requireProfile`).
        Integer floors = r.integer("floors", "Số tầng", 1, 50);
        if (floors == null && r.text("floors", 20) == null) {
            r.error("floors", "Thiếu số tầng");
        }
        Integer year = r.integer("year", "Năm đưa vào sử dụng", 1900, LocalDate.now(VIETNAM).getYear());
        BigDecimal area = r.number("area", "Diện tích sàn");
        if (area != null && r.numberRule("area", "Diện tích sàn", NumberRule.AREA, area) && area.signum() <= 0) {
            r.error("area", "Diện tích sàn phải lớn hơn 0");
        }
        FacilityCondition condition = r.choice("condition", "Hiện trạng", FacilityCondition.values(), null);
        String manager = r.reference("manager", OnboardingSheet.STAFF, r.text("manager", 64), "cán bộ");
        if (floors != null) {
            r.ctx.floors.put(upper(code), floors);
        }
        r.existsIn(OnboardingSheet.BUILDING, code);
        return new BuildingRow(code, name, upper(campus), floors, year, area, condition, manager,
                r.text("note", 500));
    }

    private RoomRow room(Row r) {
        String code = r.code("code", "Mã phòng");
        String name = r.name("name", "Tên phòng");
        // Trần riêng của phòng (`RoomService.MAX_CODE`, `MAX_NAME`) — hẹp hơn trần chung của ô mã, ô tên.
        r.length("code", "Mã phòng", code, 0, RoomService.MAX_CODE);
        r.length("name", "Tên phòng", name, 0, RoomService.MAX_NAME);
        // Khối nhà, tầng không bắt buộc: sân, cổng, khu vệ sinh, khu để xe… không thuộc khối nhà nào (201).
        String building = r.reference("building", OnboardingSheet.BUILDING, r.text("building", 64), "khối nhà");
        String floor = r.text("floor", 50);
        if (floor != null && r.text("building", 64) == null) {
            r.error("building", "Có tầng thì phải ghi khối nhà");
        } else if (floor != null && (!floor.matches("\\d{1,4}") || Integer.parseInt(floor) < 1)) {
            // Cùng luật `RoomService`: tầng là số nguyên từ 1.
            r.error("floor", "Tầng là số nguyên từ 1: \"" + floor + "\"");
        } else if (floor != null && building != null) {
            Integer max = r.ctx.floors.get(building);
            if (max != null && Integer.parseInt(floor) > max) {
                r.error("floor", "Tầng " + floor + " vượt số tầng của khối nhà (" + max + ")");
            }
        }
        Long roomType = null;
        String typeText = r.text("roomType", 100);
        if (typeText == null) {
            r.error("roomType", "Thiếu loại phòng");
        } else {
            roomType = r.ctx.roomTypes.get(fold(typeText));
            if (roomType == null) {
                roomType = legacyRoomType(r.ctx, typeText, r.text("subject", 255));
            }
            if (roomType == null) {
                r.error("roomType", "Không có loại phòng \"" + typeText + "\"");
            }
        }
        Long subject = r.subject("subject", "Môn");
        if (subject == null && roomType != null && roomType.equals(r.ctx.roomTypes.get("PHONG_BO_MON"))
                && r.text("subject", 255) == null) {
            r.warn("subject", "Phòng bộ môn chưa ghi môn — không tính được định mức theo phòng học bộ môn");
        }
        if (subject != null) {
            r.ctx.roomSubjects.put(upper(code), subject);
        }
        BigDecimal area = r.number("area", "Diện tích");
        // Cùng luật `RoomService.requirePositive`: lớn hơn 0, không quá trần (quá thì thường gõ nhầm đơn vị).
        if (area != null && r.numberRule("area", "Diện tích", NumberRule.AREA, area)) {
            if (area.signum() <= 0) {
                r.error("area", "Diện tích phải lớn hơn 0");
            } else if (area.compareTo(RoomService.MAX_AREA) > 0) {
                r.error("area", "Diện tích tối đa 10.000 m² — kiểm tra lại đơn vị");
            }
        }
        Integer capacity = r.integer("capacity", "Sức chứa", 1, RoomService.MAX_CAPACITY);
        // Cùng luật với bước ghi (RoomService.requireArea): khu vực, công trình không gắn khối nhà, tầng, sức chứa, môn —
        // báo ngay ở bước kiểm, không để qua rồi mới đổ lúc ghi.
        if (roomType != null && r.ctx.areaTypes.contains(roomType)) {
            List<String> bad = new ArrayList<>();
            String field = null;
            for (String[] f : new String[][] {{"building", "khối nhà"}, {"floor", "tầng"}, {"capacity", "sức chứa"},
                    {"subject", "môn"}}) {
                if (r.text(f[0], 255) != null) {
                    bad.add(f[1]);
                    field = field == null ? f[0] : field;
                }
            }
            if (!bad.isEmpty()) {
                r.error(field, "Khu vực, công trình (" + typeText + ") không gắn " + String.join(", ", bad)
                        + " — bỏ trống các ô này");
            }
        }
        FacilityCondition condition = r.choice("condition", "Hiện trạng", FacilityCondition.values(), null);
        RoomUsageStatus usage = r.choice("usage", "Tình trạng sử dụng", RoomUsageStatus.values(), null);
        String manager = r.reference("manager", OnboardingSheet.STAFF, r.text("manager", 64), "cán bộ");
        roomNameFree(r, code, name, r.text("building", 64));
        r.existsIn(OnboardingSheet.ROOM, code);
        return new RoomRow(code, name, building, floor, roomType, subject, area, capacity, condition, usage, manager,
                r.text("unit", 255), r.text("note", 500),
                r.choice("structure", "Kết cấu", FacilityStructure.values(), FacilityStructure::label));
    }

    /**
     * Cùng luật với màn phòng (`RoomService.requireNameFree`): trong một khối nhà (hoặc trong nhóm chưa gắn khối nhà)
     * không có hai phòng cùng tên, không phân biệt hoa thường. Trùng trong tệp hay trùng phòng đã có đều báo lỗi ở
     * đây, để không qua được bước kiểm rồi mới đổ ở bước ghi.
     */
    private void roomNameFree(Row r, String code, String name, String building) {
        if (name == null) {
            return;
        }
        String key = roomNameKey(building, name);
        String where = building == null ? "trong nhóm chưa gắn khối nhà" : "trong khối nhà " + upper(building);
        List<Integer> same = r.ctx.batchRoomNames.getOrDefault(key, List.of());
        if (same.size() > 1) {
            r.error("name", "Tên phòng \"" + name + "\" bị trùng " + where + " (dòng " + join(same)
                    + "). Mỗi phòng trong một khối nhà cần một tên riêng, ví dụ thêm số phòng: \"" + name + " "
                    + (code == null ? "1" : code) + "\"");
            return;
        }
        String other = r.ctx.roomNames().get(key);
        if (other != null && (code == null || !other.equals(upper(code)))) {
            r.error("name", "Trường đã có phòng " + other + " tên \"" + name + "\" " + where
                    + ". Đặt tên khác cho phòng này, hoặc ghi đúng mã " + other + " nếu là cùng một phòng");
        }
    }

    private static String roomNameKey(String building, String name) {
        String b = upper(building);
        return (b == null ? "" : b) + "|" + name.trim().toLowerCase(Locale.ROOT);
    }

    private ClassRow schoolClass(Row r) {
        String code = r.required("code", "Mã lớp", 64);
        if (code != null && !CLASS_CODE.matcher(code).matches()) {
            r.error("code", "Tên lớp chỉ gồm chữ, số, khoảng trắng và . _ - /");
        }
        Long grade = null;
        String gradeText = r.text("grade", 50);
        if (gradeText == null) {
            // Không ghi khối: suy từ tên lớp "6A1" → Lớp 6.
            Matcher lead = code == null ? null : Pattern.compile("^(\\d{1,2})\\D.*").matcher(code);
            grade = lead != null && lead.matches() ? r.ctx.grades.get("LOP_" + Integer.parseInt(lead.group(1))) : null;
            if (grade == null) {
                r.error("grade", "Thiếu khối lớp");
            } else {
                r.warn("grade", "Suy từ tên lớp: Lớp " + Integer.parseInt(lead.group(1)));
            }
        } else {
            grade = r.ctx.grades.get(fold(gradeText));
            if (grade == null) {
                // "6", "Khối 6", "K6", "Lớp 6 (THCS)" → Lớp 6.
                Matcher n = Pattern.compile("^(?:KHOI|LOP|K|L)?_?(\\d{1,2})(?:_.*)?$")
                        .matcher(fold(gradeText).replaceAll("(?:^_)|(?:_$)", ""));
                grade = n.matches() ? r.ctx.grades.get("LOP_" + Integer.parseInt(n.group(1))) : null;
                if (grade != null) {
                    r.resolved.put("grade", "Lớp " + Integer.parseInt(n.group(1)));
                }
            }
            if (grade == null) {
                r.error("grade", "Không có khối lớp \"" + gradeText + "\"");
            }
        }
        // Tên lớp mở đầu bằng số (7A1) phải là số của khối — cùng luật form lớp.
        Matcher leading = code == null ? null : Pattern.compile("^(\\d{1,2})[A-Za-z]").matcher(code.trim());
        Integer gradeNo = grade == null ? null : r.ctx.gradeNumbers.get(grade);
        if (gradeNo != null && leading != null && leading.find() && Integer.parseInt(leading.group(1)) != gradeNo) {
            r.error("code", "Tên lớp " + code.trim() + " không khớp khối " + r.ctx.gradeNames.get(grade));
        }
        Long year = null;
        String yearText = r.text("year", 30);
        if (yearText == null) {
            r.error("year", "Thiếu năm học");
        } else {
            String key = schoolYearKey(yearText);
            year = key == null ? null : r.ctx.years.get(key);
            boolean byCode = false;
            if (year == null && key == null) {
                // Ghi mã năm học ("NH006") — vẫn nhận, nhưng hiện cặp năm cho dễ đọc.
                year = r.ctx.years.get(upper(yearText.replaceAll("\\s", "")));
                key = year == null ? null : r.ctx.yearLabels.get(year);
                byCode = year != null;
            }
            if (year == null) {
                r.error("year", "Không có năm học \"" + yearText + "\". Ghi cặp năm, ví dụ 2026-2027");
            } else if (!key.equals(yearText.replaceAll("\\s", ""))) {
                r.resolved.put("year", key);
                if (!byCode && !yearText.matches(".*\\d{2}\\D+\\d{2}.*")) {
                    r.warn("year", "Chỉ có một năm — hiểu là năm học " + key);
                }
            }
        }
        Integer students = r.integer("students", "Sĩ số", 0, 200);
        if (students == null && r.text("students", 10) == null) {
            r.error("students", "Thiếu sĩ số");
        }
        String teacher = r.reference("teacher", OnboardingSheet.STAFF, r.text("teacher", 64), "cán bộ");
        String room = r.reference("room", OnboardingSheet.ROOM, r.text("room", 64), "phòng");
        r.existsIn(OnboardingSheet.CLASS, classKey(r.staged.data()));
        return new ClassRow(code, grade, year, students, teacher, room, r.text("note", 500));
    }

    /** Ngày đủ ba phần ngày / tháng / năm bốn chữ số — kiểm ngày có thật (31/02 không được hiểu thành 28/02). */
    private static final Pattern DAY_MONTH_YEAR = Pattern.compile("(\\d{1,2})[/.-](\\d{1,2})[/.-]((?:19|20)\\d{2})");

    private StudentRow student(Row r) {
        String code = r.required("code", "Mã học sinh", 64);
        if (code != null && !CODE.matcher(code).matches()) {
            r.error("code", "Mã học sinh chỉ gồm chữ không dấu, số, dấu chấm, gạch dưới, gạch nối — không dấu cách");
        }
        String name = r.required("name", "Họ và tên", FieldRule.PERSON_NAME.max());
        if (name != null && r.check("name", "Họ và tên", FieldRule.PERSON_NAME, name)) {
            r.length("name", "Họ và tên", name, 2, FieldRule.PERSON_NAME.max());
        }
        String classCode = r.required("class", "Lớp", 64);
        Long year = null;
        if (classCode != null) {
            // Lớp trong trang Lớp học của tệp trước, rồi lớp đã có trên hệ thống. Một tên lớp ở nhiều năm học: năm
            // hiện hành, không có thì năm mới nhất.
            Set<Long> inBatch = r.ctx.batchClassYears.get(upper(classCode));
            Set<Long> inDb = r.ctx.dbClassYears().get(upper(classCode));
            year = inBatch != null ? r.ctx.pickYear(inBatch) : inDb != null ? r.ctx.pickYear(inDb) : null;
            if (year == null) {
                r.error("class", "Không có lớp \"" + classCode + "\" ở trang Lớp học hay trên hệ thống");
            } else {
                r.resolved.put("class", classCode + " · năm học " + r.ctx.yearLabels.get(year));
            }
            if (code != null) {
                List<Integer> rows = r.ctx.batchStudents.getOrDefault(upper(classCode) + "|" + upper(code), List.of());
                if (rows.size() > 1) {
                    r.error("code", "Mã \"" + code + "\" lặp lại trong lớp " + classCode + " ở các dòng " + join(rows));
                }
            }
        }
        LocalDate birthDate = birthDate(r);
        StudentGender gender = gender(r);
        if (year != null && code != null) {
            Long classId = r.ctx.dbClassIds().get(upper(classCode) + "|" + year);
            if (classId != null && r.ctx.dbStudents().contains(classId + "|" + upper(code))) {
                r.exists = true;
                r.warn("code", "Đã có trên hệ thống — dòng này không tạo lại");
            }
            if (r.messages.stream().noneMatch(m -> "error".equals(m.level()))) {
                r.ctx.studentCounts.merge(upper(classCode) + "|" + year, 1, Integer::sum);
            }
        }
        return new StudentRow(code, name, classCode, year, birthDate, gender, r.text("note", 500));
    }

    /** Ngày sinh: dd/mm/yyyy (và các cách ghi ngày khác mà trang Thiết bị nhận); ngày không có thật, sau hôm nay là lỗi. */
    private static LocalDate birthDate(Row r) {
        String v = r.text("birthDate", 40);
        if (v == null) {
            return null;
        }
        Matcher dmy = DAY_MONTH_YEAR.matcher(v.contains(":") ? v.split("[ T]")[0] : v);
        if (dmy.matches()) {
            // Kiểm ngày có thật bằng YearMonth (trả true / false) thay vì gọi LocalDate.of chỉ để chờ ngoại lệ.
            int day = Integer.parseInt(dmy.group(1));
            int month = Integer.parseInt(dmy.group(2));
            int year = Integer.parseInt(dmy.group(3));
            if (month < 1 || month > 12 || !java.time.YearMonth.of(year, month).isValidDay(day)) {
                r.error("birthDate", "Ngày sinh không có thật: \"" + v + "\" (dd/mm/yyyy)");
                return null;
            }
        }
        LocalDate d = r.date("birthDate", "Ngày sinh");
        String problem = d == null ? null : DateRule.PAST_OR_TODAY.violation(d);
        if (problem != null) {
            r.error("birthDate", "Ngày sinh " + problem);
            return null;
        }
        // Cùng luật form học sinh: tuổi 3–25.
        String age = StudentService.birthDateViolation(d);
        if (age != null) {
            r.error("birthDate", age);
            return null;
        }
        return d;
    }

    private static StudentGender gender(Row r) {
        String v = r.text("gender", 20);
        if (v == null) {
            return null;
        }
        String f = fold(v).replaceAll("(?:^_)|(?:_$)", "");
        if (Set.of("NAM", "TRAI", "M", "MALE", "BE_TRAI").contains(f)) {
            return StudentGender.MALE;
        }
        if (Set.of("NU", "GAI", "F", "FEMALE", "BE_GAI").contains(f)) {
            return StudentGender.FEMALE;
        }
        r.error("gender", "Giới tính ghi Nam hoặc Nữ: \"" + v + "\"");
        return null;
    }

    /**
     * Lớp có học sinh trong trang Học sinh mà Sĩ số ghi khác số học sinh đó: nhắc (không chặn) — ghi xong sĩ số tự đếm
     * từ danh sách học sinh.
     */
    private static void classSizes(List<Staged> classes, Map<Long, Result> results, Context ctx) {
        for (Staged s : classes) {
            Result r = results.get(s.id());
            if (r == null || !(r.payload() instanceof ClassRow c) || c.code() == null || c.year() == null) {
                continue;
            }
            Integer listed = ctx.studentCounts.get(upper(c.code()) + "|" + c.year());
            if (listed == null || listed.equals(c.students())) {
                continue;
            }
            List<Message> messages = new ArrayList<>(r.messages());
            messages.add(new Message("warning", "students", "Trang Học sinh có " + listed + " học sinh của lớp này — "
                    + "ghi xong sĩ số tự đếm là " + listed));
            String base = EXISTS.equals(r.status()) ? EXISTS : OK;
            results.put(s.id(), new Result(statusOf(messages, base), messages, r.resolved(), r.payload()));
        }
    }

    /** "1- Khảo sát…", "1. Bộ…": tên bắt đầu bằng số thứ tự. */
    private static final Pattern NUMBERED = Pattern.compile("^\\d{1,2}\\s*[-.)]\\s*\\S");
    /** "…rơi tự do2- Chuyển động…", "…không đổi1. Đo…": mục đánh số dính vào giữa tên (mất dấu xuống dòng khi dán). */
    private static final Pattern GLUED_ITEM = Pattern.compile("[\\p{L}.,;)]\\s*\\d{1,2}\\s*[-.]\\s*\\p{Lu}");
    /** Dài hơn mức này thường là đoạn mô tả / danh sách bài thí nghiệm, không phải tên thiết bị. */
    private static final int LONG_NAME = 150;

    /**
     * Tên hợp lệ nhưng trông như danh sách bài thí nghiệm chép từ sổ cũ: chỉ nhắc (không chặn) để trường sửa tệp —
     * mỗi thiết bị một dòng, tên là tên thiết bị.
     */
    private static void equipmentNameHints(Row r, String name) {
        if (name == null) {
            return;
        }
        if (GLUED_ITEM.matcher(name).find()) {
            r.warn("name", "Tên gộp nhiều mục đánh số — mỗi thiết bị một dòng, tên là tên thiết bị");
        } else if (NUMBERED.matcher(name).find()) {
            r.warn("name", "Tên bắt đầu bằng số thứ tự — bỏ số ở đầu");
        }
        if (name.length() > LONG_NAME) {
            r.warn("name", "Tên dài " + name.length() + " ký tự — kiểm tra lại, tên nên là tên thiết bị, không phải mô tả");
        }
    }

    private static List<Staged> concat(List<Staged> a, List<Staged> b) {
        List<Staged> out = new ArrayList<>(a);
        out.addAll(b);
        return out;
    }

    private EquipmentRow equipment(Row r) {
        Context ctx = r.ctx;
        String name = r.name("name", "Tên thiết bị");
        // Cùng trần form thiết bị (`EquipmentRequest`): tên 2–200 ký tự.
        r.length("name", "Tên thiết bị", name, 2, 200);
        equipmentNameHints(r, name);
        String cell = r.text("catalog", 64);
        String legacy = r.text("legacy", 64);
        // Mã cũ ghi tay ở cột Mã cũ (khác mã phần mềm cũ ở cột Mã DM, là mã của cả loại thiết bị).
        boolean legacyTyped = legacy != null;
        if (r.staged.sheet() == OnboardingSheet.EQUIPMENT_OUTSIDE && r.text("subject", 255) == null) {
            r.error("subject", "Ghi môn của thiết bị — dùng cho mọi môn thì ghi Dùng chung");
        }
        String room = r.reference("room", OnboardingSheet.ROOM, r.text("room", 64), "phòng");
        Long roomSubject = room == null ? null : ctx.roomSubjects.get(room);

        // Ghép với danh mục, lần lượt: mã của danh mục → mã đã học (MISA…) → tên → công thức hoá học.
        Catalog catalog = null;
        String method = null;
        if (cell != null) {
            catalog = ctx.byCode.get(upper(cell));
            if (catalog != null && !catalog.official() && !Long.valueOf(ctx.schoolId).equals(catalog.owner())) {
                catalog = null;
            }
            method = catalog != null ? "code" : null;
            if (catalog == null && ctx.aliases.containsKey(upper(cell))) {
                catalog = ctx.byId.get(ctx.aliases.get(upper(cell)));
                method = catalog != null ? "alias" : null;
            }
        }
        if (catalog == null && name != null) {
            List<Catalog> sameName = ctx.byName.getOrDefault(norm(name), List.of());
            if (!sameName.isEmpty()) {
                // Cùng tên ở nhiều môn (máy chiếu, bảng…): chọn thiết bị của môn phòng đang đặt, không có thì cái đầu.
                List<Catalog> bySubject = roomSubject == null ? List.of()
                        : sameName.stream().filter(c -> roomSubject.equals(c.subject())).toList();
                catalog = bySubject.size() == 1 ? bySubject.get(0) : sameName.get(0);
                method = catalog.official() ? "name" : "own";
                if (sameName.size() > 1 && bySubject.size() != 1) {
                    r.warn("catalog", "Danh mục có " + sameName.size() + " thiết bị cùng tên này, hệ thống đã chọn "
                            + catalog.code() + " — nếu chọn sai thì ghi đúng mã ở cột Mã DM thiết bị");
                }
            }
        }
        List<String> formulas = name == null ? List.of() : formulas(name);
        if (catalog == null && !formulas.isEmpty()) {
            for (String f : formulas) {
                List<Catalog> hits = ctx.byFormula.getOrDefault(f, List.of());
                if (hits.size() == 1) {
                    catalog = hits.get(0);
                    method = "formula";
                    break;
                }
            }
        }

        // Cấp học của trường không có, cấp khác có cùng tên: dùng thiết bị đó (Sở không cho trường tạo trùng tên
        // với danh mục), và nói rõ vì định mức của cấp học không đếm nó.
        if (catalog == null && name != null && ctx.otherLevelByName.containsKey(norm(name))) {
            catalog = ctx.otherLevelByName.get(norm(name)).get(0);
            method = "other-level";
            r.warn("catalog", "Chỉ có trong danh mục của cấp học khác (" + catalog.code()
                    + ") — thiết bị không tính vào định mức của trường");
        }

        // Mã ở cột "Mã DM thiết bị" không phải mã danh mục (mã MISA…) thì giữ làm mã cũ.
        String aliasCode = null;
        if (cell != null && !"code".equals(method)) {
            aliasCode = cell;
            if (legacy == null) {
                legacy = cell;
            }
        }
        // Nhập lại cùng tệp: mã cũ đã thành `legacy_code` của thiết bị trường → dòng đã có, không tạo lại. Thiếu bước
        // này thì thiết bị không có serial (máy tính, bàn ghế…) bị tạo trùng mỗi lần ghi.
        if (legacy != null && ctx.existing(OnboardingSheet.EQUIPMENT).containsKey(upper(legacy))) {
            r.exists = true;
            r.warn("legacy", "Đã có trên hệ thống (mã cũ " + legacy + ") — dòng này không tạo lại");
        }

        BigDecimal quantity = r.number("quantity", "Số lượng");
        if (quantity == null) {
            if (r.text("quantity", 40) == null) {
                quantity = BigDecimal.ONE;
            }
        } else if (quantity.signum() <= 0) {
            r.error("quantity", "Số lượng phải lớn hơn 0 — không còn thì bỏ dòng này");
        }
        Unit unit = null;
        String unitText = r.text("unit", 50);
        if (unitText != null) {
            unit = ctx.unit(unitText);
            if (unit == null) {
                r.error("unit", "Không có đơn vị tính \"" + unitText + "\" trong danh mục");
            }
        }

        NewItem newItem = null;
        boolean bulk;
        if (catalog != null) {
            bulk = catalog.bulk();
            r.resolved.put("catalogId", catalog.id());
            r.resolved.put("catalogCode", catalog.code());
            r.resolved.put("catalogName", catalog.name());
            r.resolved.put("match", method);
            Unit catalogUnit = catalog.unit() == null ? null : ctx.unitsById.get(catalog.unit());
            if (catalogUnit != null) {
                r.resolved.put("unit", catalogUnit.name());
            }
            if (bulk && quantity != null && quantity.signum() > 0) {
                if (unit != null && catalogUnit != null && !unit.id().equals(catalogUnit.id())) {
                    BigDecimal factor = UNIT_FACTORS.get(unit.key() + ">" + catalogUnit.key());
                    if (factor == null) {
                        r.error("unit", "Danh mục tính thiết bị này theo " + catalogUnit.name()
                                + " — đổi số lượng sang " + catalogUnit.name() + " (hoặc bỏ trống cột đơn vị)");
                    } else {
                        quantity = quantity.multiply(factor).stripTrailingZeros();
                        r.warn("quantity", "Danh mục tính bằng " + catalogUnit.name() + " nên đã đổi " + unitText + " sang "
                                + catalogUnit.name() + ": "
                                + quantity.toPlainString());
                    }
                } else if (unit == null && catalogUnit != null) {
                    r.warn("unit", "Số lượng hiểu theo đơn vị của danh mục: " + catalogUnit.name());
                }
                if (quantity.stripTrailingZeros().scale() > 0 && catalogUnit != null && !catalogUnit.fraction()) {
                    r.error("quantity", "Đơn vị " + catalogUnit.name() + " không ghi số lẻ");
                }
            }
        } else if (name != null) {
            // Ngoài danh mục: có công thức hoá học hoặc đơn vị đo lường thì là hoá chất / vật tư (một hồ sơ mang
            // số lượng), còn lại là thiết bị bền.
            boolean chemical = (!formulas.isEmpty() || chemicalName(name)) && !TOOL_WORDS.matcher(fold(name)).find();
            String tracking = r.text("tracking", 30);
            if (tracking == null) {
                bulk = chemical || (unit != null && (unit.fraction() || PACK_UNITS.contains(unit.key())));
            } else {
                String t = fold(tracking);
                bulk = t.equals("THEO_LO") || t.equals("LO") || t.contains("SO_LUONG") || t.equals("BULK") || t.contains("VAT_TU");
                if (!bulk && !t.contains("TUNG_CAI") && !t.equals("SERIAL")) {
                    r.error("tracking", "Cách quản lý ghi Từng cái hoặc Theo lô");
                }
            }
            if (chemical && unit == null) {
                r.error("unit", "Hoá chất ngoài danh mục: ghi đơn vị tính (g, ml, lọ…)");
            }
            // Môn: cột Môn (trang Thiết bị ngoài danh mục) trước, không có thì môn của phòng đặt thiết bị.
            Long subject = r.subject("subject", "Môn");
            newItem = new NewItem(norm(name), name, unit == null ? null : unit.id(), bulk, chemical,
                    subject != null ? subject : roomSubject);
            r.resolved.put("match", "new");
            // Trang Thiết bị ngoài danh mục: trường đã chủ ý khai ngoài danh mục — không nhắc lại.
            if (r.staged.sheet() != OnboardingSheet.EQUIPMENT_OUTSIDE) {
                r.warn("catalog", "Không có trong danh mục — sẽ thành thiết bị ngoài danh mục của trường");
            }
        } else {
            bulk = false;
        }
        if (catalog != null && r.text("tracking", 30) != null) {
            r.warn("tracking", "Bỏ qua cột Cách quản lý: thiết bị có trong danh mục nên hệ thống tự quản lý "
                    + (bulk ? "theo lô" : "từng cái") + " theo danh mục");
        }
        // Lô vật tư, hoá chất: cùng luật số lượng của form (tới 1.000.000, tối đa 3 số lẻ).
        if (bulk && quantity != null && quantity.signum() > 0) {
            r.numberRule("quantity", "Số lượng", NumberRule.DECIMAL_QUANTITY, quantity);
        }

        int copies = 1;
        if (!bulk && quantity != null && quantity.signum() > 0) {
            if (quantity.stripTrailingZeros().scale() > 0) {
                r.error("quantity", "Thiết bị quản lý từng cái không có số lượng lẻ");
            } else if (quantity.intValue() > MAX_COPIES) {
                r.error("quantity", "Một dòng tối đa " + MAX_COPIES + " cái — nếu là hoá chất, vật tư thì ghi đơn vị tính");
            } else {
                copies = quantity.intValue();
            }
        }
        String serial = r.text("serial", 100);
        // Cùng luật ô serial của form (3–50 ký tự, chữ không dấu, số, . / _ -; khoảng trắng bỏ đi) và lưu đúng dạng
        // chuẩn hoá như hồ sơ (chữ hoa, không khoảng trắng).
        if (serial != null) {
            String problem = FieldRule.SERIAL.violation(serial, 0, 3);
            if (problem != null) {
                r.error("serial", "Số serial " + problem);
            } else {
                serial = FieldRule.SERIAL.normalize(serial);
            }
        }
        if (serial != null && copies > 1) {
            r.error("serial", "Số serial chỉ ghi khi số lượng là 1");
        }
        // Mã cũ là mã của một cái: để lọt thì lúc ghi cái thứ hai trùng mã cái đầu, báo sai thành "đã tồn tại".
        if (legacy != null && copies > 1) {
            if (legacyTyped) {
                r.error("legacy", "Mã cũ chỉ ghi được khi số lượng là 1 — mỗi cái một mã, khai thành từng dòng");
            } else {
                // Mã phần mềm cũ ở cột Mã DM là mã của cả loại, không gán làm mã riêng cho từng cái.
                legacy = null;
            }
        }
        if (serial != null) {
            List<Integer> same = ctx.batchSerials.getOrDefault(serialKey(serial), List.of());
            String holder = ctx.serials().get(serialKey(serial));
            if (same.size() > 1) {
                r.error("serial", "Số serial \"" + serial + "\" lặp lại ở các dòng " + join(same));
            } else if (holder != null && !r.exists) {
                // Dòng đã có (khớp mã cũ): serial là của chính thiết bị đó, không phải trùng.
                r.error("serial", "Số serial \"" + serial + "\" đã có ở thiết bị " + holder);
            }
        }
        String manager = r.reference("manager", OnboardingSheet.STAFF, r.text("manager", 64), "cán bộ");

        BigDecimal original = r.number("originalValue", "Nguyên giá");
        if (!r.numberRule("originalValue", "Nguyên giá", NumberRule.MONEY, original)) {
            original = null;
        }
        // Cùng luật form: năm theo NumberRule.YEAR, ngày tiếp nhận không sau hôm nay.
        Integer year = r.integer("year", "Năm đưa vào sử dụng", NumberRule.YEAR.min().intValue(),
                NumberRule.YEAR.ceiling().intValue());
        LocalDate received = r.date("receivedDate", "Ngày tiếp nhận");
        String receivedProblem = received == null ? null : DateRule.PAST_OR_TODAY.violation(received);
        if (receivedProblem != null) {
            r.error("receivedDate", "Ngày tiếp nhận " + receivedProblem);
            received = null;
        }
        if (received == null && year != null && r.text("receivedDate", 40) == null) {
            received = LocalDate.of(year, 1, 1);
            r.resolved.put("receivedDate", received.toString());
        }
        OriginRule origin = r.choice("origin", "Nguồn hình thành", OriginRule.values(), OriginRule::label);
        FundingSource funding = r.choice("funding", "Nguồn kinh phí", FundingSource.values(), FundingSource::label);
        if (funding == null && r.text("funding", 100) == null) {
            if (origin != null && !origin.allows(FundingSource.UNDETERMINED)) {
                r.error("funding", "Nguồn hình thành \"" + origin.label() + "\" cần ghi nguồn kinh phí");
            } else {
                funding = FundingSource.UNDETERMINED;
            }
        } else if (origin != null && funding != null && !origin.allows(funding)) {
            r.error("funding", "Nguồn kinh phí \"" + funding.label() + "\" không đi với nguồn hình thành \""
                    + origin.label() + "\"");
        }
        Long originId = origin == null ? null : ctx.originIds.get(origin.name());
        EquipmentCondition condition = null;
        String conditionText = r.text("condition", 50);
        if (conditionText != null) {
            condition = CONDITION_ALIASES.get(fold(conditionText));
            if (condition == null) {
                condition = r.choice("condition", "Tình trạng", EquipmentCondition.values(), CONDITION_LABELS::get);
            } else {
                r.resolved.put("condition", CONDITION_LABELS.get(condition));
            }
        }
        List<String> missing = new ArrayList<>();
        if (received == null && r.text("receivedDate", 40) == null) {
            missing.add("ngày tiếp nhận");
        }
        if (!missing.isEmpty()) {
            r.warn("receivedDate", "Thiếu " + String.join(", ", missing)
                    + " — vẫn nhập được, nhưng hồ sơ chưa đạt chuẩn cho tới khi bổ sung");
        }
        r.resolved.put("copies", bulk ? 1 : copies);
        // Bộ đếm mã tài sản của dòng này: MH.LT.NC (NC = năm tiếp nhận, không có thì năm nay — như khi cấp mã).
        String counter = catalog != null ? catalog.counter()
                : (newItem != null && newItem.subject() != null && ctx.teachingCodes.containsKey(newItem.subject())
                        ? ctx.teachingCodes.get(newItem.subject()) : "00") + ".TB";
        int yy = (received != null ? received.getYear() : LocalDate.now().getYear()) % 100;
        ctx.counters.computeIfAbsent(counter + "." + String.format("%02d", yy), k -> new LinkedHashMap<>())
                .put(r.staged.id(), bulk ? 1 : copies);
        return new EquipmentRow(legacy, name, catalog == null ? null : catalog.id(), newItem,
                catalog != null && catalog.official() && !"code".equals(method) ? aliasCode : null,
                bulk ? quantity : BigDecimal.ONE, bulk ? 1 : copies, serial, room, manager, original,
                received, year, originId, origin, funding, condition, r.text("note", 500));
    }

    /**
     * Mỗi bộ đếm mã tài sản (môn · loại · năm) chỉ có 9.999 số. Lô nào vượt thì báo NGAY ở vùng chờ, trên những dòng
     * nhiều cái nhất — thường là vật tư dùng hết (cáp mạng, đầu bấm, đĩa, lọ) đang bị quản lý từng cái.
     */
    private void codeCapacity(Map<Long, Result> results, Context ctx) {
        ctx.counters.forEach((key, rows) -> {
            int capacity = LAST_SEQUENCE - ctx.used.getOrDefault(key, 0);
            int need = rows.values().stream().mapToInt(Integer::intValue).sum();
            if (need <= capacity) {
                return;
            }
            List<Map.Entry<Long, Integer>> biggest = rows.entrySet().stream()
                    .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue())).toList();
            int over = need - capacity;
            String[] p = key.split("\\.");
            // Câu cho người nhập: mỗi cái thành một hồ sơ, mỗi hồ sơ một mã — nhóm mã (môn · loại · năm) chỉ có 9.999 số.
            String group = ("00".equals(p[0]) ? "dùng chung" : "môn mã " + p[0]) + ", nhận năm 20" + p[2];
            String text = "Số lượng quá lớn để cấp mã từng cái: mỗi cái cần một mã, nhóm " + group + " chỉ còn "
                    + capacity + " mã mà tệp cần " + need + ". Nếu là vật tư dùng hết (lọ, cáp, đầu bấm…) thì ghi cột"
                    + " Cách quản lý là \"Theo lô\" — cả dòng chỉ cần một mã.";
            for (Map.Entry<Long, Integer> e : biggest) {
                if (over <= 0) {
                    break;
                }
                Result res = results.get(e.getKey());
                List<Message> messages = new ArrayList<>(res.messages());
                messages.add(new Message("error", "quantity", text));
                results.put(e.getKey(), new Result(ERROR, messages, res.resolved(), res.payload()));
                over -= e.getValue();
            }
        });
    }

    /**
     * Luật trùng giữa nhiều dòng (và với dữ liệu đã có) mà service áp lúc ghi — báo ngay ở bước kiểm, không để qua rồi
     * mới đổ lúc ghi: tên cơ sở trong trường, tên khối nhà trong cơ sở, email / SĐT / Hiệu trưởng của cán bộ, mã học sinh
     * trong năm học, giáo viên chủ nhiệm một lớp mỗi năm. Dòng đã có trên hệ thống (không tạo lại) không xét.
     */
    private void crossRows(Map<OnboardingSheet, List<Staged>> bySheet, Map<Long, Result> results, Context ctx) {
        long school = ctx.schoolId;
        // Tên cơ sở (đang dùng) trong trường.
        Map<String, String> campusNames = new HashMap<>();
        jdbc.query("SELECT code, name FROM campuses WHERE school_id = ? AND active", rs -> {
            campusNames.putIfAbsent(nameKey(rs.getString("name")), upper(rs.getString("code")));
        }, school);
        sameKey(live(bySheet.get(OnboardingSheet.CAMPUS), results, CampusRow.class),
                c -> nameKey(c.name()), CampusRow::code, campusNames, results, "name",
                (c, rows) -> "Tên cơ sở \"" + c.name() + "\" lặp lại ở các dòng " + rows,
                (c, other) -> "Trường đã có cơ sở tên \"" + c.name() + "\" (mã " + other + ")");
        // Tên khối nhà (đang dùng) trong cùng cơ sở.
        Map<String, String> buildingNames = new HashMap<>();
        jdbc.query("""
                SELECT b.code, b.name, c.code AS campus FROM buildings b JOIN campuses c ON c.id = b.campus_id
                WHERE b.school_id = ? AND b.active""", rs -> {
            buildingNames.putIfAbsent(upper(rs.getString("campus")) + "|" + nameKey(rs.getString("name")),
                    upper(rs.getString("code")));
        }, school);
        sameKey(live(bySheet.get(OnboardingSheet.BUILDING), results, BuildingRow.class),
                b -> b.campus() == null ? null : b.campus() + "|" + nameKey(b.name()), BuildingRow::code,
                buildingNames, results, "name",
                (b, rows) -> "Tên khối nhà \"" + b.name() + "\" lặp lại trong cơ sở " + b.campus() + " ở các dòng " + rows,
                (b, other) -> "Cơ sở đã có khối nhà tên \"" + b.name() + "\" (mã " + other + ")");
        // Email, số điện thoại, Hiệu trưởng của cán bộ (`StaffService.requireUnique`).
        Map<String, String> emails = new HashMap<>();
        Map<String, String> phones = new HashMap<>();
        Map<String, String> principals = new HashMap<>();
        jdbc.query("SELECT code, email, phone, position FROM staff WHERE school_id = ?", rs -> {
            String code = upper(rs.getString("code"));
            if (rs.getString("email") != null) {
                emails.putIfAbsent(FieldRule.EMAIL.normalize(rs.getString("email").trim()), code);
            }
            if (rs.getString("phone") != null) {
                phones.putIfAbsent(FieldRule.PHONE.normalize(rs.getString("phone").trim()), code);
            }
            if (StaffPosition.HIEU_TRUONG.name().equals(rs.getString("position"))) {
                principals.putIfAbsent(StaffPosition.HIEU_TRUONG.name(), code);
            }
        }, school);
        List<Map.Entry<Staged, StaffRow>> staff = live(bySheet.get(OnboardingSheet.STAFF), results, StaffRow.class);
        sameKey(staff, s -> s.email() == null ? null : FieldRule.EMAIL.normalize(s.email()), StaffRow::code, emails,
                results, "email",
                (s, rows) -> "Email " + s.email() + " lặp lại ở các dòng " + rows,
                (s, other) -> "Email " + s.email() + " đã dùng cho cán bộ " + other + " của trường");
        sameKey(staff, s -> s.phone() == null ? null : FieldRule.PHONE.normalize(s.phone()), StaffRow::code, phones,
                results, "phone",
                (s, rows) -> "Số điện thoại " + s.phone() + " lặp lại ở các dòng " + rows,
                (s, other) -> "Số điện thoại " + s.phone() + " đã dùng cho cán bộ " + other + " của trường");
        sameKey(staff, s -> s.position() == StaffPosition.HIEU_TRUONG ? s.position().name() : null, StaffRow::code,
                principals, results, "position",
                (s, rows) -> "Mỗi trường chỉ một Hiệu trưởng — chức vụ này ghi ở các dòng " + rows,
                (s, other) -> "Trường đã có Hiệu trưởng (mã " + other + ") — mỗi trường chỉ một Hiệu trưởng");
        // Mã học sinh trong cùng năm học (mọi lớp) — `StudentService.findSameCode`. Trùng trong CÙNG lớp đã báo ở dòng.
        Map<String, String> studentCodes = new HashMap<>();
        jdbc.query("""
                SELECT s.code, k.code AS class, k.school_year_id FROM students s JOIN school_classes k ON k.id = s.class_id
                WHERE s.school_id = ?""", rs -> {
            studentCodes.putIfAbsent(rs.getLong("school_year_id") + "|" + upper(rs.getString("code")),
                    rs.getString("class"));
        }, school);
        List<Map.Entry<Staged, StudentRow>> students = live(bySheet.get(OnboardingSheet.STUDENT), results,
                StudentRow.class);
        Map<String, List<Map.Entry<Staged, StudentRow>>> byYearCode = new LinkedHashMap<>();
        for (var e : students) {
            StudentRow s = e.getValue();
            if (s.year() != null && s.code() != null) {
                byYearCode.computeIfAbsent(s.year() + "|" + upper(s.code()), k -> new ArrayList<>()).add(e);
            }
        }
        byYearCode.forEach((key, group) -> {
            Set<String> classes = new LinkedHashSet<>();
            group.forEach(e -> classes.add(upper(e.getValue().classCode())));
            String inDb = studentCodes.get(key);
            for (var e : group) {
                StudentRow s = e.getValue();
                if (classes.size() > 1) {
                    addError(results, e.getKey(), "code", "Mã học sinh " + s.code() + " lặp lại ở các lớp "
                            + String.join(", ", classes) + " (dòng " + join(group.stream().map(x -> x.getKey().rowNo())
                                    .toList()) + ") — mỗi em một mã trong năm học");
                } else if (inDb != null && !upper(inDb).equals(upper(s.classCode()))) {
                    addError(results, e.getKey(), "code", "Mã học sinh " + s.code() + " đã có ở lớp " + inDb);
                }
            }
        });
        // Giáo viên chủ nhiệm nhiều nhất một lớp mỗi năm học (`SchoolClassService.requireOneHomeroom`).
        Map<String, String> homerooms = new HashMap<>();
        jdbc.query("""
                SELECT t.code AS teacher, k.code, k.school_year_id FROM school_classes k JOIN staff t ON t.id = k.homeroom_teacher_id
                WHERE k.school_id = ? AND k.active""", rs -> {
            homerooms.putIfAbsent(rs.getLong("school_year_id") + "|" + upper(rs.getString("teacher")),
                    rs.getString("code"));
        }, school);
        Map<String, String> classKeys = new HashMap<>();
        homerooms.forEach((k, cls) -> classKeys.put(k, upper(cls)));
        sameKey(live(bySheet.get(OnboardingSheet.CLASS), results, ClassRow.class),
                c -> c.teacher() == null || c.year() == null ? null : c.year() + "|" + c.teacher(), ClassRow::code,
                classKeys, results, "teacher",
                (c, rows) -> "Giáo viên " + c.teacher() + " chủ nhiệm nhiều lớp trong năm học (dòng " + rows + ")",
                (c, other) -> "Giáo viên " + c.teacher() + " đã chủ nhiệm lớp " + other + " năm học này");
    }

    /** Dòng còn ghi (không bỏ qua, không phải "đã có") của một trang, kèm thứ để ghi đã hiểu. */
    private static <T> List<Map.Entry<Staged, T>> live(List<Staged> rows, Map<Long, Result> results, Class<T> type) {
        List<Map.Entry<Staged, T>> out = new ArrayList<>();
        for (Staged s : rows) {
            Result res = results.get(s.id());
            if (res != null && !EXISTS.equals(res.status()) && type.isInstance(res.payload())) {
                out.add(Map.entry(s, type.cast(res.payload())));
            }
        }
        return out;
    }

    /**
     * Khoá {@code key} phải duy nhất giữa các dòng và không trùng bản ghi đã có ({@code existing}: khoá → mã bản ghi);
     * bản ghi đã có mang CHÍNH mã của dòng thì không phải trùng.
     */
    private static <T> void sameKey(List<Map.Entry<Staged, T>> rows, Function<T, String> key, Function<T, String> code,
            Map<String, String> existing, Map<Long, Result> results, String field,
            java.util.function.BiFunction<T, String, String> inBatch,
            java.util.function.BiFunction<T, String, String> inDb) {
        Map<String, List<Map.Entry<Staged, T>>> groups = new LinkedHashMap<>();
        for (var e : rows) {
            String k = key.apply(e.getValue());
            if (k != null) {
                groups.computeIfAbsent(k, x -> new ArrayList<>()).add(e);
            }
        }
        groups.forEach((k, group) -> {
            String other = existing.get(k);
            for (var e : group) {
                if (group.size() > 1) {
                    addError(results, e.getKey(), field, inBatch.apply(e.getValue(),
                            join(group.stream().map(x -> x.getKey().rowNo()).toList())));
                } else if (other != null && !other.equals(upper(code.apply(e.getValue())))) {
                    addError(results, e.getKey(), field, inDb.apply(e.getValue(), other));
                }
            }
        });
    }

    private static void addError(Map<Long, Result> results, Staged s, String field, String text) {
        Result res = results.get(s.id());
        List<Message> messages = new ArrayList<>(res.messages());
        messages.add(new Message("error", field, text));
        results.put(s.id(), new Result(statusOf(messages, res.status()), messages, res.resolved(), res.payload()));
    }

    private static String nameKey(String name) {
        return name == null ? null : name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** Mỗi trường đúng một cơ sở chính: trường một cơ sở thì cơ sở ấy, nhiều cơ sở mà không đánh dấu thì báo. */
    private void primaryCampus(List<Staged> campuses, Map<Long, Result> results, Context ctx) {
        List<Staged> live = campuses.stream().filter(s -> !s.skipped()).toList();
        long marked = live.stream().filter(s -> {
            Result res = results.get(s.id());
            return res.payload() instanceof CampusRow c && c.primary();
        }).count();
        // Cơ sở chính đã có trên hệ thống — nêu mã của nó trong câu lỗi: hay gặp nhất là CÙNG một cơ sở mà tệp ghi
        // mã khác (CS1 với CS01), sửa mã là xong.
        String existing = jdbc.query(
                "SELECT code || ' (' || name || ')' FROM campuses WHERE school_id = ? AND is_primary LIMIT 1",
                rs -> rs.next() ? rs.getString(1) : null, ctx.schoolId);
        boolean existingPrimary = existing != null;
        for (Staged s : live) {
            Result res = results.get(s.id());
            if (!(res.payload() instanceof CampusRow c) || EXISTS.equals(res.status())) {
                continue;
            }
            List<Message> messages = new ArrayList<>(res.messages());
            CampusRow fixed = c;
            if (marked + (existingPrimary ? 1 : 0) > 1 && c.primary()) {
                messages.add(new Message("error", "primary", existingPrimary
                        ? "Trường đã có cơ sở chính " + existing + " trên hệ thống. Nếu là cùng cơ sở thì ghi mã "
                                + existing.substring(0, existing.indexOf(" (")) + "; nếu không thì ghi Không"
                        : "Mỗi trường chỉ một cơ sở chính — chỉ ghi Có ở một dòng"));
            } else if (marked == 0 && !existingPrimary && live.size() == 1) {
                fixed = new CampusRow(c.code(), c.name(), c.address(), c.phone(), true, c.note());
            }
            results.put(s.id(), new Result(statusOf(messages, res.status()), messages, res.resolved(), fixed));
        }
    }

    // ------------------------------------------------------------------ một dòng đang kiểm

    private final class Row {
        final Staged staged;
        final Context ctx;
        final List<Message> messages = new ArrayList<>();
        final Map<String, Object> resolved = new LinkedHashMap<>();
        boolean exists;

        Row(Staged staged, Context ctx) {
            this.staged = staged;
            this.ctx = ctx;
        }

        Result result(Object payload) {
            String status = statusOf(messages, exists ? EXISTS : OK);
            return new Result(status, messages, resolved, payload);
        }

        void error(String field, String text) {
            messages.add(new Message("error", field, text));
        }

        void warn(String field, String text) {
            messages.add(new Message("warning", field, text));
        }

        /** Ô đã cắt khoảng trắng hai đầu và gộp khoảng trắng kép; trống là {@code null}. */
        String text(String key, int max) {
            String v = OnboardingValidator.text(staged.data(), key);
            if (v != null && v.length() > max) {
                error(key, "Tối đa " + max + " ký tự");
                return v.substring(0, max);
            }
            return v;
        }

        /**
         * Ô theo một kiểu chuẩn ({@link FieldRule}) — cùng luật với form nhập tay, nên tệp không lọt thứ form chặn.
         * Giá trị trả về đã chuẩn hoá (SĐT bỏ dấu ngăn cách, email chữ thường).
         */
        String ruled(String key, String label, FieldRule rule) {
            String v = text(key, rule.max());
            return check(key, label, rule, v) ? rule.normalize(v) : v;
        }

        boolean check(String key, String label, FieldRule rule, String value) {
            String problem = rule.violation(value, 0);
            if (problem != null) {
                error(key, label + " " + problem);
                return false;
            }
            return true;
        }

        /** Số theo một kiểu chuẩn ({@link NumberRule}) — cùng khoảng, cùng số lẻ với form nhập tay. */
        boolean numberRule(String key, String label, NumberRule rule, BigDecimal value) {
            String problem = value == null ? null : rule.violation(value);
            if (problem != null) {
                error(key, label + " " + problem);
                return false;
            }
            return true;
        }

        /** Độ dài ô theo trần riêng của loại dữ liệu (mã phòng 20, tên phòng 100…) — trần form và service đặt. */
        void length(String key, String label, String value, int min, int max) {
            if (value == null) {
                return;
            }
            int n = value.strip().codePointCount(0, value.strip().length());
            if (n > max) {
                error(key, label + " tối đa " + max + " ký tự");
            } else if (min > 0 && n < min) {
                error(key, label + " tối thiểu " + min + " ký tự");
            }
        }

        String required(String key, String label, int max) {
            String v = text(key, max);
            if (v == null) {
                error(key, "Thiếu " + label.toLowerCase(Locale.ROOT));
            }
            return v;
        }

        /** Tên một thứ: bắt buộc, cùng luật {@link FieldRule#NAME} với form nhập tay. */
        String name(String key, String label) {
            String v = required(key, label, FieldRule.NAME.max());
            if (v != null) {
                check(key, label, FieldRule.NAME, v);
            }
            return v;
        }

        String code(String key, String label) {
            String v = required(key, label, 64);
            if (v != null && !CODE.matcher(v).matches()) {
                error(key, label + " chỉ gồm chữ, số, dấu chấm, gạch dưới, gạch nối — không dấu cách, không ngoặc");
            }
            if (v != null) {
                List<Integer> rows = ctx.batchCodes.getOrDefault(staged.sheet(), Map.of()).getOrDefault(upper(v), List.of());
                if (rows.size() > 1) {
                    error(key, "Mã \"" + v + "\" lặp lại ở các dòng " + join(rows));
                }
            }
            return v;
        }

        /** Đã có trên hệ thống → không tạo lại. */
        void existsIn(OnboardingSheet sheet, String code) {
            if (code != null && ctx.existing(sheet).containsKey(upper(code))) {
                exists = true;
                messages.add(new Message("warning", "code", "Đã có trên hệ thống — dòng này không tạo lại"));
            }
        }

        /** Mã tham chiếu tới trang khác: phải có ở trang đó trong lô hoặc đã có trên hệ thống. */
        String reference(String key, OnboardingSheet sheet, String code, String what) {
            if (code == null) {
                return null;
            }
            String k = upper(code);
            boolean known = ctx.batchCodes.getOrDefault(sheet, Map.of()).containsKey(k) || ctx.existing(sheet).containsKey(k);
            if (!known) {
                error(key, "Không có " + what + " mã \"" + code + "\" ở trang " + sheet.title() + " hay trên hệ thống");
                return null;
            }
            return k;
        }

        Long subject(String key, String label) {
            String v = text(key, 255);
            return v == null ? null : subjectName(key, v);
        }

        Long subjectName(String key, String v) {
            if (v == null || v.isBlank()) {
                return null;
            }
            String n = norm(v);
            Long id = ctx.subjects.get(SUBJECT_ALIASES.getOrDefault(n, n));
            if (id == null) {
                warn(key, "Hệ thống chưa có môn \"" + v + "\" — bỏ qua môn này");
            }
            return id;
        }

        Integer integer(String key, String label, int min, int max) {
            String v = text(key, 40);
            if (v == null) {
                return null;
            }
            // Nhận cả số kèm chữ ("3 tầng", "40 chỗ", "35 HS", "Năm 2015") và dấu nghìn ("1.200").
            Matcher m = NUMBER_WITH_WORDS.matcher(v.strip());
            String s = m.matches() ? m.group(1) : v;
            s = s.matches("\\d+[.,]0+") ? s.replaceAll("[.,]0+$", "") : s;
            s = s.matches("\\d{1,3}([.,]\\d{3})+") ? s.replaceAll("[.,]", "") : s;
            if (!s.matches("-?\\d{1,9}")) {
                error(key, label + " phải là một số nguyên: \"" + v + "\"");
                return null;
            }
            int n = Integer.parseInt(s);
            if (n < min || n > max) {
                error(key, label + " phải từ " + min + " đến " + max);
                return null;
            }
            return n;
        }

        BigDecimal number(String key, String label) {
            String v = text(key, 40);
            if (v == null) {
                return null;
            }
            ParsedNumber p = parseNumber(v);
            if (p == null) {
                error(key, label + " không phải số: \"" + v + "\"");
                return null;
            }
            if (p.value().signum() < 0) {
                error(key, label + " không được âm");
                return null;
            }
            if (p.droppedWords() != null) {
                warn(key, "Đọc là " + p.value().stripTrailingZeros().toPlainString() + " — bỏ phần chữ \""
                        + p.droppedWords() + "\"");
            }
            return p.value();
        }

        LocalDate date(String key, String label) {
            String v = text(key, 40);
            if (v == null) {
                return null;
            }
            // Chỉ có năm ("2019") hay tháng/năm ("03/2019") → ngày đầu tiên, có cảnh báo.
            if (v.matches("(19|20)\\d{2}")) {
                warn(key, "Chỉ có năm — lấy ngày 01/01/" + v);
                return LocalDate.of(Integer.parseInt(v), 1, 1);
            }
            Matcher monthYear = Pattern.compile("(\\d{1,2})[/.-]((?:19|20)\\d{2})").matcher(v);
            if (monthYear.matches() && Integer.parseInt(monthYear.group(1)) >= 1
                    && Integer.parseInt(monthYear.group(1)) <= 12) {
                LocalDate d = LocalDate.of(Integer.parseInt(monthYear.group(2)), Integer.parseInt(monthYear.group(1)), 1);
                warn(key, "Chỉ có tháng/năm — lấy ngày " + d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
                return d;
            }
            if (EXCEL_SERIAL.matcher(v).matches()) {
                return EXCEL_EPOCH.plusDays((long) Double.parseDouble(v));
            }
            // Ngày kèm giờ ("15/03/2019 00:00:00", "2019-03-15T00:00") → bỏ phần giờ.
            String day = v.contains(":") ? v.split("[ T]")[0] : v;
            for (String pattern : List.of("d/M/yyyy", "yyyy-MM-dd", "d-M-yyyy", "d.M.yyyy", "yyyy/M/d")) {
                try {
                    return LocalDate.parse(day, DateTimeFormatter.ofPattern(pattern));
                } catch (DateTimeParseException e) {
                    // thử mẫu tiếp theo
                }
            }
            // Năm hai chữ số: 15/03/19 → 2019; lớn hơn năm nay thì là thế kỷ trước.
            Matcher shortYear = Pattern.compile("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2})").matcher(day);
            if (shortYear.matches()) {
                int yy = Integer.parseInt(shortYear.group(3));
                int year = yy + (2000 + yy > LocalDate.now().getYear() ? 1900 : 2000);
                try {
                    return LocalDate.of(year, Integer.parseInt(shortYear.group(2)), Integer.parseInt(shortYear.group(1)));
                } catch (java.time.DateTimeException e) {
                    // rơi xuống báo lỗi
                }
            }
            error(key, label + " không phải ngày (dd/mm/yyyy): \"" + v + "\"");
            return null;
        }

        Boolean yesNo(String key, String label) {
            String v = text(key, 20);
            if (v == null) {
                return null;
            }
            String f = fold(v).replaceAll("(?:^_)|(?:_$)", "");
            if (Set.of("CO", "X", "TRUE", "1", "DUNG", "PHAI", "CHINH", "YES", "Y", "LA_CO_SO_CHINH", "CO_SO_CHINH")
                    .contains(f) || v.strip().matches("[✓✔√☑]")) {
                return true;
            }
            if (Set.of("KHONG", "FALSE", "0", "SAI", "NO", "N", "KHONG_PHAI", "PHU", "CO_SO_PHU", "K", "KO")
                    .contains(f)) {
                return false;
            }
            error(key, label + " ghi Có hoặc Không");
            return null;
        }

        <E extends Enum<E>> E choice(String key, String label, E[] values, Function<E, String> labelOf) {
            String v = text(key, 100);
            if (v == null) {
                return null;
            }
            String wanted = fold(v).replaceAll("(?:^_)|(?:_$)", "");
            for (E e : values) {
                String display = labelOf == null ? null : labelOf.apply(e);
                if (fold(e.name()).equals(wanted) || (display != null && fold(display).equals(wanted))) {
                    return e;
                }
            }
            Map<String, String> synonyms = values.length == 0 ? Map.of()
                    : CHOICE_SYNONYMS.getOrDefault(values[0].getDeclaringClass(), Map.of());
            String target = synonyms.get(wanted);
            for (E e : values) {
                if (e.name().equals(target)) {
                    resolved.put(key, labelOf == null ? e.name() : labelOf.apply(e));
                    return e;
                }
            }
            error(key, label + " không hợp lệ: \"" + v + "\"");
            return null;
        }
    }

    // ------------------------------------------------------------------ dữ liệu tra cứu, nạp một lần mỗi lượt kiểm

    record Catalog(long id, String code, String name, boolean bulk, Long unit, boolean official, Long owner, Long subject,
            String counter) {
    }

    record Unit(Long id, String name, String key, boolean fraction) {
    }

    private final class Context {
        final long schoolId;
        final Map<OnboardingSheet, Map<String, List<Integer>>> batchCodes = new HashMap<>();
        /** Tên lớp (chữ hoa) trong trang Lớp học của lô → các năm học có lớp tên ấy. */
        final Map<String, Set<Long>> batchClassYears = new HashMap<>();
        /** Lớp|mã học sinh (chữ hoa) trong trang Học sinh → các dòng mang nó. */
        final Map<String, List<Integer>> batchStudents = new HashMap<>();
        /** Tên lớp|id năm học → số học sinh của lớp đó trong trang Học sinh (dòng không lỗi). */
        final Map<String, Integer> studentCounts = new HashMap<>();
        /** Năm học hiện hành, ngày bắt đầu từng năm — chọn năm khi một tên lớp có ở nhiều năm. */
        Long currentYear;
        final Map<Long, LocalDate> yearStarts = new HashMap<>();
        private Map<String, Set<Long>> dbClassYears;
        private Map<String, Long> dbClassIds;
        private Set<String> dbStudents;
        final Map<OnboardingSheet, Map<String, Long>> existingBySheet = new HashMap<>();
        final Map<String, Integer> floors = new HashMap<>();
        final Map<String, Long> roomSubjects = new HashMap<>();
        final Map<String, Long> subjects = new HashMap<>();
        final Map<String, Long> grades = new HashMap<>();
        /** Id khối → số của khối (6) và tên khối ("Lớp 6"). */
        final Map<Long, Integer> gradeNumbers = new HashMap<>();
        final Map<Long, String> gradeNames = new HashMap<>();
        final Map<String, Long> years = new HashMap<>();
        /** Id năm học → cặp năm hiện cho người dùng ("2026-2027"). */
        final Map<Long, String> yearLabels = new HashMap<>();
        final Map<String, Long> roomTypes = new HashMap<>();
        /** Loại CSVC là khu vực, công trình (sân, cổng, khu vệ sinh, khu để xe…) — {@code room_types.kind = 'AREA'}. */
        final Set<Long> areaTypes = new HashSet<>();
        final Map<String, Unit> units = new HashMap<>();
        final Map<Long, Unit> unitsById = new HashMap<>();
        final Map<String, Long> originIds = new HashMap<>();
        final Map<String, Catalog> byCode = new HashMap<>();
        final Map<Long, Catalog> byId = new HashMap<>();
        final Map<String, List<Catalog>> byName = new HashMap<>();
        final Map<String, List<Catalog>> byFormula = new HashMap<>();
        /** Danh mục của Sở ở CẤP HỌC KHÁC, theo tên — chỉ dùng khi cấp của trường không có. */
        final Map<String, List<Catalog>> otherLevelByName = new HashMap<>();
        final Map<String, Long> aliases = new HashMap<>();
        final Map<Long, String> teachingCodes = new HashMap<>();
        /** Bộ đếm mã tài sản MH.LT.NC → số đã cấp của trường. */
        final Map<String, Integer> used = new HashMap<>();
        /** Số serial (đã chuẩn hoá) trong trang Thiết bị của lô → các dòng mang nó. */
        final Map<String, List<Integer>> batchSerials = new HashMap<>();
        /** Khối nhà|tên phòng (chữ thường) trong trang Phòng của lô → các dòng mang nó. */
        final Map<String, List<Integer>> batchRoomNames = new HashMap<>();
        /** Khối nhà|tên phòng của phòng đang dùng của trường → mã phòng. Nạp khi cần. */
        private Map<String, String> roomNames;
        /** Số serial (đã chuẩn hoá) của tài sản còn trên sổ của trường → mã tài sản. Nạp khi cần. */
        private Map<String, String> serials;
        /** Bộ đếm → các dòng của lô sẽ lấy số ở đó (id dòng chờ → số tài sản). */
        final Map<String, Map<Long, Integer>> counters = new LinkedHashMap<>();
        String onlyCampus;

        Context(long schoolId) {
            this.schoolId = schoolId;
            jdbc.query("SELECT id, name, teaching_code FROM subjects WHERE active", rs -> {
                subjects.putIfAbsent(norm(rs.getString("name")), rs.getLong("id"));
                if (rs.getString("teaching_code") != null) {
                    teachingCodes.put(rs.getLong("id"), rs.getString("teaching_code").trim());
                }
            });
            jdbc.query("SELECT code_prefix, current_number FROM equipment_code_sequences WHERE school_id = ?", rs -> {
                // code_prefix = TT.TR.MH.LT.NC — giữ phần MH.LT.NC, cùng khoá với `counters` dưới.
                String[] p = rs.getString("code_prefix").split("\\.");
                if (p.length == 5) {
                    used.put(p[2] + "." + p[3] + "." + p[4], rs.getInt("current_number"));
                }
            }, schoolId);
            jdbc.query("SELECT id, code, name, teaching_code FROM grades", rs -> {
                grades.put(fold(rs.getString("name")), rs.getLong("id"));
                grades.put(fold(rs.getString("code")), rs.getLong("id"));
                // Số của khối (6 của "Lớp 6") — đối chiếu với tên lớp, như `SchoolClassService.requireCodeFitsGrade`.
                String teaching = rs.getString("teaching_code") == null ? "" : rs.getString("teaching_code").trim();
                Matcher tail = Pattern.compile("(\\d{1,2})$").matcher(rs.getString("name") == null ? ""
                        : rs.getString("name").trim());
                Integer number = teaching.matches("\\d{1,2}") ? Integer.valueOf(teaching)
                        : tail.find() ? Integer.valueOf(tail.group(1)) : null;
                if (number != null) {
                    gradeNumbers.put(rs.getLong("id"), number);
                    gradeNames.put(rs.getLong("id"), rs.getString("name"));
                }
            });
            // Ghép theo cặp năm "2026-2027" lấy từ TÊN và từ mã — mã do quy tắc sinh mã đặt (vd "NH006"), không phải
            // lúc nào cũng là cặp năm; tệp của trường thì ghi cặp năm.
            jdbc.query("SELECT id, code, name, is_current, start_date FROM school_years", rs -> {
                long id = rs.getLong("id");
                if (rs.getBoolean("is_current")) {
                    currentYear = id;
                }
                if (rs.getDate("start_date") != null) {
                    yearStarts.put(id, rs.getDate("start_date").toLocalDate());
                }
                years.put(upper(rs.getString("code").replaceAll("\\s", "")), id);
                yearLabels.put(id, schoolYearLabel(rs.getString("code"), rs.getString("name")));
                for (String text : new String[] {rs.getString("name"), rs.getString("code")}) {
                    String key = text == null ? null : schoolYearKey(text);
                    if (key != null) {
                        years.putIfAbsent(key, id);
                    }
                }
            });
            // Loại của Sở + loại ngoài danh mục của chính trường này (192).
            jdbc.query("SELECT id, code, system_key, name, kind FROM room_types WHERE active AND (school_id IS NULL OR school_id = ?)",
                    rs -> {
                roomTypes.put(fold(rs.getString("name")), rs.getLong("id"));
                roomTypes.put(fold(rs.getString("code")), rs.getLong("id"));
                // Khoá hệ thống (312): tệp ghi mã chữ cũ (PHONG_HOC, KHO…) và bảng quy đổi ở dưới vẫn nhận ra loại.
                if (rs.getString("system_key") != null) {
                    roomTypes.put(fold(rs.getString("system_key")), rs.getLong("id"));
                }
                if ("AREA".equals(rs.getString("kind"))) {
                    areaTypes.add(rs.getLong("id"));
                }
            }, schoolId);
            jdbc.query("SELECT id, code, system_key, name, allows_fraction FROM units WHERE active", rs -> {
                Unit u = new Unit(rs.getLong("id"), rs.getString("name"), fold(rs.getString("name")),
                        rs.getBoolean("allows_fraction"));
                units.putIfAbsent(fold(rs.getString("name")), u);
                units.putIfAbsent(fold(rs.getString("code")), u);
                if (rs.getString("system_key") != null) {
                    units.putIfAbsent(fold(rs.getString("system_key")), u);
                }
                unitsById.put(u.id(), u);
            });
            // Theo khoá hệ thống (314) = tên luật OriginRule.
            jdbc.query("SELECT id, system_key FROM origin_sources WHERE system_key IS NOT NULL", rs -> {
                originIds.put(rs.getString("system_key"), rs.getLong("id"));
            });
            Long level = jdbc.queryForList("SELECT education_level_id FROM schools WHERE id = ?", Long.class, schoolId)
                    .stream().findFirst().orElse(null);
            jdbc.query("""
                    SELECT c.id, c.code, c.name, c.tracking_type, c.unit_id, c.owner_school_id, c.subject_id, c.physical_or_digital,
                           COALESCE(s.teaching_code, '00') AS teaching_code,
                           (c.education_level_id = ? OR EXISTS (SELECT 1 FROM equipment_catalog_levels l
                                WHERE l.catalog_id = c.id AND l.education_level_id = ?)) AS same_level
                    FROM equipment_catalogs c
                    LEFT JOIN subjects s ON s.id = c.subject_id
                    WHERE c.active AND (c.owner_school_id IS NULL OR c.owner_school_id = ?)
                    """, rs -> {
                Long owner = rs.getObject("owner_school_id", Long.class);
                Catalog c = new Catalog(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        "BULK".equals(rs.getString("tracking_type")), rs.getObject("unit_id", Long.class), owner == null,
                        owner, rs.getObject("subject_id", Long.class),
                        rs.getString("teaching_code").trim() + "." + typeCode(rs.getString("physical_or_digital")));
                byCode.put(upper(c.code()), c);
                byId.put(c.id(), c);
                // Ghép theo tên / công thức chỉ trong danh mục CỦA CẤP HỌC trường (cộng thiết bị riêng của trường):
                // định mức đếm theo thiết bị của cấp học, ghép sang cấp khác là tài sản không được tính.
                if (owner == null && !rs.getBoolean("same_level")) {
                    otherLevelByName.computeIfAbsent(norm(c.name()), k -> new ArrayList<>()).add(c);
                }
                if (owner != null || rs.getBoolean("same_level")) {
                    byName.computeIfAbsent(norm(c.name()), k -> new ArrayList<>()).add(c);
                    if (owner == null) {
                        for (String f : new LinkedHashSet<>(formulas(c.name()))) {
                            byFormula.computeIfAbsent(f, k -> new ArrayList<>()).add(c);
                        }
                    }
                }
            }, level, level, schoolId);
            jdbc.query("SELECT alias, catalog_id FROM equipment_catalog_aliases", rs -> {
                aliases.put(upper(rs.getString("alias")), rs.getLong("catalog_id"));
            });
        }

        /** Năm hiện hành nếu có trong {@code years}, không thì năm bắt đầu muộn nhất. */
        Long pickYear(Set<Long> years) {
            if (years.isEmpty()) {
                return null;
            }
            if (currentYear != null && years.contains(currentYear)) {
                return currentYear;
            }
            return years.stream().max(Comparator.comparing((Long y) -> yearStarts.getOrDefault(y, LocalDate.MIN))
                    .thenComparing(Comparator.naturalOrder())).orElse(null);
        }

        /** Lớp đã có của trường: tên lớp (chữ hoa) → các năm học. Nạp khi cần. */
        Map<String, Set<Long>> dbClassYears() {
            loadClasses();
            return dbClassYears;
        }

        /** Lớp đã có: tên lớp (chữ hoa)|id năm học → id lớp. */
        Map<String, Long> dbClassIds() {
            loadClasses();
            return dbClassIds;
        }

        private void loadClasses() {
            if (dbClassIds != null) {
                return;
            }
            dbClassYears = new HashMap<>();
            dbClassIds = new HashMap<>();
            jdbc.query("SELECT id, code, school_year_id FROM school_classes WHERE school_id = ?", rs -> {
                String code = upper(rs.getString("code"));
                long year = rs.getLong("school_year_id");
                dbClassYears.computeIfAbsent(code, k -> new LinkedHashSet<>()).add(year);
                dbClassIds.put(code + "|" + year, rs.getLong("id"));
            }, schoolId);
        }

        /** Học sinh đã có của trường: id lớp|mã (chữ hoa). Nạp khi cần. */
        Set<String> dbStudents() {
            if (dbStudents == null) {
                dbStudents = new HashSet<>();
                jdbc.query("SELECT class_id, code FROM students WHERE school_id = ?", rs -> {
                    dbStudents.add(rs.getLong("class_id") + "|" + upper(rs.getString("code")));
                }, schoolId);
            }
            return dbStudents;
        }

        Map<String, String> serials() {
            if (serials == null) {
                serials = new HashMap<>();
                jdbc.query("SELECT serial_number, code FROM equipment WHERE school_id = ? AND serial_number IS NOT NULL"
                        + " AND status <> 'LOST' ORDER BY code", rs -> {
                    String key = serialKey(rs.getString("serial_number"));
                    if (key != null) {
                        serials.putIfAbsent(key, rs.getString("code"));
                    }
                }, schoolId);
            }
            return serials;
        }

        Map<String, String> roomNames() {
            if (roomNames == null) {
                roomNames = new HashMap<>();
                jdbc.query("""
                        SELECT r.code, r.name, b.code AS building FROM rooms r
                        LEFT JOIN buildings b ON b.id = r.building_id
                        WHERE r.school_id = ? AND r.active AND r.name IS NOT NULL ORDER BY r.code
                        """, rs -> {
                    roomNames.putIfAbsent(roomNameKey(rs.getString("building"), rs.getString("name")),
                            upper(rs.getString("code")));
                }, schoolId);
            }
            return roomNames;
        }

        Map<String, Long> existing(OnboardingSheet sheet) {
            return existingBySheet.computeIfAbsent(sheet, s -> {
                Map<String, Long> result = new HashMap<>();
                String table = switch (s) {
                    case CAMPUS -> "campuses";
                    case STAFF -> "staff";
                    case BUILDING -> "buildings";
                    case ROOM -> "rooms";
                    case CLASS, STUDENT, EQUIPMENT, EQUIPMENT_OUTSIDE -> null;
                };
                if (s == OnboardingSheet.EQUIPMENT) {
                    // Thiết bị không có mã do trường đặt: nhận ra bằng mã cũ (tem, phần mềm cũ) đã lưu khi nhập.
                    jdbc.query("SELECT id, legacy_code FROM equipment WHERE school_id = ? AND legacy_code IS NOT NULL",
                            rs -> {
                                result.putIfAbsent(upper(rs.getString("legacy_code")), rs.getLong("id"));
                            }, schoolId);
                }
                if (table != null) {
                    jdbc.query("SELECT id, code FROM " + table + " WHERE school_id = ?",
                            rs -> {
                                result.put(upper(rs.getString("code")), rs.getLong("id"));
                            }, schoolId);
                } else if (s == OnboardingSheet.CLASS) {
                    jdbc.query("""
                            SELECT c.id, c.code, y.code AS year, y.name AS year_name FROM school_classes c
                            JOIN school_years y ON y.id = c.school_year_id WHERE c.school_id = ?
                            """, rs -> {
                        // Khoá theo cặp năm (từ tên năm học) — tệp ghi "2026-2027", không ghi mã "NH006".
                        result.put(classKey(rs.getString("code"),
                                schoolYearLabel(rs.getString("year"), rs.getString("year_name"))), rs.getLong("id"));
                        result.putIfAbsent(classKey(rs.getString("code"), rs.getString("year")), rs.getLong("id"));
                    }, schoolId);
                }
                if (s == OnboardingSheet.BUILDING) {
                    jdbc.query("SELECT code, floor_count FROM buildings WHERE school_id = ? AND floor_count IS NOT NULL",
                            rs -> {
                                floors.putIfAbsent(upper(rs.getString("code")), rs.getInt("floor_count"));
                            }, schoolId);
                }
                if (s == OnboardingSheet.ROOM) {
                    jdbc.query("SELECT code, subject_id FROM rooms WHERE school_id = ? AND subject_id IS NOT NULL",
                            rs -> {
                                roomSubjects.putIfAbsent(upper(rs.getString("code")), rs.getLong("subject_id"));
                            }, schoolId);
                }
                return result;
            });
        }

        Unit unit(String text) {
            String f = fold(text);
            Unit u = units.get(f);
            if (u == null && UNIT_ALIASES.containsKey(f)) {
                u = units.get(UNIT_ALIASES.get(f));
            }
            return u;
        }
    }

    // ------------------------------------------------------------------ tiện ích

    private static String typeCode(String physicalOrDigital) {
        return "DIGITAL".equals(physicalOrDigital) ? "PM" : "LEARNING_SUPPORT".equals(physicalOrDigital) ? "HL" : "TB";
    }

    static String statusOf(List<Message> messages, String base) {
        if (messages.stream().anyMatch(m -> "error".equals(m.level()))) {
            return ERROR;
        }
        if (EXISTS.equals(base)) {
            return EXISTS;
        }
        return messages.isEmpty() ? OK : WARNING;
    }

    static String text(Map<String, String> data, String key) {
        String v = data.get(key);
        if (v == null) {
            return null;
        }
        v = TextNormalizer.normalize(v.replace(' ', ' ')).replaceAll("\\s{2,}", " ");
        return v.isEmpty() ? null : v;
    }

    /**
     * Khoá một lớp: tên lớp + năm học. Năm học quy về cặp năm ("26-27", "2026 - 2027", "Năm học 2026-2027" đều là
     * "2026-2027") — so nguyên văn thì hai cách ghi cùng một năm bị coi là hai lớp, và lớp đã có (khoá theo năm của hệ
     * thống) không bao giờ khớp.
     */
    static String classKey(Map<String, String> data) {
        String code = text(data, "code");
        return code == null ? null : classKey(code, text(data, "year"));
    }

    static String classKey(String code, String year) {
        String key = year == null ? null : schoolYearKey(year);
        return upper(code) + "|" + (key != null ? key : year == null ? "" : year.replaceAll("\\s", ""));
    }

    /**
     * Khoá so trùng số serial — đúng dạng hồ sơ lưu ({@link FieldRule#SERIAL} bỏ khoảng trắng, chữ hoa), nên "ab 12" ở
     * tệp và "AB12" đã lưu là một serial.
     */
    static String serialKey(String serial) {
        String key = FieldRule.SERIAL.normalize(serial);
        return EquipmentService.normalizeSerial(key);
    }

    static String upper(String s) {
        return s == null ? null : s.trim().toUpperCase(Locale.ROOT);
    }

    /** Tên loại phòng cũ (trước danh mục CSVC 192) → mã loại mới; tệp nhập làm từ mẫu cũ vẫn ghi tên cũ. */
    private static final Map<String, String> LEGACY_ROOM_TYPES = Map.of(
            "PHONG_MAY_TINH", "PHONG_MAY",
            "PHONG_MAY", "PHONG_MAY",
            "KHO_THIET_BI", "KHO",
            "KHO", "KHO",
            "KHAC", "KHAC",
            "PHONG_CHUC_NANG", "PHONG_CHUC_NANG");

    /** "Phòng bộ môn" / "Phòng thí nghiệm" cũ: loại phòng bộ môn theo MÔN của phòng (khoá là {@link #norm} tên môn). */
    private static final Map<String, String> SUBJECT_ROOM_TYPES = Map.ofEntries(
            Map.entry("AM_NHAC", "PHONG_HOC_BO_MON_AM_NHAC"),
            Map.entry("MI_THUAT", "PHONG_HOC_BO_MON_MY_THUAT"),
            Map.entry("KHOA_HOC", "PHONG_HOC_BO_MON_KHOA_HOC_CONG_NGHE"),
            Map.entry("KHOA_HOC_TIEU_HOC", "PHONG_HOC_BO_MON_KHOA_HOC_CONG_NGHE"),
            Map.entry("TIN_HOC", "PHONG_MAY"),
            Map.entry("TIENG_ANH", "PHONG_HOC_BO_MON_NGOAI_NGU"),
            Map.entry("NGOAI_NGU", "PHONG_HOC_BO_MON_NGOAI_NGU"),
            Map.entry("NGOAI_NGU_KHAC", "PHONG_HOC_BO_MON_NGOAI_NGU"),
            Map.entry("CONG_NGHE", "PHONG_HOC_BO_MON_CONG_NGHE"),
            Map.entry("KHOA_HOC_TU_NHIEN", "PHONG_HOC_BO_MON_KHOA_HOC_TU_NHIEN"),
            Map.entry("LICH_SU_VA_DIA_LI", "PHONG_HOC_BO_MON_KHOA_HOC_XA_HOI"),
            Map.entry("KHOA_HOC_XA_HOI", "PHONG_HOC_BO_MON_KHOA_HOC_XA_HOI"),
            Map.entry("VAT_LI", "PHONG_BO_MON_VAT_LY"),
            Map.entry("HOA_HOC", "PHONG_BO_MON_HOA_HOC"),
            Map.entry("SINH_HOC", "PHONG_BO_MON_SINH_HOC"));

    /** Loại phòng ghi theo tên cũ → loại CSVC mới; {@code null} khi không ghép được. */
    private static Long legacyRoomType(Context ctx, String typeText, String subjectText) {
        String folded = fold(typeText);
        String code = LEGACY_ROOM_TYPES.get(folded);
        if (code == null && ("PHONG_BO_MON".equals(folded) || "PHONG_THI_NGHIEM".equals(folded)) && subjectText != null) {
            code = SUBJECT_ROOM_TYPES.get(norm(subjectText));
        }
        return code == null ? null : ctx.roomTypes.get(fold(code));
    }

    static String fold(String s) {
        return ImportValues.fold(s);
    }

    /** Có chữ số 0–9 (như \d của regex) — duyệt một lượt thay cho matches(".*\\d.*") vốn phải thử lui. */
    private static boolean hasAsciiDigit(String s) {
        return s.chars().anyMatch(c -> c >= '0' && c <= '9');
    }

    /** Chuẩn hoá tên để so: bỏ dấu, hoa thường, và i/y cuối âm tiết (kỹ/kĩ, lý/lí, Mỹ/Mĩ). */
    static String norm(String s) {
        return fold(s).replaceAll("(?<=[BCDGHKLMNPQRSTVX])Y(?=_|$)", "I").replaceAll("(?:^_)|(?:_$)", "");
    }

    /** Tên là hoá chất. Bỏ dấu thì "Đầu ghi hình" thành "DAU_…" như "Dầu": chữ Đ ở đầu tên không phải dầu. */
    static boolean chemicalName(String name) {
        String folded = fold(name);
        boolean startsWithD = name.strip().toUpperCase(Locale.ROOT).startsWith("Đ");
        return CHEMICAL_WORDS.matcher(folded).find() && !(folded.startsWith("DAU_") && startsWithD);
    }

    /** Các công thức hoá học trong một tên, chỉ những cái gồm toàn nguyên tố thật và có ít nhất hai nguyên tố. */
    static List<String> formulas(String name) {
        List<String> result = new ArrayList<>();
        Matcher m = FORMULA.matcher(name);
        while (m.find()) {
            String f = m.group(1);
            Matcher e = ELEMENT.matcher(f);
            Set<String> symbols = new HashSet<>();
            boolean real = true;
            while (e.find()) {
                if (!ELEMENTS.contains(e.group())) {
                    real = false;
                }
                symbols.add(e.group());
            }
            // "CKC", "HS", "GV" là chữ viết tắt, không phải chất: toàn chữ hoa không số thì bỏ (trừ KI, CO…).
            boolean acronym = f.matches("[A-Z]{3,}") || f.matches("[A-Z]{2}") && !TWO_LETTER.contains(f);
            if (real && !acronym && (symbols.size() >= 2 || hasAsciiDigit(f) && symbols.size() >= 1 && f.length() > 2)) {
                result.add(f.replace("·", "."));
            }
        }
        return result;
    }

    private static String join(List<Integer> rows) {
        return String.join(", ", rows.stream().map(String::valueOf).toList());
    }
}
