package com.g123.sfems.module.school.intake;

import com.g123.sfems.domain.catalog.enums.AssetCategory;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.equipmentcatalog.TrackingType;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.PhysicalDigitalType;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.intake.EquipmentIntakeDocument;
import com.g123.sfems.domain.school.intake.EquipmentIntakeLine;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.base.dto.RefSummary;
import com.g123.sfems.module.school.voucher.VoucherForms;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Phiếu ghi tăng trả về giao diện, kèm các dòng và hoá đơn. */
public record EquipmentIntakeResponse(
        Long id,
        String code,
        RefSummary school,
        LocalDate intakeDate,
        String documentNo,
        LocalDate documentDate,
        String supplier,
        FundingSource fundingSource,
        RefSummary originSource,
        String originNote,
        RefSummary schoolYear,
        /** Phiếu nghiệp vụ đã sinh ra phiếu này, null là lập tay. */
        Source source,
        RefSummary acquisitionMethod,
        Integer warrantyMonths,
        String note,
        VoucherStatus status,
        ApprovalStep approvalStep,
        Instant submittedAt,
        Instant confirmedAt,
        String cancelReason,
        String returnNote,
        String rejectReason,
        List<Line> lines,
        /** Các số tổng tính ở server để màn hình không phải tự cộng. */
        Integer lineCount,
        Integer totalReceived,
        BigDecimal totalAmount,
        Integer generatedCount,
        Instant createdAt,
        Instant updatedAt,
        /** Người lập phiếu, null nếu tài khoản đã bị xoá. */
        RefSummary createdBy,
        Map<String, Object> details,
        @JsonProperty("_can") Map<String, Boolean> can,
        @JsonProperty("_actions") Set<String> actions,
        /** Hoá đơn của phiếu, dòng trỏ tới qua {@code Line.documentId}. */
        List<Document> documents,
        /** Số loại thiết bị khác nhau. Một thiết bị tách hai đơn giá vẫn là một loại. */
        Integer kindCount) {

    /** Một hoá đơn của phiếu. */
    public record Document(Long id, Integer docNo, String supplier, String taxCode, String documentNo, LocalDate documentDate,
            FundingSource fundingSource, String fundingNote, RefSummary acquisitionMethod, String acquisitionNote, String contact) {

        static Document from(EquipmentIntakeDocument d) {
            return new Document(d.getId(), d.getDocNo(), d.getSupplier(), d.getTaxCode(), d.getDocumentNo(), d.getDocumentDate(),
                    d.getFundingSource(), d.getFundingNote(), RefSummary.of(d.getAcquisitionMethod()), d.getAcquisitionNote(),
                    d.getContact());
        }
    }

    /** Phiếu nguồn. {@code resource} là tên resource, giao diện dùng để dẫn sang màn chi tiết. */
    public record Source(String resource, Long id, String code) {
    }

    /** Một dòng phiếu. {@code trackingType} cho biết dòng sinh từng hồ sơ hay một hồ sơ mang cả số lượng. */
    public record Line(
            Long id,
            Integer lineNo,
            RefSummary catalog,
            String name,
            TrackingType trackingType,
            RefSummary unit,
            PhysicalDigitalType physicalOrDigital,
            AssetCategory assetCategory,
            Integer documentQuantity,
            Integer receivedQuantity,
            String varianceReason,
            BigDecimal unitPrice,
            BigDecimal amount,
            RefSummary room,
            Integer generatedCount,
            Map<String, Object> details,
            // Giá trị riêng của dòng, null là theo đầu phiếu.
            String supplier,
            String documentNo,
            LocalDate documentDate,
            FundingSource fundingSource,
            String fundingNote,
            RefSummary acquisitionMethod,
            String acquisitionNote,
            Integer warrantyMonths,
            String model,
            String manufacturer,
            String otherInfo,
            LocalDate expiryDate,
            // Quy cách bao bì và số lượng sau quy đổi, theo đơn vị của thiết bị.
            RefSummary packUnit,
            BigDecimal packSize,
            BigDecimal stockQuantity,
            // Số serial theo thứ tự từng cái.
            List<String> serialNumbers,
            // Phòng nhận của từng cái theo vị trí, null là theo phòng nhận của dòng.
            List<Long> unitRoomIds,
            List<String> unitModels,
            List<String> unitManufacturers,
            List<Integer> unitWarrantyMonths,
            List<String> unitOtherInfos,
            // Hoá đơn của dòng.
            Long documentId) {

        static Line from(EquipmentIntakeLine line) {
            BigDecimal price = line.getUnitPrice();
            return new Line(
                    line.getId(),
                    line.getLineNo(),
                    RefSummary.of(line.getCatalog()),
                    line.getName(),
                    line.getCatalog().getTrackingType(),
                    RefSummary.of(line.getCatalog().getUnit()),
                    line.getPhysicalOrDigital(),
                    line.getAssetCategory(),
                    line.getDocumentQuantity(),
                    line.getReceivedQuantity(),
                    line.getVarianceReason(),
                    price,
                    price == null ? null : price.multiply(BigDecimal.valueOf(line.getReceivedQuantity())),
                    RefSummary.of(line.getRoom()),
                    line.getGeneratedCount(),
                    VoucherForms.read(line.getDetails()),
                    line.getSupplier(),
                    line.getDocumentNo(),
                    line.getDocumentDate(),
                    line.getFundingSource(),
                    line.getFundingNote(),
                    RefSummary.of(line.getAcquisitionMethod()),
                    line.getAcquisitionNote(),
                    line.getWarrantyMonths(),
                    line.getModel(),
                    line.getManufacturer(),
                    line.getOtherInfo(),
                    line.getExpiryDate(),
                    RefSummary.of(line.getPackUnit()),
                    line.getPackSize(),
                    line.stockQuantity(),
                    line.serialSlots(),
                    line.unitRoomSlots(),
                    line.unitModels(),
                    line.unitManufacturers(),
                    line.unitWarrantyMonths(),
                    line.unitOtherInfos(),
                    line.documentId());
        }
    }

    public static EquipmentIntakeResponse from(EquipmentIntake item, Map<String, Boolean> can, Set<String> actions,
            RefSummary createdBy) {
        School school = item.getSchool();
        List<Line> lines = item.getLines().stream().map(Line::from).toList();

        // Chỉ cộng số lượng khi mọi dòng cùng đơn vị tính, khác đơn vị thì để null.
        boolean oneUnit = lines.stream().map(l -> l.unit() == null ? null : l.unit().id()).distinct().count() <= 1;
        Integer totalReceived = oneUnit ? lines.stream().mapToInt(Line::receivedQuantity).sum() : null;
        // Số hồ sơ đã sinh: quản lý từng cái thì mỗi cái một hồ sơ, vật tư tiêu hao thì cả dòng một hồ sơ.
        int generated = lines.stream()
                .mapToInt(l -> l.generatedCount() == null ? 0 : l.trackingType() == TrackingType.SERIAL ? l.generatedCount()
                        : (l.generatedCount() > 0 ? 1 : 0))
                .sum();
        BigDecimal totalAmount = lines.stream()
                .map(Line::amount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new EquipmentIntakeResponse(
                item.getId(), item.getCode(),
                new RefSummary(school.getId(), school.getCode(), school.getName()),
                item.getIntakeDate(), item.getDocumentNo(), item.getDocumentDate(),
                item.getSupplier(), item.getFundingSource(),
                RefSummary.of(item.getOriginSource()), item.getOriginNote(),
                RefSummary.of(item.getSchoolYear()),
                item.getSourceResource() == null ? null
                        : new Source(item.getSourceResource(), item.getSourceId(), item.getSourceCode()),
                RefSummary.of(item.getAcquisitionMethod()),
                item.getWarrantyMonths(), item.getNote(), item.getStatus(), item.getApprovalStep(),
                item.getSubmittedAt(), item.getCompletedAt(), item.getCancelReason(),
                item.getReturnNote(), item.getRejectReason(),
                lines, lines.size(), totalReceived, totalAmount, generated,
                item.getCreatedAt(), item.getUpdatedAt(), createdBy,
                VoucherForms.read(item.getDetails()),
                can, actions,
                item.getDocuments().stream().map(Document::from).toList(),
                (int) lines.stream().map(l -> l.catalog() == null ? null : l.catalog().id()).distinct().count());
    }
}
