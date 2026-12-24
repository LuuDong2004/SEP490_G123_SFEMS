package com.g123.sfems.module.school.equipment;

import com.g123.sfems.module.catalog.base.CampusRule;
import org.springframework.beans.factory.annotation.Autowired;
import com.g123.sfems.module.school.facility.CampusScope;
import com.g123.sfems.domain.catalog.equipmentcatalog.TrackingType;
import com.g123.sfems.domain.catalog.originsource.OriginRule;
import com.g123.sfems.domain.catalog.originsource.OriginSource;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.equipment.Equipment;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.AssetStatus;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.EquipmentCondition;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.intake.EquipmentIntakeLine;
import com.g123.sfems.module.catalog.acquisitionmethod.AcquisitionMethodService;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.catalog.originsource.OriginSourceService;
import com.g123.sfems.module.catalog.unit.UnitService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.base.SchoolOwnedService;
import com.g123.sfems.domain.school.equipment.EquipmentHistory;
import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.module.school.equipment.history.EquipmentHistoryService;
import com.g123.sfems.module.school.voucher.InventoryFreeze;
import com.g123.sfems.module.school.equipment.history.EquipmentHistoryService.VoucherRef;
import com.g123.sfems.module.school.facility.RoomService;
import com.g123.sfems.shared.data.RecordAccess;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.rowlevel.Action;
import com.g123.sfems.module.school.staff.StaffService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import com.g123.sfems.shared.validation.FieldRule;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.hibernate.Hibernate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Sort;
import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.catalog.unit.Unit;
import com.g123.sfems.domain.catalog.enums.AssetCategory;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ hồ sơ thiết bị: khai tay, nhập từ tệp, sửa, xoá, cấp mã chuẩn và sinh thiết bị từ phiếu ghi tăng.
 * Phòng, người quản lý phải cùng trường với thiết bị. Vị trí, trạng thái, tình trạng chỉ đổi qua phiếu kiểm kê.
 */
