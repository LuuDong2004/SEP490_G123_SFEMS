package com.g123.sfems.domain.catalog.originsource;

import static com.g123.sfems.domain.catalog.enums.FundingSource.DEVELOPMENT_FUND;
import static com.g123.sfems.domain.catalog.enums.FundingSource.OTHER;
import static com.g123.sfems.domain.catalog.enums.FundingSource.REVENUE;
import static com.g123.sfems.domain.catalog.enums.FundingSource.SPONSORSHIP;
import static com.g123.sfems.domain.catalog.enums.FundingSource.STATE_BUDGET;
import static com.g123.sfems.domain.catalog.enums.FundingSource.TUITION;
import static com.g123.sfems.domain.catalog.enums.FundingSource.UNDETERMINED;

import com.g123.sfems.domain.catalog.enums.FundingSource;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Luật của bảy nguồn hình thành: đi với nguồn kinh phí nào, có bắt buộc kinh phí, có hình thức mua sắm không.
 * Bảng {@code origin_sources} có đúng bảy dòng, nối với enum này qua {@code system_key}.
 * Màn hình đọc luật qua {@code GET /api/origin_sources/rules}, không chép lại ở frontend.
 */
public enum OriginRule {
    /**
     * Mua theo kế hoạch mua sắm của Sở / UBND. Khi trình, phiếu phải gắn với một đề xuất của trường nằm trong kế
     * hoạch ({@code EquipmentIntakeService.requirePlanLink}).
     */
    MUA_SAM("Kế hoạch mua sắm", FundingRequired.ALWAYS, false, true,
            STATE_BUDGET, TUITION, REVENUE, DEVELOPMENT_FUND, SPONSORSHIP, OTHER),
    /** Trường tự mua ngoài kế hoạch. Vẫn cần hoá đơn, đơn giá, hình thức mua sắm nhưng không phải chọn kế hoạch. */
    MUA_NGOAI_KH("Trường tự mua sắm", FundingRequired.ALWAYS, false, true,
            STATE_BUDGET, TUITION, REVENUE, DEVELOPMENT_FUND, SPONSORSHIP, OTHER),
    /** Cấp trên mua sắm rồi bàn giao theo quyết định. Dùng tiền ngân sách, trường không có hoá đơn. */
    PHAN_BO("Được cấp phát, bàn giao", FundingRequired.ALWAYS, false, false,
            STATE_BUDGET),
    TANG_TAI_TRO("Được tặng, tài trợ", FundingRequired.ALWAYS, false, false,
            SPONSORSHIP),
    /** Thấy khi kiểm kê mà sổ không có, thường không rõ tiền từ đâu nên không bắt buộc nguồn kinh phí. */
    KIEM_KE_THUA("Kiểm kê thừa", FundingRequired.NEVER, false, false,
            STATE_BUDGET, TUITION, REVENUE, DEVELOPMENT_FUND, SPONSORSHIP, OTHER),
    /** Giáo viên, học sinh tự làm. Chỉ phải khai nguồn kinh phí khi có mua vật tư. */
    TU_LAM("Đơn vị tự làm", FundingRequired.WHEN_COST, false, false,
            STATE_BUDGET, TUITION, REVENUE, DEVELOPMENT_FUND, SPONSORSHIP, OTHER),
    KHAC("Khác", FundingRequired.ALWAYS, true, false,
            STATE_BUDGET, TUITION, REVENUE, DEVELOPMENT_FUND, SPONSORSHIP, OTHER);

    /** Khi nào một dòng ghi tăng phải có nguồn kinh phí. */
    public enum FundingRequired {
        ALWAYS,
        /** Chỉ khi dòng có chi phí (đơn giá lớn hơn 0). */
        WHEN_COST,
        NEVER
    }

    private final String label;
    private final FundingRequired fundingRequired;
    private final boolean noteRequired;
    private final boolean acquisitionMethod;
    private final List<FundingSource> fundingSources;

    OriginRule(String label, FundingRequired fundingRequired, boolean noteRequired, boolean acquisitionMethod,
            FundingSource... fundingSources) {
        this.label = label;
        this.fundingRequired = fundingRequired;
        this.noteRequired = noteRequired;
        this.acquisitionMethod = acquisitionMethod;
        this.fundingSources = List.of(fundingSources);
    }

    /** Tên nguồn hình thành, trùng tên dòng tương ứng trong {@code origin_sources}. */
    public String label() {
        return label;
    }

    public FundingRequired fundingRequired() {
        return fundingRequired;
    }

    /** Nguồn "Khác" phải ghi rõ là nguồn gì. */
    public boolean noteRequired() {
        return noteRequired;
    }

    /** Có khai hình thức mua sắm không, chỉ hàng mua mới có. */
    public boolean acquisitionMethod() {
        return acquisitionMethod;
    }

    /**
     * Khoá các hình thức mua sắm không đi với nguồn này. Hàng mua thì không "Được cấp", "Tặng/biếu".
     * Trường tự mua thì không "Mua sắm tập trung" vì đó là việc của cấp trên.
     */
    public java.util.Set<String> excludedAcquisitionMethods() {
        return switch (this) {
            case MUA_SAM -> java.util.Set.of("DUOC_CAP", "TANG");
            case MUA_NGOAI_KH -> java.util.Set.of("TAP_TRUNG", "DUOC_CAP", "TANG");
            default -> java.util.Set.of();
        };
    }

    /** Hình thức mua sắm có bị loại với nguồn này không, hình thức không có khoá hệ thống thì không bị loại. */
    public boolean excludesAcquisitionMethod(String systemKey) {
        return systemKey != null && excludedAcquisitionMethods().contains(systemKey);
    }

    /** Hàng mua, trong hay ngoài kế hoạch: bắt buộc nhà cung cấp, hoá đơn và đơn giá lớn hơn 0. */
    public boolean purchase() {
        return this == MUA_SAM || this == MUA_NGOAI_KH;
    }

    /** Các nguồn kinh phí chọn được, theo thứ tự hiển thị. */
    public List<FundingSource> fundingSources() {
        return fundingSources;
    }

    /**
     * Nguồn kinh phí này có đi được với nguồn hình thành này không.
     * "Chưa xác định nguồn" hợp lệ ở nơi nguồn kinh phí không luôn bắt buộc, vì đó là giá trị ghi khi để trống.
     */
    public boolean allows(FundingSource funding) {
        return fundingSources.contains(funding)
                || (funding == UNDETERMINED && fundingRequired != FundingRequired.ALWAYS);
    }

    /** Dòng có đơn giá này thì có phải khai nguồn kinh phí không. */
    public boolean requiresFunding(BigDecimal unitPrice) {
        return switch (fundingRequired) {
            case ALWAYS -> true;
            case WHEN_COST -> unitPrice != null && unitPrice.signum() > 0;
            case NEVER -> false;
        };
    }

    /** Luật ứng với một dòng danh mục, tra theo khoá hệ thống. Rỗng nếu dòng không thuộc bảy nguồn cố định. */
    public static Optional<OriginRule> of(OriginSource origin) {
        if (origin == null || origin.getSystemKey() == null) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(r -> r.name().equals(origin.getSystemKey())).findFirst();
    }
}
