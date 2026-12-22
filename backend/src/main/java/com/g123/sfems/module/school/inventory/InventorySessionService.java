package com.g123.sfems.module.school.inventory;

import jakarta.persistence.criteria.JoinType;
import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.module.school.voucher.VoucherDates;
import com.g123.sfems.domain.catalog.equipmentcatalog.TrackingType;
import com.g123.sfems.domain.school.equipment.Equipment;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.AssetStatus;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.EquipmentCondition;
import com.g123.sfems.domain.school.equipment.EquipmentHistory.Action;
import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.domain.school.inventory.InventoryCampaign;
import com.g123.sfems.domain.school.inventory.InventoryLine;
import com.g123.sfems.domain.school.inventory.InventoryLine.Discrepancy;
import com.g123.sfems.domain.school.inventory.InventorySession;
import com.g123.sfems.domain.school.inventory.InventorySurplus;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.school.equipment.EquipmentLifecycle;
import com.g123.sfems.module.school.equipment.EquipmentService;
import com.g123.sfems.module.school.equipment.history.EquipmentHistoryService.VoucherRef;
import com.g123.sfems.module.school.facility.CampusScope;
import com.g123.sfems.module.school.facility.FacilityCounting;
import com.g123.sfems.module.school.facility.RoomService;
import com.g123.sfems.module.school.voucher.InventoryFindings;
import com.g123.sfems.module.school.voucher.VoucherService;
import com.g123.sfems.module.school.voucher.VoucherServiceDeps;
import com.g123.sfems.module.school.voucher.VoucherSpecs;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.web.ListParams;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nghiệp vụ phiếu kiểm kê: lập phiếu thì chụp danh sách thiết bị trên sổ, tổ kiểm kê đếm, lãnh đạo trường duyệt.
 * Duyệt xong mới ghi kết quả vào hồ sơ thiết bị ({@link #onApproved}) và lập phiếu ghi tăng nháp cho thiết bị thừa.
 */
@Service
public class InventorySessionService
        extends VoucherService<InventorySession, InventorySessionApi.Request, InventorySessionApi.Patch> {

    public static final String RESOURCE_NAME = "inventory_sessions";

    private final EquipmentService equipment;
    private final RoomService rooms;
    private final EquipmentCatalogService catalogs;
    private final EquipmentLifecycle lifecycle;
    private final InventoryCampaignService campaigns;
    private final InventorySessionRepository sessions;
    private final ApplicationEventPublisher events;
    private final JdbcTemplate jdbc;

    public InventorySessionService(VoucherServiceDeps deps, InventorySessionRepository repository,
            EquipmentService equipment, RoomService rooms, EquipmentCatalogService catalogs,
            EquipmentLifecycle lifecycle, InventoryCampaignService campaigns, ApplicationEventPublisher events,
            JdbcTemplate jdbc) {
        super(deps, repository, InventorySession.class, RESOURCE_NAME, InventorySession::new);
        this.equipment = equipment;
        this.rooms = rooms;
        this.catalogs = catalogs;
        this.lifecycle = lifecycle;
        this.campaigns = campaigns;
        this.sessions = repository;
        this.events = events;
        this.jdbc = jdbc;
    }

    /** Lập phiếu và chụp ngay danh sách thiết bị trên sổ của cả trường hoặc một phòng. */
    @Override
    protected void applyCreate(InventorySession voucher, InventorySessionApi.Request request) {
        voucher.setTitle(request.title().trim());
        voucher.setInventoryDate(request.inventoryDate());
        voucher.setCouncil(requireCouncil(request.council()));
        voucher.setNote(trimToNull(request.note()));
        InventoryCampaign campaign = request.campaign() == null || request.campaign().id() == null
                ? null : campaigns.get(request.campaign().id());
        Room room = request.room() == null || request.room().id() == null ? null : rooms.getAcrossCampuses(request.room().id());
        if (room != null && !room.getSchool().getId().equals(voucher.getSchool().getId())) {
            throw new FieldValidationException("room", "Phòng không thuộc trường của phiếu");
        }
        if (campaign != null) {
            requireFitsCampaign(voucher, campaign, room);
        }
        // Không chọn phòng thì tài khoản một cơ sở kiểm kê toàn cơ sở mình.
        Long campus = room == null ? campusScope.pinnedCampusIn(voucher.getSchool().getId()) : null;
        requireNoOverlappingInventory(voucher, room, campus);
        voucher.setCampaign(campaign);
        requireInventoryDate(voucher);
        voucher.setRoom(room);
        voucher.setCampusId(campus);
        List<InventoryLine> lines = new ArrayList<>();
        int lineNo = 1;
        for (Equipment item : equipment.onRegister(voucher.getSchool().getId(), room == null ? null : room.getId())) {
            InventoryLine line = new InventoryLine();
            line.setLineNo(lineNo++);
            line.setEquipment(item);
            line.setExpectedRoom(item.getRoom());
            line.setExpectedCondition(item.getCondition());
            // Vật tư quản lý theo lô thì kiểm theo số lượng.
            if (item.getCatalog() != null && item.getCatalog().getTrackingType() == TrackingType.BULK) {
                line.setExpectedQuantity(item.getQuantity());
            }
            lines.add(line);
        }
        voucher.replaceLines(lines);
    }

    /**
     * Trường được kiểm kê nhiều phòng song song, nhưng không có hai phiếu chưa hoàn tất chồng phạm vi nhau.
     * Phiếu cả trường chồng với mọi phiếu, phiếu toàn cơ sở chồng với phiếu cùng cơ sở và các phòng của cơ sở đó.
     * Khoá dòng trường trước khi kiểm để hai yêu cầu đồng thời không cùng lập được phiếu.
     */
    private void requireNoOverlappingInventory(InventorySession voucher, Room room, Long campus) {
        Long schoolId = voucher.getSchool().getId();
        Long roomId = room == null ? null : room.getId();
        jdbc.queryForObject("SELECT id FROM schools WHERE id = ? FOR UPDATE", Long.class, schoolId);

        String newRoomCampus = FacilityCounting.campusOfRoomSql("CAST(? AS bigint)", "s.school_id");
        String oldRoomCampus = FacilityCounting.campusOfRoomSql("s.room_id", "s.school_id");
        List<Map<String, Object>> conflicts = jdbc.queryForList("""
                SELECT s.id, s.code, s.title, r.name AS room_name, c.name AS campus_name
                FROM inventory_sessions s
                LEFT JOIN rooms r ON r.id = s.room_id
                LEFT JOIN campuses c ON c.id = s.campus_id
                WHERE s.school_id = ? AND s.status IN ('DRAFT', 'PENDING', 'APPROVED')
                  AND ((s.room_id IS NULL AND s.campus_id IS NULL)
                       OR (CAST(? AS bigint) IS NULL AND CAST(? AS bigint) IS NULL)
                       OR (s.room_id IS NULL AND (s.campus_id = CAST(? AS bigint)
                           OR (CAST(? AS bigint) IS NOT NULL AND %s = s.campus_id)))
                       OR (s.room_id IS NOT NULL AND (s.room_id = CAST(? AS bigint)
                           OR (CAST(? AS bigint) IS NULL AND %s = CAST(? AS bigint))))
                       OR (CAST(? AS bigint) IS NOT NULL AND EXISTS (
                           SELECT 1 FROM inventory_lines l
                           JOIN equipment e ON e.id = l.equipment_id
                           WHERE l.session_id = s.id AND e.school_id = ? AND e.room_id = ?
                       )))
                ORDER BY s.id LIMIT 1
                """.formatted(newRoomCampus, oldRoomCampus),
                schoolId, roomId, campus, campus, roomId, roomId, roomId, roomId, campus, roomId, schoolId, roomId);
        if (conflicts.isEmpty()) {
            return;
        }
        Map<String, Object> conflict = conflicts.get(0);
        String name = conflict.get("code") == null
                ? "phiếu nháp \"" + conflict.get("title") + "\" (mã số " + conflict.get("id") + ")"
                : "phiếu " + conflict.get("code");
        String scope = conflict.get("room_name") != null ? "phòng " + conflict.get("room_name")
                : conflict.get("campus_name") != null ? "cơ sở " + conflict.get("campus_name") : "cả trường";
        throw new FieldValidationException("room", "Không thể lập phiếu kiểm kê trùng phạm vi: " + name
                + " đang kiểm kê " + scope + ". Hãy xử lý xong phiếu đó trước khi lập phiếu mới.");
    }

    private CampusScope campusScope;

    @Autowired
    void setCampusScope(CampusScope campusScope) {
        this.campusScope = campusScope;
    }

    /** Phiếu kiểm kê đang mở của trường. {@code canOpen} cho biết người xem có mở được phiếu không. */
    public record ActiveInventory(Long id, String code, String title, VoucherStatus status,
            String roomName, boolean canOpen, String campusName) {
    }

    public List<ActiveInventory> activeForMySchool() {
        Long schoolId = principals.current().orElseThrow().schoolId();
        if (schoolId == null) {
            return List.of();
        }
        List<InventorySession> active = sessions.findAll((root, query, cb) -> cb.and(
                cb.equal(root.get("school").get("id"), schoolId),
                root.get("status").in(VoucherStatus.DRAFT, VoucherStatus.PENDING, VoucherStatus.APPROVED)));
        if (active.isEmpty()) {
            return List.of();
        }
        Set<Long> readableIds = sessions.findAll(rowLevel.<InventorySession>scope(InventorySession.class,
                        com.g123.sfems.shared.security.rowlevel.Action.READ)
                .and(campusRead())
                .and((root, query, cb) -> root.get("id").in(active.stream().map(InventorySession::getId).toList())))
                .stream().map(InventorySession::getId).collect(Collectors.toSet());
        Map<Long, String> campusNames = campusScope.activeCampuses(schoolId).stream()
                .collect(Collectors.toMap(CampusScope.CampusLabel::id, CampusScope.CampusLabel::name));
        return active.stream().map(s -> new ActiveInventory(s.getId(), s.getCode(), s.getTitle(), s.getStatus(),
                s.getRoom() == null ? null : s.getRoom().getName(), readableIds.contains(s.getId()),
                s.getRoom() == null && s.getCampusId() != null ? campusNames.get(s.getCampusId()) : null)).toList();
    }

    /**
     * Phiếu theo đợt của cấp trên phải kiểm kê cả trường, mỗi trường một phiếu còn hiệu lực cho một đợt.
     * Tài khoản một cơ sở không lập được phiếu này vì chỉ thấy thiết bị của cơ sở mình. Quá hạn của đợt vẫn lập được.
     */
    private void requireFitsCampaign(InventorySession voucher, InventoryCampaign campaign, Room room) {
        if (campusScope.pinnedCampusIn(voucher.getSchool().getId()) != null) {
            throw new FieldValidationException("campaign",
                    "Kiểm kê theo đợt của cấp trên là kiểm kê toàn bộ các cơ sở của trường, mỗi trường một biên bản. "
                            + "Tài khoản của bạn chỉ quản lý một cơ sở nên không lập được phiếu này: nhờ tài khoản "
                            + "quản lý cả trường lập phiếu cho đợt. Muốn kiểm kê riêng cơ sở mình thì lập phiếu không gắn đợt.");
        }
        if (room != null) {
            throw new FieldValidationException("room",
                    "Kiểm kê theo đợt của cấp trên là kiểm kê toàn bộ: để trống phạm vi (cả trường). "
                            + "Muốn kiểm kê riêng một phòng thì lập phiếu không gắn đợt.");
        }
        List<InventorySession> live = sessions.findLiveForCampaign(voucher.getSchool().getId(), campaign.getId(),
                List.of(VoucherStatus.CANCELLED, VoucherStatus.REJECTED));
        if (!live.isEmpty()) {
            InventorySession existing = live.get(0);
            throw new FieldValidationException("campaign",
                    "Trường đã có phiếu kiểm kê cho đợt \"%s\" (%s). Mỗi trường nộp một biên bản cho một đợt — mở phiếu đó để làm tiếp."
                            .formatted(campaign.getTitle(),
                                    existing.getCode() != null ? existing.getCode() : "phiếu nháp \"" + existing.getTitle() + "\""));
        }
    }

    @Override
    protected void applyUpdate(InventorySession voucher, InventorySessionApi.Patch request) {
        if (request.title() != null && !request.title().isBlank()) {
            voucher.setTitle(request.title().trim());
        }
        if (request.inventoryDate() != null) {
            boolean changed = !request.inventoryDate().equals(voucher.getInventoryDate());
            voucher.setInventoryDate(request.inventoryDate());
            if (changed) {
                requireInventoryDate(voucher);
            }
        }
        if (request.council() != null) {
            voucher.setCouncil(requireCouncil(request.council()));
        }
        // Kiểm xong mọi dòng thì mới ghi được kết luận.
        boolean concluding = (request.conclusion() != null && !request.conclusion().isBlank())
                || (request.concludedBy() != null && !request.concludedBy().isBlank());
        if (concluding) {
            long unchecked = voucher.getLines().stream().filter(l -> l.getFound() == null).count();
            if (unchecked > 0) {
                throw new FieldValidationException("conclusion",
                        "Còn %d thiết bị chưa kiểm — kiểm đủ rồi mới nhập kết luận".formatted(unchecked));
            }
        }
        if (request.conclusion() != null) {
            String conclusion = trimToNull(request.conclusion());
            if (conclusion != null && conclusion.length() < 10) {
                throw new FieldValidationException("conclusion", "Kết luận quá ngắn (ít nhất 10 ký tự)");
            }
            voucher.setConclusion(conclusion);
        }
        if (request.concludedBy() != null) {
            voucher.setConcludedBy(trimToNull(request.concludedBy().replaceAll("\\s+", " ")));
        }
        if (request.note() != null) {
            voucher.setNote(trimToNull(request.note()));
        }
        if (request.surplus() != null) {
            List<InventorySurplus> items = new ArrayList<>();
            int lineNo = 1;
            for (InventorySessionApi.SurplusInput input : request.surplus()) {
                if (input.catalog().id() == null) {
                    throw new FieldValidationException("surplus", "Thiết bị thừa %d: vui lòng chọn thiết bị".formatted(lineNo));
                }
                InventorySurplus item = new InventorySurplus();
                item.setLineNo(lineNo++);
                item.setCatalog(catalogs.get(input.catalog().id()));
                catalogs.requireOwnedBy(item.getCatalog(), voucher.getSchool(), lineNo - 1);
                item.setName(input.name() == null || input.name().isBlank() ? item.getCatalog().getName() : input.name().trim());
                item.setQuantity(input.quantity() == null ? 1 : input.quantity());
                item.setRoom(input.room() == null || input.room().id() == null ? null : rooms.getAcrossCampuses(input.room().id()));
                // Phòng của thiết bị thừa phải thuộc trường của phiếu.
                if (item.getRoom() != null && !item.getRoom().getSchool().getId().equals(voucher.getSchool().getId())) {
                    throw new FieldValidationException("surplus", "Thiết bị thừa %d: phòng không thuộc trường của phiếu".formatted(lineNo - 1));
                }
                item.setNote(trimToNull(input.note()));
                items.add(item);
            }
            voucher.replaceSurplus(items);
        }
    }

    /** Ghi kết quả kiểm đếm, chỉ khi phiếu còn nháp. */
    @Transactional
    public InventorySession count(Long id, InventorySessionApi.Count request) {
        InventorySession voucher = writable(id);
        requireDraft(voucher);
        for (InventorySessionApi.CountLine input : request.lines()) {
            InventoryLine line = voucher.getLines().stream()
                    .filter(l -> l.getId().equals(input.lineId()))
                    .findFirst()
                    .orElseThrow(() -> new FieldValidationException("lines", "Dòng không thuộc phiếu này"));
            line.setFound(input.found());
            if (Boolean.TRUE.equals(input.found())) {
                Room room = input.foundRoom() == null || input.foundRoom().id() == null
                        ? line.getExpectedRoom() : rooms.getAcrossCampuses(input.foundRoom().id());
                if (room != null && !room.getSchool().getId().equals(voucher.getSchool().getId())) {
                    throw new FieldValidationException("lines", "Phòng tìm thấy không thuộc trường của phiếu");
                }
                line.setFoundRoom(room);
                line.setFoundCondition(input.foundCondition() == null ? line.getExpectedCondition() : input.foundCondition());
                if (line.getExpectedQuantity() != null) {
                    if (input.countedQuantity() != null && input.countedQuantity().signum() < 0) {
                        throw new FieldValidationException("lines", "Số lượng đếm được không được âm");
                    }
                    // Đếm dư so với sổ thì phần dư khai ở Thiết bị thừa để duyệt xong thành phiếu ghi tăng.
                    if (input.countedQuantity() != null && input.countedQuantity().compareTo(line.getExpectedQuantity()) > 0) {
                        throw new FieldValidationException("lines", countedOverBook(line, input.countedQuantity()));
                    }
                    line.setCountedQuantity(input.countedQuantity() == null ? line.getExpectedQuantity() : input.countedQuantity());
                }
            } else {
                line.setFoundRoom(null);
                line.setFoundCondition(null);
                line.setCountedQuantity(null);
            }
            line.setNote(trimToNull(input.note()));
            if (input.details() != null) {
                line.setDetails(lineDetails(input.details(), voucher.getSchool(), line.getLineNo()));
            }
        }
        rowLevel.checkWritable(voucher);
        return initialize(repository.persist(voucher));
    }

    /** Phiếu phải có tổ kiểm kê, kiểm cả lúc lập và lúc sửa. */
    private static String requireCouncil(String council) {
        String value = trimToNull(council);
        if (value == null) {
            throw new FieldValidationException("council", "Vui lòng chọn người trong tổ kiểm kê");
        }
        return value;
    }

    /** Câu báo khi số đếm được lớn hơn số trên sổ của dòng vật tư. */
    static String countedOverBook(InventoryLine line, BigDecimal counted) {
        String name = line.getEquipmentName() != null ? line.getEquipmentName() : line.getEquipmentCode();
        return "Dòng %d (%s): đếm được %s, nhiều hơn số trên sổ %s. Ghi số trên sổ ở đây, phần dư thêm vào mục Thiết bị thừa"
                .formatted(line.getLineNo(), name, EquipmentLifecycle.quantityLabel(counted),
                        EquipmentLifecycle.quantityLabel(line.getExpectedQuantity()));
    }

    @Override
    protected void validateSubmit(InventorySession voucher) {
        long unchecked = voucher.getLines().stream().filter(l -> l.getFound() == null).count();
        if (unchecked > 0) {
            throw new FieldValidationException("lines",
                    "Còn %d thiết bị chưa kiểm — ghi \"có\" hoặc \"không thấy\" cho mọi dòng trước khi trình biên bản"
                            .formatted(unchecked));
        }
        if (voucher.getCouncil() == null || voucher.getCouncil().isBlank()) {
            throw new FieldValidationException("council",
                    "Chưa khai tổ kiểm kê — sửa phiếu, chọn người trong tổ rồi trình lại biên bản");
        }
        if (voucher.getConclusion() == null || voucher.getConclusion().isBlank()) {
            throw new FieldValidationException("conclusion", "Vui lòng nhập kết luận của tổ kiểm kê trước khi trình");
        }
        if (voucher.getConcludedBy() == null || voucher.getConcludedBy().isBlank()) {
            throw new FieldValidationException("concludedBy", "Vui lòng chọn người kết luận trước khi trình");
        }
        // Phiếu theo đợt được lập trước ngày hiệu lực để chuẩn bị, nên tới lúc trình mới kiểm ngày.
        if (voucher.getCampaign() != null && voucher.getInventoryDate() != null
                && voucher.getInventoryDate().isBefore(voucher.getCampaign().getCutoffDate())) {
            throw new FieldValidationException("inventoryDate", "Ngày kiểm kê không được trước ngày hiệu lực của đợt");
        }
    }

    /** Phiếu trường tự lập thì ngày kiểm kê lùi tối đa một năm. Phiếu theo đợt kiểm theo ngày hiệu lực lúc trình. */
    private static void requireInventoryDate(InventorySession voucher) {
        if (voucher.getCampaign() == null) {
            VoucherDates.requireRecent("inventoryDate", "Ngày kiểm kê", voucher.getInventoryDate());
        }
    }

    /**
     * Phiếu được duyệt thì ghi kết quả vào hồ sơ từng thiết bị: không thấy là "Mất", sai vị trí thì chuyển về phòng đã
     * thấy và đổi trạng thái theo phòng đó, khác tình trạng thì ghi tình trạng đã thấy. Lô theo số lượng đếm thiếu thì
     * số lượng trên sổ thành số đếm được. Thiết bị không còn ở trạng thái trên sổ thì chỉ ghi lịch sử.
     */
    @Override
    protected void onApproved(InventorySession voucher) {
        VoucherRef ref = VoucherRef.of(RESOURCE_NAME, voucher);
        for (InventoryLine line : voucher.getLines()) {
            Set<Discrepancy> found = line.discrepancies();
            Equipment item = line.getEquipment();
            if (item == null) {
                // Thiết bị đang nằm trên phiếu chưa duyệt không xoá được, nên dòng trống chỉ để phòng hờ.
                continue;
            }
            if (found.isEmpty()) {
                lifecycle.event(item, Action.KIEM_KE, ref, "Kiểm kê: khớp hệ thống");
                continue;
            }
            boolean onBook = ON_BOOK.contains(item.getStatus());
            if (found.contains(Discrepancy.MISSING)) {
                if (onBook) {
                    lifecycle.status(item, AssetStatus.LOST, Action.KIEM_KE, ref, "Kiểm kê: không tìm thấy — ghi mất");
                } else {
                    lifecycle.event(item, Action.KIEM_KE, ref, "Kiểm kê: không tìm thấy");
                }
                continue;
            }
            if (found.contains(Discrepancy.WRONG_ROOM)) {
                String note = "Kiểm kê: thấy ở " + (line.getFoundRoom() == null ? "kho" : line.getFoundRoom().getName())
                        + ", hệ thống ghi " + (line.getExpectedRoom() == null ? "kho" : line.getExpectedRoom().getName());
                if (onBook) {
                    lifecycle.room(item, line.getFoundRoom(), Action.KIEM_KE, ref, note);
                    AssetStatus status = EquipmentService.isStoreroom(line.getFoundRoom())
                            ? AssetStatus.IN_STOCK : AssetStatus.IN_USE;
                    if (item.getStatus() != status) {
                        lifecycle.status(item, status, Action.KIEM_KE, ref, note);
                    }
                } else {
                    lifecycle.event(item, Action.KIEM_KE, ref, note);
                }
            }
            if (found.contains(Discrepancy.SHORTAGE)) {
                String note = "Kiểm kê: đếm được " + EquipmentLifecycle.quantityLabel(line.getCountedQuantity())
                        + ", sổ ghi " + EquipmentLifecycle.quantityLabel(line.getExpectedQuantity());
                if (onBook) {
                    lifecycle.quantity(item, line.getCountedQuantity(), Action.KIEM_KE, ref, note);
                } else {
                    lifecycle.event(item, Action.KIEM_KE, ref, note);
                }
            }
            if (found.contains(Discrepancy.CONDITION)) {
                String note = "Kiểm kê: tình trạng " + conditionText(line.getExpectedCondition()) + " → "
                        + conditionText(line.getFoundCondition());
                if (onBook) {
                    lifecycle.condition(item, line.getFoundCondition(), Action.KIEM_KE, ref, note);
                } else {
                    lifecycle.event(item, Action.KIEM_KE, ref, note);
                }
            }
        }
        workflow.complete(voucher, RESOURCE_NAME, "Đã ghi kết quả kiểm kê vào hồ sơ thiết bị");
        if (pendingCount(voucher, FollowUp.SURPLUS) > 0) {
            followUp(voucher.getId(), FollowUp.SURPLUS);
        }
    }

    /** Trạng thái còn trên sổ. Chỉ các thiết bị này được kiểm kê đổi trạng thái, phòng, tình trạng. */
    private static final Set<AssetStatus> ON_BOOK = Set.of(AssetStatus.IN_STOCK, AssetStatus.IN_USE);

    private static String conditionText(EquipmentCondition condition) {
        return condition == null ? "chưa ghi" : EquipmentLifecycle.conditionLabel(condition);
    }

    /** Nhóm chênh lệch lập nhanh được phiếu xử lý. Hiện chỉ có thiết bị thừa, lập phiếu ghi tăng. */
    public enum FollowUp {
        SURPLUS("equipment_intakes", "thiết bị thừa");

        private final String resource;
        private final String label;

        FollowUp(String resource, String label) {
            this.resource = resource;
            this.label = label;
        }

        public String resource() {
            return resource;
        }
    }

    /** Một nhóm chênh lệch: {@code total} là số ghi trên phiếu, {@code pending} là số chưa có phiếu xử lý. */
    public record FollowUpState(FollowUp kind, String resource, int total, int pending) {
    }

    /** Loại phiếu và id các phiếu nháp vừa lập. */
    public record FollowUpResult(String resource, List<Long> ids) {
    }

    @Transactional(readOnly = true)
    public List<FollowUpState> followUps(Long id) {
        InventorySession session = get(id);
        if (session.getStatus() != VoucherStatus.COMPLETED) {
            return List.of();
        }
        List<FollowUpState> states = new ArrayList<>();
        for (FollowUp kind : FollowUp.values()) {
            int total = session.getSurplus().size();
            if (total > 0) {
                states.add(new FollowUpState(kind, kind.resource, total, pendingCount(session, kind)));
            }
        }
        return states;
    }

    /**
     * Lập nhanh phiếu nháp cho một nhóm chênh lệch của phiếu đã duyệt.
     * Dùng chung listener với lúc duyệt nên phiếu tạo ra giống nhau.
     */
    @Transactional
    public FollowUpResult followUp(Long id, FollowUp kind) {
        InventorySession session = get(id);
        if (session.getStatus() != VoucherStatus.COMPLETED) {
            throw new FieldValidationException("status", "Biên bản chưa được duyệt — chưa lập phiếu xử lý được");
        }
        if (pendingCount(session, kind) == 0) {
            throw new FieldValidationException("kind",
                    "Không còn %s nào chưa có phiếu — xem khối Phiếu liên quan".formatted(kind.label));
        }
        Long schoolId = session.getSchool().getId();
        String note = "Theo biên bản kiểm kê " + session.getCode();
        Long before = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM " + kind.resource, Long.class);
        events.publishEvent(new InventoryFindings.Surplus(schoolId, session.getSurplus().stream()
                .map(s -> new InventoryFindings.Item(s.getCatalog().getId(), s.getName(), s.getQuantity(),
                        s.getRoom() == null ? null : s.getRoom().getId()))
                .toList(), session.getId(), session.getCode(), note));
        entityManager.flush();
        return new FollowUpResult(kind.resource, jdbc.queryForList("SELECT id FROM " + kind.resource
                + " WHERE source_resource = ? AND source_id = ? AND id > ? ORDER BY id", Long.class,
                RESOURCE_NAME, session.getId(), before));
    }

    /** Phiếu kiểm kê đã có phiếu ghi tăng còn hiệu lực thì không lập thêm. */
    private int pendingCount(InventorySession session, FollowUp kind) {
        Integer active = jdbc.queryForObject("SELECT COUNT(*) FROM " + kind.resource + " WHERE source_resource = ?"
                + " AND source_id = ? AND status NOT IN ('CANCELLED', 'REJECTED')", Integer.class,
                RESOURCE_NAME, session.getId());
        return active != null && active > 0 ? 0 : session.getSurplus().size();
    }

    @Override
    @Transactional(propagation = Propagation.SUPPORTS)
    public Set<String> actions(InventorySession voucher, Map<String, Boolean> can, boolean canApprove) {
        Set<String> actions = new LinkedHashSet<>(super.actions(voucher, can, canApprove));
        actions.remove("complete");
        if (voucher.getStatus() == VoucherStatus.DRAFT && Boolean.TRUE.equals(can.get("write"))) {
            actions.add("count");
        }
        return actions;
    }

    /** Danh sách không nạp các dòng, số tóm tắt lấy từ {@link #summaries}. */
    @Override
    protected InventorySession initializeForList(InventorySession voucher) {
        return voucher;
    }

    /** Số tóm tắt của từng phiếu, đếm bằng SQL. Cách đếm phải khớp {@code InventoryLine.discrepancies()}. */
    @Transactional(readOnly = true)
    public Map<Long, InventorySessionApi.Summary> summaries(Collection<Long> sessionIds) {
        Map<Long, InventorySessionApi.Summary> result = new HashMap<>();
        if (sessionIds.isEmpty()) {
            return result;
        }
        String in = sessionIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        Map<Long, Integer> surplus = new HashMap<>();
        jdbc.query("SELECT session_id, COALESCE(SUM(quantity), 0) FROM inventory_surplus WHERE session_id IN (" + in
                + ") GROUP BY session_id", rs -> {
                    surplus.put(rs.getLong(1), rs.getInt(2));
                });
        jdbc.query("""
                SELECT session_id, COUNT(*), COUNT(found),
                       COUNT(*) FILTER (WHERE found AND expected_room_id IS NOT DISTINCT FROM found_room_id
                                        AND (found_condition IS NULL OR found_condition = expected_condition)
                                        AND NOT COALESCE(counted_quantity < expected_quantity, FALSE)),
                       COUNT(*) FILTER (WHERE NOT found),
                       COUNT(*) FILTER (WHERE found AND expected_room_id IS DISTINCT FROM found_room_id),
                       COUNT(*) FILTER (WHERE found AND found_condition IS NOT NULL
                                        AND found_condition IS DISTINCT FROM expected_condition)
                FROM inventory_lines WHERE session_id IN (%s) GROUP BY session_id""".formatted(in), rs -> {
                    long id = rs.getLong(1);
                    result.put(id, new InventorySessionApi.Summary(rs.getInt(2), rs.getInt(3), rs.getInt(4),
                            rs.getInt(5), rs.getInt(6), rs.getInt(7), surplus.getOrDefault(id, 0)));
                });
        for (Long id : sessionIds) {
            result.computeIfAbsent(id, k -> new InventorySessionApi.Summary(0, 0, 0, 0, 0, 0,
                    surplus.getOrDefault(k, 0)));
        }
        return result;
    }

    @Override
    protected InventorySession initialize(InventorySession voucher) {
        Hibernate.initialize(voucher.getLines());
        Hibernate.initialize(voucher.getSurplus());
        return voucher;
    }

    @Override
    protected Specification<InventorySession> filters(ListParams params) {
        List<Specification<InventorySession>> specs = new ArrayList<>();
        for (ListParams.Criterion c : params.filters()) {
            Specification<InventorySession> spec = switch (c.field()) {
                case "inventoryDate" -> VoucherSpecs.date("inventoryDate", c);
                case "campaign.id" -> (root, q, cb) -> cb.equal(root.get("campaign").get("id"), Long.valueOf(c.value()));
                default -> null;
            };
            if (spec != null) {
                specs.add(spec);
            }
        }
        // Phiếu theo đợt lấy năm học của đợt, phiếu trường tự lập lấy theo ngày kiểm kê.
        Long yearId = VoucherSpecs.schoolYearId(params);
        if (yearId != null) {
            specs.add((root, q, cb) -> {
                var campaignYear = root.join("campaign", JoinType.LEFT).join("schoolYear", JoinType.LEFT);
                return cb.or(cb.equal(campaignYear.get("id"), yearId), cb.and(cb.isNull(campaignYear.get("id")),
                        VoucherSpecs.inSchoolYear(q, cb, root.get("inventoryDate"), yearId)));
            });
        }
        params.search().ifPresent(term -> specs.add((root, q, cb) -> cb.or(
                ListParams.foldedLike(cb, root.get("code"), term),
                ListParams.foldedLike(cb, root.get("title"), term))));
        return Specification.allOf(specs);
    }

    @Override
    protected Set<String> sortable() {
        return Set.of("id", "code", "status", "inventoryDate", "createdAt", "updatedAt");
    }

    /** Các trường dùng để lọc phiếu kiểm kê theo cơ sở, {@code InventoryCampaignService} dùng lại. */
    public static final VoucherCampus.Shape CAMPUS_SHAPE = VoucherCampus.Shape.of(List.of("room"), List.of(),
            new VoucherCampus.Line("lines", List.of("expectedRoom", "foundRoom"), List.of("equipment")),
            new VoucherCampus.Line("surplus", List.of("room"), List.of()));

    @Override
    protected VoucherCampus.Shape campusShape() {
        return CAMPUS_SHAPE;
    }
}
