package com.g123.sfems.domain.catalog.enums;

/**
 * Nguồn kinh phí: năm nguồn chuẩn, "Nguồn khác" và "Chưa xác định nguồn".
 * Nguồn nào chọn được là do nguồn hình thành của phiếu, xem {@link com.g123.sfems.domain.catalog.originsource.OriginRule}.
 * Database lưu tên hằng nên đổi tên phải kèm changelog đổi dữ liệu. Mã NKP001… chỉ để hiển thị.
 */
public enum FundingSource implements LabeledEnum {
    STATE_BUDGET("NKP001", "Ngân sách"),
    TUITION("NKP002", "Học phí"),
    REVENUE("NKP003", "Nguồn thu sự nghiệp"),
    DEVELOPMENT_FUND("NKP004", "Quỹ phát triển sự nghiệp"),
    SPONSORSHIP("NKP005", "Tài trợ"),
    /** Nguồn có thật nhưng ngoài năm nguồn chuẩn, khác với "Chưa xác định nguồn". */
    OTHER("NKP006", "Nguồn khác"),
    UNDETERMINED("NKP007", "Chưa xác định nguồn");

    private final String code;
    private final String label;

    FundingSource(String code, String label) {
        this.code = code;
        this.label = label;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String label() {
        return label;
    }

    /** Người dùng chọn được nguồn này không. "Chưa xác định nguồn" chỉ do hệ thống ghi khi để trống. */
    public boolean selectable() {
        return this != UNDETERMINED;
    }

    /** Phải ghi rõ là nguồn nào thì báo cáo mới đọc được, chỉ áp dụng cho "Nguồn khác". */
    public boolean requiresNote() {
        return this == OTHER;
    }
}
