package com.g123.sfems.module.catalog.facilitystandard;

import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.legaldocument.LegalDocumentService;
import com.g123.sfems.domain.catalog.legaldocument.LegalDocument;
import com.g123.sfems.domain.catalog.facilitygroup.FacilityLevels;
import com.g123.sfems.domain.catalog.facilitystandard.FacilityStandardRule;
import com.g123.sfems.domain.catalog.roomtype.RoomType;
import com.g123.sfems.module.catalog.base.CatalogService;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.catalog.roomtype.RoomTypeService;
import com.g123.sfems.module.organization.school.service.CallerSchoolLevel;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc chuẩn CSVC: mỗi bộ (loại, cấp, mức) có một quy tắc và phải có ít nhất một điều kiện.
 * Chỉ nhận loại CSVC của Sở có áp cho cấp đã chọn. Mã, tên, thứ tự do lớp này sinh.
 */
@Service
public class FacilityStandardRuleService
        extends CatalogService<FacilityStandardRule, FacilityStandardRuleRequest, FacilityStandardRulePatchRequest> {

    private final FacilityStandardRuleRepository rules;
    private final RoomTypeService roomTypes;
    private final CallerSchoolLevel callerLevel;
    private final LegalDocumentService legalDocuments;

    public FacilityStandardRuleService(FacilityStandardRuleRepository repository, RowLevelSecurity rowLevel,
            RoomTypeService roomTypes, CallerSchoolLevel callerLevel, LegalDocumentService legalDocuments) {
        super(repository, rowLevel, FacilityStandardRule.class, FacilityStandardRule::new, "Chuẩn CSVC");
        this.rules = repository;
        this.roomTypes = roomTypes;
        this.callerLevel = callerLevel;
        this.legalDocuments = legalDocuments;
    }

    @Override
    protected String codeTarget() {
        return null;
    }

    @Override
    @Transactional
    public FacilityStandardRule create(FacilityStandardRuleRequest request) {
        RoomType type = resolveType(request.roomType() == null ? null : request.roomType().id(), request.levelCode());
        String level = level(request.levelCode());
        String tier = tier(request.tier());
        String code = codeOf(type, level, tier);
        requireFree(code, null);
        return super.create(request.derived(code, type.getName(), sortOrderOf(type, level, tier)));
    }

    @Override
    @Transactional
    public FacilityStandardRule update(Long id, FacilityStandardRulePatchRequest request) {
        return super.update(id, request.withoutDerived());
    }

    @Override
    protected void applyCreate(FacilityStandardRule item, FacilityStandardRuleRequest request) {
        item.setRoomType(resolveType(request.roomType().id(), request.levelCode()));
        item.setLevelCode(level(request.levelCode()));
        item.setTier(tier(request.tier()));
        item.setMinCount(request.minCount());
        item.setCountPerClass(request.countPerClass());
        item.setMinRoomArea(request.minRoomArea());
        item.setAreaPerStudent(request.areaPerStudent());
        item.setMinTotalArea(request.minTotalArea());
        item.setLargeClassFrom(request.largeClassFrom());
        item.setLargeMinCount(request.largeMinCount());
        item.setStudentPercent(request.studentPercent());
        item.setOnlyIfPresent(request.onlyIfPresent());
        item.setLegalBasis(blankToNull(request.legalBasis()));
        applyDocuments(item, request.legalDocuments());
        requireCondition(item);
    }

    @Override
    protected void applyUpdate(FacilityStandardRule item, FacilityStandardRulePatchRequest request) {
        String level = request.levelCode() == null ? item.getLevelCode() : level(request.levelCode());
        RoomType type = request.roomType() == null || request.roomType().id() == null ? item.getRoomType()
                : resolveType(request.roomType().id(), level);
        if (!FacilityLevels.applies(type.getLevels(), level)) {
            throw new FieldValidationException("levelCode", "Loại CSVC này không áp cho cấp " + level);
        }
        String tier = request.tier() == null ? item.getTier() : tier(request.tier());
        String code = codeOf(type, level, tier);
        if (!code.equalsIgnoreCase(item.getCode())) {
            // Kiểm trước khi gán, vì truy vấn kiểm trùng làm Hibernate flush bản ghi đang sửa.
            requireFree(code, item.getId());
        }
        item.setRoomType(type);
        item.setLevelCode(level);
        item.setTier(tier);
        item.setCode(code);
        item.setName(type.getName());
        item.setSortOrder(sortOrderOf(type, level, tier));
        // Form gửi đủ các điều kiện, trống là bỏ điều kiện đó.
        item.setMinCount(request.minCount());
        item.setCountPerClass(request.countPerClass());
        item.setMinRoomArea(request.minRoomArea());
        item.setAreaPerStudent(request.areaPerStudent());
        item.setMinTotalArea(request.minTotalArea());
        item.setLargeClassFrom(request.largeClassFrom());
        item.setLargeMinCount(request.largeMinCount());
        item.setStudentPercent(request.studentPercent());
        item.setOnlyIfPresent(request.onlyIfPresent());
        item.setLegalBasis(blankToNull(request.legalBasis()));
        applyDocuments(item, request.legalDocuments());
        requireCondition(item);
    }

    @Override
    protected Specification<FacilityStandardRule> extraFilters(ListParams params) {
        List<Specification<FacilityStandardRule>> specs = new ArrayList<>();
        specs.add(CatalogSpecifications.referenceFilter(params, "roomType"));
        for (ListParams.Criterion c : params.filters()) {
            String value = c.value() == null ? "" : c.value().trim();
            switch (c.field()) {
                case "levelCode" -> specs.add((root, q, cb) -> cb.equal(root.get("levelCode"), value));
                case "tier" -> specs.add((root, q, cb) -> cb.equal(root.get("tier"), value));
                case "group.id" -> {
                    Long id = parseId(value);
                    if (id != null) {
                        specs.add((root, q, cb) -> cb.equal(root.get("roomType").get("group").get("id"), id));
                    }
                }
                default -> {
                }
            }
        }
        // Tài khoản trường chỉ thấy chuẩn đúng cấp học của trường mình.
        String level = callerLevel.educationLevelCode();
        if (level != null) {
            specs.add((root, q, cb) -> cb.equal(root.get("levelCode"), level));
        }
        return Specification.allOf(specs);
    }

    /**
     * Lưu chuẩn của một loại ở một cấp, đủ ba mức trong một transaction.
     * Mức có điều kiện thì tạo hoặc sửa quy tắc, mức để trống thì ngừng dùng quy tắc đang có.
     * Lỗi báo kèm mức, ví dụ {@code MIN.minCount}, để màn hình chỉ đúng cột.
     */
    @Transactional
    public List<FacilityStandardRule> saveType(Long roomTypeId, FacilityStandardTypeRequest request) {
        String level = level(request.levelCode());
        RoomType type = resolveType(roomTypeId, level);
        IdRef ref = new IdRef(type.getId());
        List<FacilityStandardRule> saved = new ArrayList<>();
        // Chặn khai trùng mức, nếu không khối sau sẽ ghi đè khối trước mà người dùng không biết.
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (FacilityStandardTypeRequest.Tier x : request.tiers()) {
            String tier = tier(x.tier());
            if (!seen.add(tier)) {
                throw new FieldValidationException("tiers", "Mức " + tier + " khai hai lần trong một lần lưu");
            }
            FacilityStandardRule existing = rules.findByCodeIgnoreCase(codeOf(type, level, tier)).orElse(null);
            try {
                if (x.blank()) {
                    if (x.largeClassFrom() != null || x.largeMinCount() != null || x.studentPercent() != null) {
                        throw new FieldValidationException("minCount", "Vui lòng nhập ít nhất một điều kiện");
                    }
                    // Để trống một mức thì ngừng dùng quy tắc, không xoá.
                    if (existing != null && Boolean.TRUE.equals(existing.getActive())) {
                        getWritable(existing.getId()).setActive(false);
                    }
                    continue;
                }
                if (x.legalDocuments() == null || x.legalDocuments().isEmpty()) {
                    throw new FieldValidationException("legalDocuments", "Vui lòng chọn văn bản căn cứ");
                }
                // Ở lớp nền null là để nguyên, nên đổi sang chuỗi rỗng để xoá ghi chú.
                String note = x.note() == null ? "" : x.note();
                saved.add(existing == null
                        ? create(new FacilityStandardRuleRequest(null, type.getName(), null, true, note, ref, level, tier,
                                x.minCount(), x.countPerClass(), x.minRoomArea(), x.areaPerStudent(), x.minTotalArea(),
                                x.largeClassFrom(), x.largeMinCount(), x.studentPercent(), x.onlyIfPresent(),
                                x.legalDocuments(), x.legalBasis()))
                        : update(existing.getId(), new FacilityStandardRulePatchRequest(null, null, null, true, note, ref,
                                level, tier, x.minCount(), x.countPerClass(), x.minRoomArea(), x.areaPerStudent(),
                                x.minTotalArea(), x.largeClassFrom(), x.largeMinCount(), x.studentPercent(),
                                x.onlyIfPresent(), x.legalDocuments(), x.legalBasis())));
            } catch (FieldValidationException e) {
                String field = e.errors().keySet().iterator().next();
                throw new FieldValidationException(tier + "." + field, e.getMessage());
            }
        }
        return saved;
    }

    /** Gán văn bản căn cứ, {@code null} là để nguyên, danh sách gửi lên thay cả bộ. */
    private void applyDocuments(FacilityStandardRule item, List<IdRef> refs) {
        if (refs == null) {
            return;
        }
        List<LegalDocument> docs = refs.stream().filter(r -> r != null && r.id() != null).map(IdRef::id).distinct()
                .map(legalDocuments::get).toList();
        item.getLegalDocuments().clear();
        item.getLegalDocuments().addAll(docs);
    }

    /** Lấy loại CSVC của Sở có áp cho cấp đã chọn. Cấp lạ để {@link #level} báo lỗi. */
    private RoomType resolveType(Long id, String levelCode) {
        if (id == null) {
            throw new FieldValidationException("roomType", "Vui lòng chọn loại CSVC");
        }
        RoomType type = roomTypes.get(id);
        if (type.getSchoolId() != null) {
            throw new FieldValidationException("roomType", "Chỉ đặt chuẩn cho loại CSVC của Sở");
        }
        if (levelCode != null && FacilityLevels.ALL.contains(levelCode)
                && !FacilityLevels.applies(type.getLevels(), levelCode)) {
            throw new FieldValidationException("levelCode", "Loại CSVC này không áp cho cấp " + levelCode);
        }
        return type;
    }

    private static String level(String value) {
        if (value == null || !FacilityLevels.ALL.contains(value)) {
            throw new FieldValidationException("levelCode", "Cấp học không hợp lệ");
        }
        return value;
    }

    private static String tier(String value) {
        if (value == null || !FacilityStandardRule.TIERS.contains(value)) {
            throw new FieldValidationException("tier", "Mức không hợp lệ");
        }
        return value;
    }

    private static void requireCondition(FacilityStandardRule item) {
        if (item.getMinCount() == null && item.getCountPerClass() == null && item.getMinRoomArea() == null
                && item.getAreaPerStudent() == null && item.getMinTotalArea() == null) {
            throw new FieldValidationException("minCount", "Vui lòng nhập ít nhất một điều kiện");
        }
        if ((item.getLargeClassFrom() == null) != (item.getLargeMinCount() == null)) {
            throw new FieldValidationException(item.getLargeClassFrom() == null ? "largeClassFrom" : "largeMinCount",
                    "Khai đủ cả số lớp và số phòng của trường lớn");
        }
        // Không cho điều kiện bằng 0, muốn không xét thì để trống.
        positive("minCount", "Số phòng tối thiểu", item.getMinCount());
        positive("countPerClass", "Số phòng mỗi lớp", item.getCountPerClass());
        positive("minRoomArea", "Diện tích mỗi phòng", item.getMinRoomArea());
        positive("areaPerStudent", "Diện tích mỗi học sinh", item.getAreaPerStudent());
        positive("minTotalArea", "Tổng diện tích", item.getMinTotalArea());
        positive("largeClassFrom", "Trường lớn hơn số lớp", item.getLargeClassFrom());
        positive("largeMinCount", "Số phòng của trường lớn", item.getLargeMinCount());
        // Chặn số lớn bất thường, thường do gõ nhầm đơn vị hay dấu phẩy.
        if (item.getCountPerClass() != null && item.getCountPerClass().compareTo(BigDecimal.TEN) > 0) {
            throw new FieldValidationException("countPerClass", "Số phòng mỗi lớp tối đa 10");
        }
        if (item.getAreaPerStudent() != null && item.getAreaPerStudent().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new FieldValidationException("areaPerStudent", "Diện tích mỗi học sinh tối đa 100 m²");
        }
        if (item.getMinCount() != null && item.getLargeMinCount() != null
                && item.getLargeMinCount() < item.getMinCount()) {
            throw new FieldValidationException("largeMinCount",
                    "Số phòng của trường lớn không được ít hơn số phòng tối thiểu (" + item.getMinCount() + ")");
        }
        if (item.getStudentPercent() != null) {
            if (item.getAreaPerStudent() == null) {
                throw new FieldValidationException("studentPercent", "Chỉ khai khi có diện tích theo số học sinh");
            }
            if (item.getStudentPercent().signum() == 0) {
                throw new FieldValidationException("studentPercent", "Phần trăm học sinh phải lớn hơn 0");
            }
        }
    }

    private static void positive(String field, String label, Number value) {
        if (value != null && new BigDecimal(value.toString()).signum() <= 0) {
            throw new FieldValidationException(field, label + " phải lớn hơn 0");
        }
    }

    private void requireFree(String code, Long selfId) {
        rules.findByCodeIgnoreCase(code).filter(existing -> !Objects.equals(existing.getId(), selfId))
                .ifPresent(existing -> {
                    throw new FieldValidationException("tier", "Loại này đã có quy tắc ở cấp và mức đã chọn");
                });
    }

    /** Mã {@code <mã loại>.<cấp>.<mức>}. Mã loại quá dài thì dùng id loại để vừa 64 ký tự. */
    static String codeOf(RoomType type, String level, String tier) {
        String suffix = "." + level + "." + tier;
        String head = type.getCode();
        return head.length() + suffix.length() <= 64 ? head + suffix : "T" + type.getId() + suffix;
    }

    /** Khối × 10000 + loại × 10 + cấp × 3 + mức. */
    static int sortOrderOf(RoomType type, String level, String tier) {
        int group = type.getGroup() == null || type.getGroup().getSortOrder() == null ? 0
                : type.getGroup().getSortOrder();
        int order = type.getSortOrder() == null ? 0 : type.getSortOrder();
        return group * 10000 + order * 10 + FacilityLevels.ALL.indexOf(level) * 3
                + FacilityStandardRule.TIERS.indexOf(tier);
    }

    private static Long parseId(String value) {
        try {
            return value == null || value.isBlank() ? null : Long.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
