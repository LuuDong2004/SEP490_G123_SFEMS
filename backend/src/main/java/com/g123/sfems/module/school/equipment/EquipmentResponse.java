package com.g123.sfems.module.school.equipment;

import com.g123.sfems.domain.catalog.enums.AssetCategory;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.equipment.Equipment;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.AssetStatus;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.EquipmentCondition;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.PhysicalDigitalType;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.intake.EquipmentIntakeLine;
import com.g123.sfems.module.catalog.base.dto.RefSummary;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Hồ sơ thiết bị trả về giao diện. */
public record EquipmentResponse(
        Long id,
        String code,
        String name,
        Integer sortOrder,
        Boolean active,
        String note,
        RefSummary school,
        RefSummary catalog,
        /** Thiết bị ngoài danh mục của Sở, do trường tự thêm. */
        boolean outOfCatalog,
        /** Môn của thiết bị trong danh mục, môn chính đứng trước. */
        List<RefSummary> subjects,
        String trackingType,
        PhysicalDigitalType physicalOrDigital,
        AssetCategory assetCategory,
        String serialNumber,
        String model,
        String manufacturer,
        RefSummary unit,
        Boolean unitAllowsFraction,
        BigDecimal quantity,
        RefSummary originSource,
        RefSummary acquisitionMethod,
        FundingSource fundingSource,
        String originNote,
        String fundingNote,
        String acquisitionNote,
        Integer productionYear,
        Integer usageStartYear,
        LocalDate receivedDate,
        LocalDate purchaseDate,
        BigDecimal originalValue,
        LocalDate warrantyExpiry,
        LocalDate expiryDate,
        RefSummary room,
        RefSummary manager,
        EquipmentCondition condition,
        AssetStatus status,
        /** Phiếu ghi tăng đã sinh ra thiết bị, null với thiết bị nhập tay. Mã là số phiếu. */
        RefSummary intake,
        /** Nhà cung cấp và hoá đơn của dòng phiếu ghi tăng, null với thiết bị nhập tay. */
        IntakeDocument intakeDocument,
        /** Hồ sơ đã đủ thông tin chuẩn chưa. */
        Boolean profileComplete,
        /** Các thông tin còn thiếu của hồ sơ. */
        List<String> missingProfile,
        /** Mã trước khi được cấp mã chuẩn. */
        String legacyCode,
        Instant createdAt,
        Instant updatedAt,
        @JsonProperty("_can") Map<String, Boolean> can) {

    public static EquipmentResponse from(Equipment item, RowLevelSecurity rowLevel) {
        School school = item.getSchool();
        var unit = item.getUnit() != null ? item.getUnit() : item.getCatalog().getUnit();
        return new EquipmentResponse(
                item.getId(), item.getCode(), item.getName(), item.getSortOrder(),
                item.getActive(), item.getNote(),
                new RefSummary(school.getId(), school.getCode(), school.getName()),
                RefSummary.of(item.getCatalog()),
                item.getCatalog().getOwnerSchool() != null,
                Stream.concat(Stream.ofNullable(item.getCatalog().getSubject()),
                        item.getCatalog().getExtraSubjects().stream()).map(RefSummary::of).toList(),
                item.getCatalog().getTrackingType().name(),
                item.getPhysicalOrDigital(),
                item.getAssetCategory(), item.getSerialNumber(), item.getModel(), item.getManufacturer(),
                RefSummary.of(unit),
                unit == null ? null : unit.isAllowsFraction(),
                item.getQuantity(), RefSummary.of(item.getOriginSource()),
                RefSummary.of(item.getAcquisitionMethod()), item.getFundingSource(),
                item.getOriginNote(), item.getFundingNote(), item.getAcquisitionNote(),
                item.getProductionYear(), item.getUsageStartYear(), item.getReceivedDate(),
                item.getPurchaseDate(), item.getOriginalValue(),
                item.getWarrantyExpiry(), item.getExpiryDate(), RefSummary.of(item.getRoom()),
                RefSummary.of(item.getManager()), item.getCondition(), item.getStatus(),
                intakeOf(item), documentOf(item), item.isProfileComplete(), item.missingProfile(), item.getLegacyCode(),
                item.getCreatedAt(), item.getUpdatedAt(),
                rowLevel == null ? Map.of() : rowLevel.capabilities(item));
    }

    /**
     * Chứng từ của dòng phiếu ghi tăng. Tệp hoá đơn gắn theo {@code documentId}, phiếu cũ còn gắn theo {@code lineId}.
     */
    public record IntakeDocument(Long lineId, String supplier, String documentNo, LocalDate documentDate, Long documentId) {
    }

    private static IntakeDocument documentOf(Equipment item) {
        EquipmentIntakeLine line = item.getIntakeLine();
        if (line == null || line.getIntake() == null) {
            return null;
        }
        return new IntakeDocument(line.getId(), line.effectiveSupplier(), line.effectiveDocumentNo(),
                line.effectiveDocumentDate(), line.documentId());
    }

    /** Phiếu ghi tăng rút gọn của thiết bị. */
    private static RefSummary intakeOf(Equipment item) {
        EquipmentIntakeLine line = item.getIntakeLine();
        if (line == null || line.getIntake() == null) {
            return null;
        }
        EquipmentIntake intake = line.getIntake();
        return new RefSummary(intake.getId(), intake.getCode(),
                intake.getCode() == null ? "Phiếu ghi tăng nháp" : intake.getCode());
    }
}
