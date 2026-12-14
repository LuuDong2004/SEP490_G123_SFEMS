package com.g123.sfems.domain.school.intake;

import com.g123.sfems.domain.school.voucher.ApprovalFlowType;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.SchoolVoucher;
import com.g123.sfems.domain.catalog.acquisitionmethod.AcquisitionMethod;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.originsource.OriginSource;
import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.shared.security.rowlevel.RowLevelResource;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.BatchSize;

/**
 * Phiếu ghi tăng thiết bị của trường. Lãnh đạo trường duyệt xong thì thiết bị vào sổ.
 * Hai cột {@code confirmed_at}, {@code confirmed_by_id} là thời điểm và người hoàn tất phiếu.
 * Thông tin chung trên phiếu là mặc định cho các dòng, dòng nào khác thì khai riêng.
 */
@RowLevelResource("equipment_intakes")
@Entity
@Table(name = "equipment_intakes")
@AttributeOverride(name = "completedAt", column = @Column(name = "confirmed_at"))
@AttributeOverride(name = "completedById", column = @Column(name = "confirmed_by_id"))
public class EquipmentIntake extends SchoolVoucher {

    @Override
    public String numberPrefix() {
        return "NK";
    }

    @Override
    public LocalDate documentDate() {
        return intakeDate;
    }

    /** Phiếu ghi tăng chỉ duyệt ở cấp trường. Sở chỉ xem số liệu trên báo cáo. */
    @Override
    public List<ApprovalStep> approvalChain() {
        return ApprovalFlowType.EQUIPMENT_INTAKES.defaultSteps();
    }


    /** Ngày nhập hàng về trường. */
    @Column(name = "intake_date", nullable = false)
    private LocalDate intakeDate;

    /** Số hoá đơn, hợp đồng hoặc biên bản bàn giao. */
    @Column(name = "document_no", length = 100)
    private String documentNo;

    @Column(name = "document_date")
    private LocalDate documentDate;

    @Column(length = 255)
    private String supplier;

    @Enumerated(EnumType.STRING)
    @Column(name = "funding_source", length = 30)
    private FundingSource fundingSource;

    /**
     * Nguồn hình thành của cả phiếu. Quyết định nguồn kinh phí nào chọn được và có hình thức mua sắm hay không,
     * xem {@link com.g123.sfems.domain.catalog.originsource.OriginRule}.
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "origin_source_id")
    private OriginSource originSource;

    /** Ghi rõ khi nguồn hình thành là "Khác". */
    @Column(name = "origin_note", length = 255)
    private String originNote;

    /**
     * Năm học của lần ghi tăng, mặc định theo ngày nhập. Bắt buộc có khi trình vì báo cáo tăng giảm đọc theo năm học.
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "school_year_id")
    private SchoolYear schoolYear;

    /**
     * Phiếu đã sinh ra phiếu này (đề xuất mua sắm hoặc biên bản kiểm kê), trống cả ba là phiếu lập tay.
     * Có phiếu nguồn thì không đổi được nguồn hình thành.
     */
    @Column(name = "source_resource", length = 40)
    private String sourceResource;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "source_code", length = 50)
    private String sourceCode;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "acquisition_method_id")
    private AcquisitionMethod acquisitionMethod;

    /** Thời hạn bảo hành tính bằng tháng. Ngày hết hạn của từng thiết bị được tính từ ngày nhập lúc ghi tăng. */
    @Column(name = "warranty_months")
    private Integer warrantyMonths;

    /**
     * Các dòng thiết bị của phiếu, bỏ dòng khỏi danh sách là xoá ({@code orphanRemoval}).
     * LAZY vì {@code EquipmentIntakeLine.intake} đã EAGER, service nạp các dòng trước khi trả về.
     * {@code @BatchSize} để trang danh sách không tốn một câu truy vấn cho mỗi phiếu.
     */
    @OneToMany(mappedBy = "intake", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("lineNo ASC")
    @BatchSize(size = 50)
    private List<EquipmentIntakeLine> lines = new ArrayList<>();

    /** Các hoá đơn của phiếu. Cách nạp và xoá giống {@link #lines}. */
    @OneToMany(mappedBy = "intake", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("docNo ASC")
    @BatchSize(size = 50)
    private List<EquipmentIntakeDocument> documents = new ArrayList<>();

    public LocalDate getIntakeDate() {
        return intakeDate;
    }

    public void setIntakeDate(LocalDate intakeDate) {
        this.intakeDate = intakeDate;
    }

    public String getDocumentNo() {
        return documentNo;
    }

    public void setDocumentNo(String documentNo) {
        this.documentNo = documentNo;
    }

    public LocalDate getDocumentDate() {
        return documentDate;
    }

    public void setDocumentDate(LocalDate documentDate) {
        this.documentDate = documentDate;
    }

    public String getSupplier() {
        return supplier;
    }

    public void setSupplier(String supplier) {
        this.supplier = supplier;
    }

    public FundingSource getFundingSource() {
        return fundingSource;
    }

    public void setFundingSource(FundingSource fundingSource) {
        this.fundingSource = fundingSource;
    }

    public OriginSource getOriginSource() {
        return originSource;
    }

    public void setOriginSource(OriginSource originSource) {
        this.originSource = originSource;
    }

    public SchoolYear getSchoolYear() {
        return schoolYear;
    }

    public void setSchoolYear(SchoolYear schoolYear) {
        this.schoolYear = schoolYear;
    }

    public String getOriginNote() {
        return originNote;
    }

    public void setOriginNote(String originNote) {
        this.originNote = originNote;
    }

    public String getSourceResource() {
        return sourceResource;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public String getSourceCode() {
        return sourceCode;
    }

    public void setSource(String resource, Long id, String code) {
        this.sourceResource = resource;
        this.sourceId = id;
        this.sourceCode = code;
    }

    public AcquisitionMethod getAcquisitionMethod() {
        return acquisitionMethod;
    }

    public void setAcquisitionMethod(AcquisitionMethod acquisitionMethod) {
        this.acquisitionMethod = acquisitionMethod;
    }

    public Integer getWarrantyMonths() {
        return warrantyMonths;
    }

    public void setWarrantyMonths(Integer warrantyMonths) {
        this.warrantyMonths = warrantyMonths;
    }

    public List<EquipmentIntakeLine> getLines() {
        return lines;
    }

    public List<EquipmentIntakeDocument> getDocuments() {
        return documents;
    }

    /** Thay toàn bộ hoá đơn. Hoá đơn cũ phải giữ nguyên instance vì tệp đính kèm gắn theo id. */
    public void replaceDocuments(List<EquipmentIntakeDocument> replacement) {
        documents.clear();
        if (replacement != null) {
            for (EquipmentIntakeDocument document : replacement) {
                document.setIntake(this);
                documents.add(document);
            }
        }
    }

    /** Thay toàn bộ các dòng và gắn chúng về phiếu này. */
    public void replaceLines(List<EquipmentIntakeLine> replacement) {
        lines.clear();
        if (replacement != null) {
            for (EquipmentIntakeLine line : replacement) {
                line.setIntake(this);
                lines.add(line);
            }
        }
    }
}