@Service
public class EquipmentService extends SchoolOwnedService<Equipment, EquipmentRequest, EquipmentPatchRequest>
        implements RecordAccess {

    /** Trạng thái đã ra khỏi sổ (kiểm kê xác nhận mất). */
    public static final Set<AssetStatus> OFF_BOOK = EnumSet.of(AssetStatus.LOST);

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final EquipmentRepository repository;
    private final EquipmentCodeService codes;
    private final EquipmentCatalogService catalogs;
    private final UnitService units;
    private final OriginSourceService originSources;
    private final AcquisitionMethodService acquisitionMethods;
    private final RoomService rooms;
    private final StaffService staff;
    private final EquipmentHistoryService history;
    private final RowLevelSecurity scopes;

    private final OpeningBalance openingBalance;
    private final InventoryFreeze inventoryFreeze;

    @PersistenceContext
    private EntityManager em;

    public EquipmentService(
            EquipmentRepository repository,
            RowLevelSecurity rowLevel,
            SchoolService schools,
            RowLevelPrincipalResolver principals,
            EquipmentCodeService codes,
            EquipmentCatalogService catalogs,
            UnitService units,
            OriginSourceService originSources,
            AcquisitionMethodService acquisitionMethods,
            RoomService rooms,
            StaffService staff,
            EquipmentHistoryService history,
            OpeningBalance openingBalance,
            InventoryFreeze inventoryFreeze) {
        super(repository, rowLevel, Equipment.class, Equipment::new, "Thiết bị", schools, principals);
        this.repository = repository;
        this.codes = codes;
        this.catalogs = catalogs;
        this.units = units;
        this.originSources = originSources;
        this.acquisitionMethods = acquisitionMethods;
        this.rooms = rooms;
        this.staff = staff;
        this.history = history;
        this.scopes = rowLevel;
        this.openingBalance = openingBalance;
        this.inventoryFreeze = inventoryFreeze;
    }

    /** Đọc thiết bị để ghi: phải trong phạm vi và cơ sở của người gọi, ngoài cơ sở thì lỗi 422. */
    @Override
    public Equipment getWritable(Long id) {
        Equipment item = repository.findOne(scopes.byId(Equipment.class, Action.WRITE, id))
                .orElseThrow(() -> new ResourceNotFoundException("Equipment", id));
        requireCampus(item);
        return item;
    }

    /** Thiết bị còn trên sổ của một trường hoặc một phòng, trong phạm vi đọc và cơ sở của người gọi. */
    public List<Equipment> onRegister(Long schoolId, Long roomId) {
        Specification<Equipment> spec = scopes.<Equipment>scope(Equipment.class, Action.READ)
                .and(campusRead())
                .and((root, q, cb) -> cb.equal(root.get("school").get("id"), schoolId))
                .and((root, q, cb) -> cb.not(root.get("status").in(OFF_BOOK)));
        if (roomId != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("room").get("id"), roomId));
        }
        return repository.findAll(spec, Sort.by("code"));
    }

    /** Mã một thiết bị khác còn trên sổ của trường đang mang số serial này. Không có thì rỗng. */
    public Optional<String> serialHolder(Long schoolId, String serial, Long excludeId) {
        String key = normalizeSerial(serial);
        if (schoolId == null || key == null) {
            return Optional.empty();
        }
        return repository.codesWithSerial(schoolId, key, excludeId == null ? -1L : excludeId, OFF_BOOK)
                .stream().findFirst();
    }

    /** Chuẩn hoá số serial để so trùng: bỏ khoảng trắng hai đầu, viết thường, trống thì null. */
    public static String normalizeSerial(String serial) {
        if (serial == null || serial.isBlank()) {
            return null;
        }
        return serial.trim().toLowerCase(Locale.ROOT);
    }

    private void requireUniqueSerial(Equipment item) {
        if (item.getSchool() == null) {
            return;
        }
        serialHolder(item.getSchool().getId(), item.getSerialNumber(), item.getId()).ifPresent(code -> {
            throw new FieldValidationException("serialNumber",
                    "Số serial " + item.getSerialNumber().trim() + " đã có ở thiết bị " + code);
        });
    }

    @Override
    public String resource() {
        return "equipment";
    }

    /** Nạp trước các liên kết LAZY mà {@code EquipmentResponse} cần đọc. */
    @Override
    protected void loadForResponse(Equipment item) {
        Hibernate.initialize(item.getIntakeLine());
        Hibernate.initialize(item.getAcquisitionMethod());
        if (item.getCatalog() != null) {
            Hibernate.initialize(item.getCatalog().getExtraSubjects());
        }
    }

    @Override
    public void checkReadable(Long id) {
        get(id);
    }

    @Override
    public void checkWritable(Long id) {
        getWritable(id);
    }

    @Override
    protected void applyCreateOwned(Equipment item, EquipmentRequest request) {
        // Gộp khoảng trắng thừa giữa các chữ trong tên.
        item.setName(item.getName().replaceAll("\\s+", " "));
        item.setCatalog(catalogs.get(request.catalog().id()));
        catalogs.requireOwnedBy(item.getCatalog(), item.getSchool(), 0);
        // Không gửi thì lấy theo thiết bị trong danh mục.
        item.setPhysicalOrDigital(request.physicalOrDigital() != null
                ? request.physicalOrDigital()
                : item.getCatalog().getPhysicalOrDigital());
        item.setAssetCategory(request.assetCategory() != null
                ? request.assetCategory()
                : item.getCatalog().getAssetCategory());
        item.setSerialNumber(blankToNull(FieldRule.SERIAL.normalize(request.serialNumber())));
        requireUniqueSerial(item);
        item.setModel(blankToNull(request.model()));
        item.setManufacturer(blankToNull(request.manufacturer()));
        // Không gửi thì lấy theo danh mục: tệp nhập số dư không có cột đơn vị, thiếu đơn vị là hồ sơ chưa chuẩn.
        item.setUnit(request.unit() != null && request.unit().id() != null
                ? usableUnit(units.get(request.unit().id()), null)
                : item.getCatalog().getUnit());
        item.setQuantity(request.quantity());
        requireQuantityFitsUnit(item);
        item.setOriginSource(ref(request.originSource(), originSources::get));
        item.setAcquisitionMethod(ref(request.acquisitionMethod(), acquisitionMethods::get));
        item.setFundingSource(request.fundingSource());
        requireSourcesFit(item);
        item.setProductionYear(request.productionYear());
        item.setUsageStartYear(request.usageStartYear());
        item.setReceivedDate(request.receivedDate());
        item.setPurchaseDate(request.purchaseDate());
        item.setOriginalValue(request.originalValue());
        item.setWarrantyExpiry(request.warrantyExpiry());
        item.setExpiryDate(bulk(item) ? request.expiryDate() : null);
        requireDatesConsistent(item, NO_DATES);
        item.setRoom(ref(request.room(), rooms::get));
        item.setManager(ref(request.manager(), staff::get));
        item.setCondition(request.condition() != null ? request.condition() : EquipmentCondition.TOT);
        // Trạng thái tự suy theo phòng, không chọn tay. Trạng thái Mất chỉ đặt khi duyệt kiểm kê.
        item.setStatus(isStoreroom(item.getRoom()) ? AssetStatus.IN_STOCK : AssetStatus.IN_USE);
        requireRules(item);
        // Chỉ được khai khi trường chưa chốt số dư đầu kỳ, và không thêm vào phòng đang kiểm kê.
        openingBalance.requireOpen(item.getSchool().getId());
        inventoryFreeze.requirePlaceNotFrozen(item.getSchool().getId(),
                item.getRoom() == null ? null : item.getRoom().getId(), "room");

        // Không gõ mã hoặc gõ mã theo mẫu chuẩn: hệ thống cấp mã chuẩn. Mã không theo mẫu (tem cũ, sổ cũ) thì giữ
        // nguyên, hồ sơ báo thiếu mã chuẩn tới khi bấm "Cấp mã chuẩn".
        String typed = item.getCode() == null ? "" : item.getCode().trim();
        if (!typed.isEmpty() && !Equipment.STANDARD_CODE.matcher(typed).matches()) {
            item.setCode(typed);
            return;
        }
        String suggested = codes.parts(item.getSchool(), item.getCatalog(), item.getPhysicalOrDigital(),
                        item.getReceivedDate(), item.getPurchaseDate())
                .flatMap(parts -> codes.peek(item.getSchool(), parts))
                .orElse("");
        assignStandardCode(item);
        if (!typed.isEmpty() && !typed.equalsIgnoreCase(suggested)) {
            item.setLegacyCode(typed);
        }
    }

    /** Tạo thiết bị khi khai tay hoặc nhập từ tệp, ghi luôn dòng lịch sử vào sổ. */
    @Override
    @Transactional
    public Equipment create(EquipmentRequest request) {
        Equipment saved = super.create(request);
        history.event(saved, EquipmentHistory.Action.CAP_NHAT, null, "Vào sổ: số dư đầu kỳ (khai tay hoặc nhập từ tệp)"
                + (Equipment.STANDARD_CODE.matcher(saved.getCode()).matches() ? "" : ", mang mã cũ " + saved.getCode()));
        return saved;
    }

    /**
     * Chỉ xoá được hồ sơ đã ghi Mất, hoặc hồ sơ khai nhầm khi trường chưa chốt số dư đầu kỳ và chưa qua phiếu nào.
     * Thiết bị nằm trên phiếu kiểm kê chưa hoàn tất thì không xoá được.
     */
    @Override
    protected void beforeDelete(Equipment item) {
        requireNotOnLiveInventory(item);
        if (OFF_BOOK.contains(item.getStatus())) {
            return;
        }
        if (openingBalance.isOpen(item.getSchool().getId()) && !touchedByVoucher(item)) {
            return;
        }
        throw new FieldValidationException("status", openingBalance.isOpen(item.getSchool().getId())
                ? "Thiết bị đã qua phiếu hoặc kiểm kê nên không xoá được. Hồ sơ chỉ xoá được khi kiểm kê xác nhận Mất."
                : "Trường đã chốt số dư đầu kỳ: thiết bị trên sổ không xoá được. Hồ sơ chỉ xoá được khi kiểm kê xác nhận Mất.");
    }

    private void requireNotOnLiveInventory(Equipment item) {
        List<?> live = em.createNativeQuery("""
                        SELECT COALESCE(s.code, s.title) FROM inventory_lines l
                        JOIN inventory_sessions s ON s.id = l.session_id
                        WHERE l.equipment_id = :id AND s.status IN ('DRAFT', 'PENDING', 'APPROVED')
                        ORDER BY s.id LIMIT 1""")
                .setParameter("id", item.getId())
                .getResultList();
        if (!live.isEmpty()) {
            throw new FieldValidationException("status", ("Thiết bị đang nằm trên phiếu kiểm kê \"%s\" chưa hoàn tất. "
                    + "Xoá hồ sơ sau khi phiếu đó được duyệt hoặc huỷ.").formatted(live.get(0)));
        }
    }

    /** Đã có phiếu nào tác động tới thiết bị này chưa, tra theo lịch sử. */
    private boolean touchedByVoucher(Equipment item) {
        Number n = (Number) em.createNativeQuery(
                        "SELECT COUNT(*) FROM equipment_history WHERE equipment_id = :id AND voucher_resource IS NOT NULL")
                .setParameter("id", item.getId())
                .getSingleResult();
        return n.longValue() > 0;
    }

    /** Cấp mã chuẩn mới cho thiết bị. Báo lỗi khi thiếu dữ liệu sinh mã hoặc hết số. */
    private void assignStandardCode(Equipment item) {
        var parts = codes.parts(item.getSchool(), item.getCatalog(), item.getPhysicalOrDigital(),
                        item.getReceivedDate(), item.getPurchaseDate())
                .orElseThrow(() -> new FieldValidationException("catalog",
                        "Chưa cấp được mã chuẩn: trường chưa có mã hai ký tự hoặc môn của thiết bị chưa có mã dạy học"));
        item.setCode(codes.reserve(item.getSchool(), parts).orElseThrow(() -> new FieldValidationException(
                "catalog", "Đã hết số thứ tự 0001-9999 cho bộ mã %s.%s.%s.%s.xxx.%s trong năm".formatted(
                        parts.province(), parts.school(), parts.subject(), parts.type(), parts.year()))));
    }

    /** Thay mã cũ bằng mã chuẩn. Mã cũ chuyển sang {@code legacyCode} để tem cũ vẫn tra được. */
    @Transactional
    public Equipment standardizeCode(Long id) {
        Equipment item = getWritable(id);
        requireNotLost(item);
        inventoryFreeze.requireItemNotFrozen(item.getSchool().getId(),
                item.getRoom() == null ? null : item.getRoom().getId(), "code");
        if (Equipment.STANDARD_CODE.matcher(item.getCode()).matches()) {
            throw new FieldValidationException("code", "Thiết bị đã mang mã chuẩn " + item.getCode());
        }
        loadForResponse(item);
        String old = item.getCode();
        if (item.getLegacyCode() == null) {
            item.setLegacyCode(old);
        }
        assignStandardCode(item);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "code", old, item.getCode(), null,
                "Cấp mã chuẩn thay mã cũ " + old);
        return repository.persist(item);
    }

    /** Thiết bị đã ghi Mất chỉ xoá được, không sửa hồ sơ hay cấp mã. */
    private static void requireNotLost(Equipment item) {
        if (OFF_BOOK.contains(item.getStatus())) {
            throw new FieldValidationException("status", "Thiết bị đã ghi Mất: không sửa được, chỉ xoá được.");
        }
    }

    /**
     * Chặn sửa tay mã, vị trí, người quản lý, số lượng, trạng thái, tình trạng vì chúng chỉ đổi qua phiếu.
     * Riêng thiết bị chưa có phòng hoặc chưa có người quản lý thì được điền lần đầu ngay trên hồ sơ.
     */
    private static void requireVoucherOwnedUnchanged(Equipment item, EquipmentPatchRequest r) {
        List<String> changed = new ArrayList<>();
        if (r.code() != null && !r.code().trim().equalsIgnoreCase(item.getCode())) {
            changed.add("mã (dùng nút Cấp mã chuẩn)");
        }
        if (r.room() != null && item.getRoom() != null && !Objects.equals(r.room().id(),
                item.getRoom().getId())) {
            changed.add("phòng (kiểm kê)");
        }
        if (r.manager() != null && item.getManager() != null && !Objects.equals(r.manager().id(),
                item.getManager().getId())) {
            changed.add("người quản lý");
        }
        if (r.quantity() != null && r.quantity().compareTo(item.getQuantity()) != 0) {
            changed.add("số lượng (phiếu ghi tăng)");
        }
        if (r.status() != null && r.status() != item.getStatus()) {
            changed.add("trạng thái (kiểm kê)");
        }
        if (r.condition() != null && r.condition() != item.getCondition()) {
            changed.add("tình trạng (kiểm kê)");
        }
        if (!changed.isEmpty()) {
            throw new FieldValidationException("status", "Không sửa thẳng trên hồ sơ được: "
                    + String.join(", ", changed)
                    + ". Những thứ này chỉ đổi qua phiếu, để có người duyệt và để lại chứng từ.");
        }
    }

    /**
     * Nguồn kinh phí và hình thức mua sắm phải khớp nguồn hình thành, cùng luật {@link OriginRule} với phiếu ghi tăng.
     */
    private static void requireSourcesFit(Equipment item) {
        OriginRule rule = OriginRule.of(item.getOriginSource()).orElse(null);
        if (rule == null) {
            return;
        }
        if (!rule.acquisitionMethod()) {
            // Chỉ hàng mua mới có hình thức mua sắm, nguồn khác thì xoá ô này chứ không báo lỗi.
            item.setAcquisitionMethod(null);
        }
        FundingSource funding = item.getFundingSource();
        if (funding != null && !rule.allows(funding)) {
            throw new FieldValidationException("fundingSource",
                    "Nguồn kinh phí \"%s\" không đi với nguồn hình thành \"%s\". Chọn một trong: %s".formatted(
                            funding.label(), rule.label(), rule.fundingSources().stream().map(FundingSource::label)
                                    .collect(Collectors.joining(", "))));
        }
    }

    /** Sửa hồ sơ thiết bị, kiểm các ô không được sửa trước khi ghi. */
    @Override
    @Transactional
    public Equipment update(Long id, EquipmentPatchRequest request) {
        Equipment item = getWritable(id);
        // Khoá và đọc lại bản mới nhất rồi mới so, để form mở từ trước không ghi đè kết quả kiểm kê vừa duyệt.
        em.refresh(item, LockModeType.PESSIMISTIC_WRITE);
        requireNotLost(item);
        // Thiết bị ở phòng đang kiểm kê thì không sửa hồ sơ giữa chừng.
        inventoryFreeze.requireItemNotFrozen(item.getSchool().getId(),
                item.getRoom() == null ? null : item.getRoom().getId(), "room");
        requireVoucherOwnedUnchanged(item, request);
        requireRecordFieldsKept(item, request);
        requireCatalogFits(item, request);
        // Lớp cha gán ghi chú trước applyUpdateOwned nên giữ ghi chú cũ ở đây để ghi lịch sử
        String noteBefore = item.getNote();
        Equipment saved = super.update(id, request);
        history.change(saved, EquipmentHistory.Action.CAP_NHAT, "note", noteBefore, saved.getNote(), null,
                "Sửa trên hồ sơ thiết bị");
        return saved;
    }

    /**
     * Các ô định danh và chứng từ chỉ điền được khi còn trống, đã có thì không sửa.
     * Thiết bị sinh từ phiếu ghi tăng không đổi thiết bị trong danh mục, thiết bị khai tay đổi theo
     * {@link #requireCatalogFits}.
     */
    private static void requireRecordFieldsKept(Equipment item, EquipmentPatchRequest r) {
        List<String> changed = new ArrayList<>();
        boolean catalogChanging = present(r.catalog()) && item.getCatalog() != null
                && !r.catalog().id().equals(item.getCatalog().getId());
        // Thiết bị trong danh mục của Sở giữ tên theo danh mục. Đồ ngoài danh mục thì trường tự đặt tên.
        if (!catalogChanging && item.getCatalog() != null && item.getCatalog().getOwnerSchool() == null
                && r.name() != null && !r.name().trim().replaceAll("\\s+", " ").equals(item.getName())) {
            throw new FieldValidationException("name", "Thiết bị trong danh mục giữ tên theo danh mục, không sửa tên");
        }
        if (catalogChanging && item.getIntakeLine() != null) {
            changed.add("thiết bị trong danh mục (theo phiếu ghi tăng)");
        }
        if (!catalogChanging) {
            kept(changed, "phân loại kế toán", item.getAssetCategory(), r.assetCategory());
            kept(changed, "dạng thiết bị", item.getPhysicalOrDigital(), r.physicalOrDigital());
        }
        keptRef(changed, "đơn vị tính", item.getUnit() == null ? null : item.getUnit().getId(), r.unit());
        kept(changed, "năm đưa vào sử dụng", item.getUsageStartYear(), r.usageStartYear());
        if (item.getOriginalValue() != null && r.originalValue() != null
                && item.getOriginalValue().compareTo(r.originalValue()) != 0) {
            changed.add("nguyên giá");
        }
        kept(changed, "ngày tiếp nhận", item.getReceivedDate(), r.receivedDate());
        kept(changed, "ngày mua", item.getPurchaseDate(), r.purchaseDate());
        keptRef(changed, "nguồn hình thành", item.getOriginSource() == null ? null : item.getOriginSource().getId(),
                r.originSource());
        keptRef(changed, "hình thức mua sắm",
                item.getAcquisitionMethod() == null ? null : item.getAcquisitionMethod().getId(), r.acquisitionMethod());
        kept(changed, "nguồn kinh phí", item.getFundingSource(), r.fundingSource());
        if (!changed.isEmpty()) {
            throw new FieldValidationException("status", "Không sửa được: " + String.join(", ", changed) + ". "
                    + (item.getIntakeLine() != null ? "Đây là thông tin theo phiếu ghi tăng" : "Đây là thông tin đã khai trong hệ thống")
                    + " — chỉ bổ sung khi còn trống.");
        }
    }

    /** Ghi nhận ô đã có giá trị mà bản gửi lên khác. Gửi null là giữ nguyên. */
    private static void kept(List<String> out, String label, Object current, Object next) {
        if (current != null && next != null && !current.equals(next)) {
            out.add(label);
        }
    }

    private static void keptRef(List<String> out, String label, Long current, IdRef next) {
        if (current != null && next != null && !current.equals(next.id())) {
            out.add(label);
        }
    }

    /**
     * Chỉ đổi sang thiết bị danh mục có cùng cách quản lý (từng cái hoặc theo lô).
     * Thiết bị đã mang mã chuẩn thì còn phải cùng môn, vì mã có phần môn.
     */
    private void requireCatalogFits(Equipment item, EquipmentPatchRequest request) {
        if (!present(request.catalog()) || item.getCatalog() == null
                || request.catalog().id().equals(item.getCatalog().getId())) {
            return;
        }
        EquipmentCatalog next = catalogs.get(request.catalog().id());
        catalogs.requireOwnedBy(next, item.getSchool(), 0);
        if (next.getTrackingType() != item.getCatalog().getTrackingType()) {
            throw new FieldValidationException("catalog",
                    "Không đổi được sang mục danh mục có cách quản lý khác (từng cái / theo lô)");
        }
        if (item.getCode() != null && Equipment.STANDARD_CODE.matcher(item.getCode()).matches()) {
            String subject = item.getCode().split("\\.")[2];
            String nextSubject = next.getSubject() == null || next.getSubject().getTeachingCode() == null
                    ? "00" : next.getSubject().getTeachingCode().trim();
            if (!subject.equals(nextSubject)) {
                throw new FieldValidationException("catalog",
                        "Thiết bị đã mang mã chuẩn %s (môn %s) — chỉ đổi được sang mục danh mục cùng môn"
                                .formatted(item.getCode(), subject));
            }
        }
    }

    @Override
    protected void applyUpdateOwned(Equipment item, EquipmentPatchRequest request) {
        if (request.name() != null) {
            item.setName(item.getName().replaceAll("\\s+", " "));
        }
        // Giữ giá trị trước khi sửa để ghi lịch sử.
        String roomBefore = EquipmentLifecycle.roomLabel(item.getRoom());
        String managerBefore = EquipmentLifecycle.staffLabel(item.getManager());
        String statusBefore = EquipmentLifecycle.statusLabel(item.getStatus());
        String conditionBefore = EquipmentLifecycle.conditionLabel(item.getCondition());
        boolean unplaced = item.getRoom() == null;
        String rawSerialBefore = item.getSerialNumber();
        String modelBefore = item.getModel();
        String manufacturerBefore = item.getManufacturer();
        String productionYearBefore = yearText(item.getProductionYear());
        String warrantyBefore = dayText(item.getWarrantyExpiry());
        String categoryBefore = categoryText(item.getAssetCategory());
        String serialBefore = normalizeSerial(item.getSerialNumber());
        DateFacts datesBefore = DateFacts.of(item);
        applyPatch(item, request);
        String serialAfter = normalizeSerial(item.getSerialNumber());
        if (serialAfter != null && !serialAfter.equals(serialBefore)) {
            requireUniqueSerial(item);
        }
        requireDatesConsistent(item, datesBefore);
        requireSameSchool(item);
        // Xếp phòng lần đầu vào phòng đang kiểm kê thì chặn như lúc khai tay.
        if (unplaced && item.getRoom() != null) {
            inventoryFreeze.requirePlaceNotFrozen(item.getSchool().getId(), item.getRoom().getId(), "room");
        }
        // Xếp phòng lần đầu thì trạng thái theo phòng vừa xếp, như lúc khai tay.
        if (unplaced && item.getRoom() != null
                && (item.getStatus() == AssetStatus.IN_STOCK || item.getStatus() == AssetStatus.IN_USE)) {
            item.setStatus(isStoreroom(item.getRoom()) ? AssetStatus.IN_STOCK : AssetStatus.IN_USE);
        }
        String note = "Sửa trên hồ sơ thiết bị";
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "room", roomBefore,
                EquipmentLifecycle.roomLabel(item.getRoom()), null, note);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "manager", managerBefore,
                EquipmentLifecycle.staffLabel(item.getManager()), null, note);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "status", statusBefore,
                EquipmentLifecycle.statusLabel(item.getStatus()), null, note);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "condition", conditionBefore,
                EquipmentLifecycle.conditionLabel(item.getCondition()), null, note);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "serialNumber", rawSerialBefore,
                item.getSerialNumber(), null, note);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "model", modelBefore, item.getModel(), null, note);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "manufacturer", manufacturerBefore,
                item.getManufacturer(), null, note);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "productionYear", productionYearBefore,
                yearText(item.getProductionYear()), null, note);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "warrantyExpiry", warrantyBefore,
                dayText(item.getWarrantyExpiry()), null, note);
        history.change(item, EquipmentHistory.Action.CAP_NHAT, "assetCategory", categoryBefore,
                categoryText(item.getAssetCategory()), null, note);
    }

    // Giá trị ghi lịch sử: năm, ngày dd/MM/yyyy, nhãn phân loại kế toán
    private static String yearText(Integer year) {
        return year == null ? null : year.toString();
    }

    private static String dayText(LocalDate day) {
        return day == null ? null : day.format(DAY);
    }

    private static String categoryText(AssetCategory category) {
        return category == null ? null : category.label();
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Các mốc ngày của hồ sơ trước khi sửa, để biết mốc nào vừa đổi. */
    private record DateFacts(Integer productionYear, Integer usageStartYear, LocalDate purchaseDate,
                             LocalDate receivedDate, LocalDate warrantyExpiry, LocalDate expiryDate) {
        static DateFacts of(Equipment item) {
            return new DateFacts(item.getProductionYear(), item.getUsageStartYear(), item.getPurchaseDate(),
                    item.getReceivedDate(), item.getWarrantyExpiry(), item.getExpiryDate());
        }
    }

    /** Dùng khi tạo mới: coi như mọi mốc vừa đổi nên luật nào cũng kiểm. */
    private static final DateFacts NO_DATES = new DateFacts(null, null, null, null, null, null);

    private static void requireDatesConsistent(Equipment item, DateFacts before) {
        requireDatesConsistent(DateFacts.of(item), before);
    }

    /**
     * Kiểm thứ tự giữa năm sản xuất, ngày mua, ngày tiếp nhận, năm sử dụng, hạn bảo hành và hạn sử dụng.
     * Khi sửa chỉ kiểm mốc vừa đổi, để hồ sơ cũ lỡ lệch vẫn sửa được các ô khác.
     */
    private static void requireDatesConsistent(DateFacts now, DateFacts before) {
        if (now.purchaseDate() != null && now.receivedDate() != null && now.purchaseDate().isAfter(now.receivedDate())
                && (!Objects.equals(now.purchaseDate(), before.purchaseDate())
                    || !Objects.equals(now.receivedDate(), before.receivedDate()))) {
            throw new FieldValidationException("purchaseDate", "Ngày mua không được sau ngày tiếp nhận");
        }
        LocalDate acquired = now.purchaseDate() != null ? now.purchaseDate() : now.receivedDate();
        LocalDate acquiredBefore = before.purchaseDate() != null ? before.purchaseDate() : before.receivedDate();
        if (now.productionYear() != null && acquired != null && now.productionYear() > acquired.getYear()
                && (!Objects.equals(now.productionYear(), before.productionYear())
                    || !Objects.equals(acquired, acquiredBefore))) {
            throw new FieldValidationException("productionYear",
                    "Năm sản xuất không được sau năm mua/tiếp nhận (" + acquired.getYear() + ")");
        }
        if (now.productionYear() != null && now.usageStartYear() != null
                && now.productionYear() > now.usageStartYear()
                && (!Objects.equals(now.productionYear(), before.productionYear())
                    || !Objects.equals(now.usageStartYear(), before.usageStartYear()))) {
            throw new FieldValidationException("productionYear",
                    "Năm sản xuất không được sau năm đưa vào sử dụng (" + now.usageStartYear() + ")");
        }
        LocalDate bought = now.purchaseDate() != null ? now.purchaseDate() : now.receivedDate();
        LocalDate boughtBefore = before.purchaseDate() != null ? before.purchaseDate() : before.receivedDate();
        if (now.warrantyExpiry() != null && bought != null && !now.warrantyExpiry().isAfter(bought)
                && (!Objects.equals(now.warrantyExpiry(), before.warrantyExpiry()) || !Objects.equals(bought, boughtBefore))) {
            throw new FieldValidationException("warrantyExpiry", "Hết hạn bảo hành phải sau "
                    + (now.purchaseDate() != null ? "ngày mua" : "ngày tiếp nhận") + " (" + DAY.format(bought) + ")");
        }
        if (now.expiryDate() != null && now.receivedDate() != null && !now.expiryDate().isAfter(now.receivedDate())
                && (!Objects.equals(now.expiryDate(), before.expiryDate())
                    || !Objects.equals(now.receivedDate(), before.receivedDate()))) {
            throw new FieldValidationException("expiryDate",
                    "Hạn sử dụng phải sau ngày tiếp nhận (" + DAY.format(now.receivedDate()) + ")");
        }
    }

    private void applyPatch(Equipment item, EquipmentPatchRequest request) {
        if (present(request.catalog())) {
            item.setCatalog(catalogs.get(request.catalog().id()));
            catalogs.requireOwnedBy(item.getCatalog(), item.getSchool(), 0);
        }
        if (request.physicalOrDigital() != null) {
            item.setPhysicalOrDigital(request.physicalOrDigital());
        }
        if (request.assetCategory() != null) {
            item.setAssetCategory(request.assetCategory());
        }
        if (request.serialNumber() != null) {
            item.setSerialNumber(blankToNull(FieldRule.SERIAL.normalize(request.serialNumber())));
        }
        if (request.model() != null) {
            item.setModel(blankToNull(request.model()));
        }
        if (request.manufacturer() != null) {
            item.setManufacturer(blankToNull(request.manufacturer()));
        }
        if (request.unit() != null) {
            item.setUnit(usableUnit(ref(request.unit(), units::get), item.getUnit()));
        }
        if (request.quantity() != null) {
            item.setQuantity(request.quantity());
            requireQuantityFitsUnit(item);
        }
        // Form gửi lại cả ba ô nguồn dù không sửa, nên chỉ đối chiếu khi có ô thật sự đổi.
        OriginSource originBefore = item.getOriginSource();
        FundingSource fundingBefore = item.getFundingSource();
        if (request.originSource() != null) {
            item.setOriginSource(ref(request.originSource(), originSources::get));
        }
        if (request.acquisitionMethod() != null) {
            item.setAcquisitionMethod(ref(request.acquisitionMethod(), acquisitionMethods::get));
        }
        if (request.fundingSource() != null) {
            item.setFundingSource(request.fundingSource());
        }
        if (item.getOriginSource() != originBefore || item.getFundingSource() != fundingBefore) {
            requireSourcesFit(item);
        }
        if (request.productionYear() != null) {
            item.setProductionYear(request.productionYear());
        }
        if (request.usageStartYear() != null) {
            item.setUsageStartYear(request.usageStartYear());
        }
        if (request.receivedDate() != null) {
            item.setReceivedDate(request.receivedDate());
        }
        if (request.purchaseDate() != null) {
            item.setPurchaseDate(request.purchaseDate());
        }
        if (request.originalValue() != null) {
            item.setOriginalValue(request.originalValue());
        }
        if (request.warrantyExpiry() != null) {
            item.setWarrantyExpiry(request.warrantyExpiry());
        }
        if (request.expiryDate() != null && bulk(item)) {
            item.setExpiryDate(request.expiryDate());
        }
        if (request.room() != null) {
            item.setRoom(ref(request.room(), rooms::get));
        }
        if (request.manager() != null) {
            item.setManager(ref(request.manager(), staff::get));
        }
        if (request.condition() != null) {
            item.setCondition(request.condition());
        }
        if (request.status() != null) {
            item.setStatus(request.status());
        }
        requireRules(item);
    }

    /**
     * Sinh thiết bị quản lý từng cái từ một dòng phiếu ghi tăng, gọi trong giao dịch duyệt phiếu.
     * Mỗi cái một mã chuẩn. Thiếu dữ liệu sinh mã thì cả phiếu bị từ chối, không cấp mã tạm.
     */
    @Transactional
    public List<Equipment> generateFromIntakeLine(EquipmentIntakeLine line) {
        EquipmentIntake intake = line.getIntake();
        School school = intake.getSchool();
        Integer warranty = line.effectiveWarrantyMonths();
        LocalDate received = receivedDateOf(line);
        LocalDate warrantyExpiry = warranty == null ? null : received.plusMonths(warranty);

        // Lấy mã cho cả dòng trong một câu SQL.
        List<String> reserved = reserveCodes(school, line, line.getReceivedQuantity());
        // Số serial đã khai theo thứ tự từng cái, cái không khai thì để trống.
        List<String> serials = line.serialSlots();
        // Cái nào có phòng riêng thì vào phòng đó, còn lại theo phòng nhận của dòng.
        List<Long> unitRooms = line.unitRoomSlots();
        java.util.Map<Long, com.g123.sfems.domain.school.facility.Room> unitRoomCache = new java.util.HashMap<>();
        List<Equipment> created = new ArrayList<>();
        for (int i = 0; i < line.getReceivedQuantity(); i++) {
            Equipment item = new Equipment();
            com.g123.sfems.domain.school.facility.Room room = i < unitRooms.size() && unitRooms.get(i) != null
                    ? unitRoomCache.computeIfAbsent(unitRooms.get(i), rooms::get) : line.getRoom();
            item.setSchool(school);
            item.setCatalog(line.getCatalog());
            item.setName(line.getName());
            item.setCode(reserved.get(i));
            item.setSerialNumber(i < serials.size() && !serials.get(i).isEmpty() ? serials.get(i) : null);
            // Dòng phiếu bỏ trống thì lấy theo thiết bị trong danh mục.
            item.setPhysicalOrDigital(line.getPhysicalOrDigital() != null
                    ? line.getPhysicalOrDigital()
                    : line.getCatalog().getPhysicalOrDigital());
            item.setAssetCategory(line.getAssetCategory() != null
                    ? line.getAssetCategory()
                    : line.getCatalog().getAssetCategory());
            item.setUnit(line.getCatalog().getUnit());
            item.setQuantity(BigDecimal.ONE);
            item.setOriginSource(line.effectiveOriginSource());
            item.setAcquisitionMethod(line.effectiveAcquisitionMethod());
            item.setFundingSource(line.effectiveFundingSource());
            item.setOriginNote(intake.getOriginNote());
            item.setFundingNote(line.getFundingNote());
        item.setAcquisitionNote(line.getAcquisitionNote());
            item.setAcquisitionNote(line.getAcquisitionNote());
            item.setReceivedDate(received);
            // Model, hãng, bảo hành, ghi chú lấy của riêng cái thứ i, không có thì lấy của dòng.
            Integer ownWarranty = line.warrantyMonthsOf(i);
            item.setWarrantyExpiry(ownWarranty == null ? null : received.plusMonths(ownWarranty));
            item.setModel(line.modelOf(i));
            item.setManufacturer(line.manufacturerOf(i));
            item.setNote(line.otherInfoOf(i));
            item.setUsageStartYear(received.getYear());
            item.setOriginalValue(line.getUnitPrice());
            item.setRoom(room);
            // Người quản lý là cán bộ phụ trách phòng nhận.
            item.setManager(EquipmentLifecycle.keeperOf(null, room));
            item.setCondition(EquipmentCondition.TOT);
            // Không có phòng hoặc phòng loại Kho thiết bị thì là trong kho, phòng khác là đang sử dụng.
            item.setStatus(isStoreroom(room) ? AssetStatus.IN_STOCK : AssetStatus.IN_USE);
            item.setIntakeLine(line);
            created.add(repository.persist(item));
        }
        VoucherRef intakeRef = new VoucherRef("equipment_intakes", intake.getId(), intake.getCode());
        history.eventAll(created, EquipmentHistory.Action.GHI_TANG, intakeRef,
                "Ghi tăng theo phiếu, dòng " + line.getLineNo());
        history.changeAll(created, EquipmentHistory.Action.GHI_TANG, "manager", null,
                saved -> EquipmentLifecycle.staffLabel(saved.getManager()), intakeRef, "Cán bộ phụ trách phòng nhận");
        // Ghi xuống DB ngay để lỗi trùng mã hay ràng buộc hiện ra ở đúng dòng phiếu này.
        repository.flush();
        return created;
    }

    /** Sinh một hồ sơ mang cả số lượng cho dòng vật tư tiêu hao. Nguyên giá là giá trị cả lô. */
    @Transactional
    public Equipment generateLotFromIntakeLine(EquipmentIntakeLine line) {
        EquipmentIntake intake = line.getIntake();
        School school = intake.getSchool();
        // Số lượng đã quy đổi theo đơn vị của thiết bị, vd. 5 lọ × 100 ml = 500 ml.
        BigDecimal quantity = line.stockQuantity();
        Equipment item = new Equipment();
        item.setSchool(school);
        item.setCatalog(line.getCatalog());
        item.setName(line.getName());
        item.setCode(reserveCode(school, line));
        item.setPhysicalOrDigital(line.getPhysicalOrDigital() != null
                ? line.getPhysicalOrDigital() : line.getCatalog().getPhysicalOrDigital());
        item.setAssetCategory(line.getAssetCategory() != null
                ? line.getAssetCategory() : line.getCatalog().getAssetCategory());
        item.setUnit(line.getCatalog().getUnit());
        item.setQuantity(quantity);
        item.setOriginSource(line.effectiveOriginSource());
        item.setAcquisitionMethod(line.effectiveAcquisitionMethod());
        item.setFundingSource(line.effectiveFundingSource());
        item.setOriginNote(intake.getOriginNote());
        item.setFundingNote(line.getFundingNote());
        item.setReceivedDate(receivedDateOf(line));
        item.setPurchaseDate(line.effectiveDocumentDate());
        item.setUsageStartYear(receivedDateOf(line).getYear());
        item.setModel(line.getModel());
        item.setManufacturer(line.getManufacturer());
        item.setNote(line.getOtherInfo());
        item.setExpiryDate(line.getExpiryDate());
        // Đơn giá tính cho một đơn vị trên hoá đơn (một lọ) nên nhân với số nhận, không nhân với số đã quy đổi.
        BigDecimal total = line.getUnitPrice() == null ? null
                : line.getUnitPrice().multiply(BigDecimal.valueOf(line.getReceivedQuantity()));
        item.setOriginalValue(total);
        item.setRoom(line.getRoom());
        item.setManager(EquipmentLifecycle.keeperOf(null, line.getRoom()));
        item.setCondition(EquipmentCondition.TOT);
        item.setStatus(isStoreroom(line.getRoom()) ? AssetStatus.IN_STOCK : AssetStatus.IN_USE);
        item.setIntakeLine(line);
        Equipment saved = repository.persist(item);
        VoucherRef intakeRef = new VoucherRef("equipment_intakes", intake.getId(), intake.getCode());
        history.event(saved, EquipmentHistory.Action.GHI_TANG, intakeRef,
                "Ghi tăng %s %s theo phiếu, dòng %d".formatted(plain(quantity),
                        saved.getUnit() == null ? "" : saved.getUnit().getName(), line.getLineNo()));
        history.change(saved, EquipmentHistory.Action.GHI_TANG, "manager", null,
                EquipmentLifecycle.staffLabel(saved.getManager()), intakeRef, "Cán bộ phụ trách phòng nhận");
        repository.flush();
        return saved;
    }

    /** Số lượng lẻ chỉ được khi đơn vị tính chia lẻ được. */
    private static void requireQuantityFitsUnit(Equipment item) {
        Unit unit = item.getUnit() != null ? item.getUnit() : item.getCatalog() == null ? null : item.getCatalog().getUnit();
        if (!Unit.accepts(unit, item.getQuantity())) {
            throw new FieldValidationException("quantity",
                    "Đơn vị %s không chia lẻ được — nhập số nguyên".formatted(unitName(unit)));
        }
    }

    private static String unitName(Unit unit) {
        return unit == null ? "(chưa có đơn vị tính)" : unit.getName();
    }

    /** Bỏ số 0 thừa: 12.000 thành "12", 0.250 thành "0.25". */
    private static String plain(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    /** Phòng và người quản lý phải thuộc trường của thiết bị. */
    private static void requireSameSchool(Equipment item) {
        Long school = item.getSchool() == null ? null : item.getSchool().getId();
        if (item.getRoom() != null && item.getRoom().getSchool() != null
                && !item.getRoom().getSchool().getId().equals(school)) {
            throw new FieldValidationException("room", "Phòng không thuộc trường của thiết bị");
        }
        if (item.getManager() != null && item.getManager().getSchool() != null
                && !item.getManager().getSchool().getId().equals(school)) {
            throw new FieldValidationException("manager", "Cán bộ không thuộc trường của thiết bị");
        }
    }

    /** Vật tư tiêu hao, hoá chất quản lý theo số lượng. */
    private static boolean bulk(Equipment item) {
        return item.getCatalog() != null && item.getCatalog().getTrackingType() == TrackingType.BULK;
    }

    public static boolean isStoreroom(Room room) {
        return room == null
                || (room.getRoomType() != null && "KHO".equals(room.getRoomType().getSystemKey()));
    }

    /**
     * Kiểm phiếu cần bao nhiêu mã và bộ đếm còn đủ không, ngay lúc trình để người lập còn sửa được.
     * Gộp theo bộ đếm chứ không theo dòng, vì nhiều dòng cùng môn dùng chung một bộ đếm.
     * Mã mang năm của ngày duyệt nên kiểm theo hôm nay, không theo ngày đang ghi trên phiếu.
     */
    public void checkCodeCapacity(EquipmentIntake intake) {
        LocalDate today = LocalDate.now(VIETNAM);
        Map<String, Integer> needed = new LinkedHashMap<>();
        Map<String, EquipmentCodeService.CodeParts> byKey = new LinkedHashMap<>();
        Map<String, String> firstLine = new LinkedHashMap<>();
        for (EquipmentIntakeLine line : intake.getLines()) {
            if (line.getReceivedQuantity() == null || line.getReceivedQuantity() <= 0) {
                continue;
            }
            // Quản lý từng cái thì mỗi cái một mã, vật tư tiêu hao thì cả dòng một mã.
            int codesNeeded = line.getCatalog().getTrackingType() == TrackingType.SERIAL ? line.getReceivedQuantity() : 1;
            var parts = codes.parts(intake.getSchool(), line.getCatalog(), line.getPhysicalOrDigital(),
                            today, line.effectiveDocumentDate())
                    .orElseThrow(() -> new FieldValidationException("lines",
                            "Dòng %d (%s): chưa sinh được mã thiết bị — trường chưa có mã hai ký tự hoặc môn của thiết bị chưa có mã dạy học"
                                    .formatted(line.getLineNo(), line.getName())));
            String key = parts.counterKey();
            byKey.putIfAbsent(key, parts);
            firstLine.putIfAbsent(key, "Dòng %d (%s)".formatted(line.getLineNo(), line.getName()));
            needed.merge(key, codesNeeded, Integer::sum);
        }
        for (Map.Entry<String, Integer> e : needed.entrySet()) {
            var parts = byKey.get(e.getKey());
            int left = codes.remaining(intake.getSchool(), parts);
            if (e.getValue() > left) {
                throw new FieldValidationException("lines",
                        ("%s: cần %d mã thiết bị nhưng bộ mã %s chỉ còn %d. "
                                + "Số thứ tự trong mã có bốn chữ số nên mỗi bộ chứa tối đa 9.999 thiết bị một năm. "
                                + "Tách bớt số lượng sang phiếu khác, hoặc khai mã dạy học cho môn của thiết bị "
                                + "để môn đó có bộ đếm riêng.")
                                .formatted(firstLine.get(e.getKey()), e.getValue(), parts.mask(), left));
            }
        }
    }

    /** Ngày tiếp nhận là ngày hoá đơn của dòng, không có hoá đơn thì lấy ngày ghi tăng của phiếu. */
    private static LocalDate receivedDateOf(EquipmentIntakeLine line) {
        LocalDate document = line.effectiveDocumentDate();
        return document != null ? document : line.getIntake().getIntakeDate();
    }

    /** Lấy {@code count} mã cho một dòng phiếu trong một câu SQL. */
    private List<String> reserveCodes(School school, EquipmentIntakeLine line, int count) {
        var parts = codes.parts(school, line.getCatalog(), line.getPhysicalOrDigital(),
                        line.getIntake().getIntakeDate(), line.effectiveDocumentDate())
                .orElseThrow(() -> new FieldValidationException("lines",
                        "Dòng %d: chưa sinh được mã thiết bị — trường chưa có mã hai ký tự hoặc môn của thiết bị chưa có mã dạy học"
                                .formatted(line.getLineNo())));
        return codes.reserveBlock(school, parts, count)
                .orElseThrow(() -> new FieldValidationException("lines",
                        "Dòng %d: đã hết số thứ tự 0001-9999 cho bộ mã này, không sinh thêm thiết bị được"
                                .formatted(line.getLineNo())));
    }

    private String reserveCode(School school, EquipmentIntakeLine line) {
        var parts = codes.parts(school, line.getCatalog(), line.getPhysicalOrDigital(),
                        line.getIntake().getIntakeDate(), line.effectiveDocumentDate())
                .orElseThrow(() -> new FieldValidationException("lines",
                        "Dòng %d: chưa sinh được mã thiết bị — trường chưa có mã hai ký tự hoặc môn của thiết bị chưa có mã dạy học"
                                .formatted(line.getLineNo())));
        return codes.reserve(school, parts)
                .orElseThrow(() -> new FieldValidationException("lines",
                        "Dòng %d: đã hết số thứ tự 0001-9999 cho bộ mã này, không sinh thêm thiết bị được"
                                .formatted(line.getLineNo())));
    }

    /** Các cột sắp xếp được của bảng thiết bị. */
    private static final Set<String> SORTABLE = Set.of("id", "code", "name", "sortOrder", "active", "createdAt", "updatedAt",
            "status", "condition", "quantity", "serialNumber", "expiryDate", "productionYear", "usageStartYear");

    @Override
    protected Set<String> sortable() {
        return SORTABLE;
    }

    @Override
    protected Specification<Equipment> ownedFilters(ListParams params) {
        List<Specification<Equipment>> specs = new ArrayList<>(List.of(
                CatalogSpecifications.<Equipment>referenceFilter(params, "catalog"),
                CatalogSpecifications.<Equipment>referenceFilter(params, "room"),
                CatalogSpecifications.<Equipment>referenceFilter(params, "manager"),
                CatalogSpecifications.<Equipment>referenceFilter(params, "intakeLine")));

        for (ListParams.Criterion criterion : params.filters()) {
            if (criterion.field().equals("intake.id")) {
                Long id = parseLong(criterion.value());
                specs.add(id == null
                        ? (root, query, cb) -> cb.disjunction()
                        : (root, query, cb) -> cb.equal(
                                root.join("intakeLine", JoinType.LEFT).join("intake", JoinType.LEFT).get("id"), id));
            } else if (criterion.field().equals("status") || criterion.field().equals("condition")) {
                // Nhận nhiều giá trị cách nhau dấu phẩy. Không có giá trị nào hợp lệ thì trả rỗng.
                specs.add(enumIn(criterion.field(), criterion.value(), criterion.operator() == ListParams.Operator.NE));
            } else if (criterion.field().equals("catalogTree")) {
                // Chọn một nhóm trên cây là lấy cả các nhóm con.
                Long id = parseLong(criterion.value());
                List<Long> ids = id == null ? List.of() : catalogs.subtreeIds(id);
                specs.add(ids.isEmpty()
                        ? (root, query, cb) -> cb.disjunction()
                        : (root, query, cb) -> root.get("catalog").get("id").in(ids));
            } else if (criterion.field().equals("catalogType")) {
                // Lọc theo loại thiết bị của danh mục, "none" là chưa khai loại.
                String raw = criterion.value().trim();
                if (raw.equals("none")) {
                    specs.add((root, query, cb) -> cb.isNull(root.get("catalog").get("equipmentType")));
                } else {
                    Long id = parseLong(raw);
                    specs.add(id == null
                            ? (root, query, cb) -> cb.disjunction()
                            : (root, query, cb) -> cb.equal(
                                    root.get("catalog").get("equipmentType").get("id"), id));
                }
            } else if (criterion.field().equals("subject")) {
                // Lọc theo môn của danh mục, "none" là chưa gắn môn.
                String raw = criterion.value().trim();
                if (raw.equals("none")) {
                    specs.add((root, query, cb) -> cb.isNull(root.get("catalog").get("subject")));
                } else {
                    Long id = parseLong(raw);
                    specs.add(id == null
                            ? (root, query, cb) -> cb.disjunction()
                            : (root, query, cb) -> cb.equal(root.get("catalog").get("subject").get("id"), id));
                }
            } else if (criterion.field().equals("schoolBody")) {
                // Lọc theo cơ quan quản lý của trường, "none" là trường chưa có cơ quan quản lý.
                String raw = criterion.value().trim();
                if (raw.equals("none")) {
                    specs.add((root, query, cb) -> cb.isNull(root.get("school").get("departmentOfEducation")));
                } else {
                    Long id = parseLong(raw);
                    specs.add(id == null
                            ? (root, query, cb) -> cb.disjunction()
                            : (root, query, cb) -> cb.equal(
                                    root.get("school").get("departmentOfEducation").get("id"), id));
                }
            } else if (criterion.field().equals("catalogScope")) {
                // in: trong danh mục của Sở. out: ngoài danh mục, trường tự thêm.
                boolean out = "out".equals(criterion.value() == null ? "" : criterion.value().trim());
                specs.add((root, query, cb) -> out ? cb.isNotNull(root.get("catalog").get("ownerSchool"))
                        : cb.isNull(root.get("catalog").get("ownerSchool")));
            } else if (criterion.field().equals("legacyCode")) {
                // Tra theo mã cũ còn dán trên tem.
                String code = criterion.value().trim().toLowerCase();
                specs.add((root, query, cb) -> cb.equal(cb.lower(root.get("legacyCode")), code));
            } else if (criterion.field().equals("profileComplete")) {
                Boolean complete = parseBoolean(criterion.value());
                if (complete == null) {
                    specs.add((root, query, cb) -> cb.disjunction());
                } else {
                    specs.add(complete ? EquipmentService::completeProfile : EquipmentService::incompleteProfile);
                }
            }
        }
        return Specification.allOf(specs);
    }

    private static Specification<Equipment> enumIn(String attribute, String raw, boolean negate) {
        List<Enum<?>> values = new ArrayList<>();
        for (String part : raw.split(",")) {
            String name = part.trim().toUpperCase();
            try {
                values.add(attribute.equals("status")
                        ? AssetStatus.valueOf(name)
                        : com.g123.sfems.domain.school.equipment.EquipmentEnums.EquipmentCondition.valueOf(name));
            } catch (IllegalArgumentException e) {
                // Bỏ qua giá trị lạ.
            }
        }
        if (values.isEmpty()) {
            return (root, query, cb) -> cb.disjunction();
        }
        return negate
                ? (root, query, cb) -> cb.not(root.get(attribute).in(values))
                : (root, query, cb) -> root.get(attribute).in(values);
    }

    /** Điều kiện hồ sơ chưa chuẩn, phải khớp {@code Equipment.missingProfile()}. */
    private static Predicate incompleteProfile(Root<Equipment> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        return cb.or(
                cb.isFalse(cb.function("textregexeq", Boolean.class, root.get("code"),
                        cb.literal(Equipment.STANDARD_CODE_SQL))),
                cb.isNull(root.get("unit")),
                cb.isNull(root.get("fundingSource")),
                cb.isNull(root.get("receivedDate")));
    }

    private static Predicate completeProfile(Root<Equipment> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        return cb.not(incompleteProfile(root, query, cb));
    }

    private static Long parseLong(String value) {
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Boolean parseBoolean(String value) {
        String trimmed = value.trim();
        if (trimmed.equalsIgnoreCase("true")) {
            return Boolean.TRUE;
        }
        return trimmed.equalsIgnoreCase("false") ? Boolean.FALSE : null;
    }

    private static void requireRules(Equipment item) {
        requireSameSchool(item, item.getRoom(), "room");
        requireSameSchool(item, item.getManager(), "manager");
    }

    private static boolean present(IdRef ref) {
        return ref != null && ref.id() != null;
    }

    private static <R> R ref(IdRef ref, Function<Long, R> loader) {
        return present(ref) ? loader.apply(ref.id()) : null;
    }

    private CampusScope campusScope;

    @Autowired
    void setCampusScope(CampusScope campusScope) {
        this.campusScope = campusScope;
    }

    @Override
    protected CampusRule<Equipment> campusRule() {
        return campusScope.byRoom(Equipment::getRoom, Equipment::getSchool);
    }

    /** Đơn vị tính vừa chọn phải còn dùng, đơn vị đang mang sẵn thì giữ được. */
    private static Unit usableUnit(Unit chosen, Unit current) {
        if (chosen == null || (current != null && java.util.Objects.equals(current.getId(), chosen.getId()))) {
            return chosen;
        }
        if (!Boolean.TRUE.equals(chosen.getActive())) {
            throw new FieldValidationException("unit", "Đơn vị tính \"" + chosen.getName() + "\" đã ngừng dùng — chọn đơn vị khác");
        }
        return chosen;
    }
}
