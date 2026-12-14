package com.g123.sfems.domain.school.inventory;

import com.g123.sfems.domain.school.equipment.Equipment;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.EquipmentCondition;
import com.g123.sfems.domain.school.facility.Room;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Một dòng kiểm kê: sổ ghi gì ({@code expected*}) và tổ kiểm kê thấy gì ({@code found*}).
 * Hồ sơ thiết bị đã mất có thể bị xoá sau khi duyệt, khi đó {@link #equipment} thành {@code null} và biên bản đọc
 * mã, tên chụp lúc lập phiếu. Không để {@code optional = false}: INNER JOIN sẽ làm mất các dòng này.
 */
@Entity
@Table(name = "inventory_lines")
public class InventoryLine {

    /** Loại chênh lệch. Một dòng có thể có nhiều loại cùng lúc. */
    public enum Discrepancy {
        MISSING,
        WRONG_ROOM,
        /** Tình trạng thực tế khác trên sổ. Duyệt biên bản thì ghi tình trạng mới vào hồ sơ. */
        CONDITION,
        /** Hoá chất, vật tư theo lô đếm được ít hơn số trên sổ. */
        SHORTAGE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "line_no", nullable = false)
    private Integer lineNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private InventorySession session;

    /** Thiết bị trên sổ, {@code null} khi hồ sơ đã bị xoá sau khi biên bản duyệt xong. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "equipment_id")
    private Equipment equipment;

    /** Mã thiết bị chụp lúc lập phiếu, để biên bản vẫn đọc được khi hồ sơ đã xoá. */
    @Column(name = "equipment_code", length = 64)
    private String equipmentCode;

    @Column(name = "equipment_name", length = 255)
    private String equipmentName;

    @Column(length = 255)
    private String note;

    /** Trường chứng từ riêng của loại phiếu, JSON theo {@code voucher-forms}. */
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String details = "{}";

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "expected_room_id")
    private Room expectedRoom;

    @Enumerated(EnumType.STRING)
    @Column(name = "expected_condition", length = 20)
    private EquipmentCondition expectedCondition;

    /** Có thấy thiết bị không, {@code null} là chưa kiểm tới. */
    @Column
    private Boolean found;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "found_room_id")
    private Room foundRoom;

    @Enumerated(EnumType.STRING)
    @Column(name = "found_condition", length = 20)
    private EquipmentCondition foundCondition;

    /** Số lượng trên sổ lúc lập phiếu, chỉ có ở hoá chất, vật tư quản lý theo lô. */
    @Column(name = "expected_quantity", precision = 18, scale = 3)
    private BigDecimal expectedQuantity;

    /** Số đếm được, {@code null} là chưa đếm (coi như đủ khi đã ghi có). */
    @Column(name = "counted_quantity", precision = 18, scale = 3)
    private BigDecimal countedQuantity;

    /**
     * Các chênh lệch giữa sổ và thực tế, rỗng là khớp hoặc chưa kiểm.
     * Cùng phép đếm với SQL của {@code InventorySessionService.summaries}, {@code InventoryDiscrepancies} và báo cáo
     * kiểm kê, sửa một chỗ phải sửa các chỗ kia.
     */
    public Set<Discrepancy> discrepancies() {
        Set<Discrepancy> result = EnumSet.noneOf(Discrepancy.class);
        if (found == null) {
            return result;
        }
        if (!found) {
            result.add(Discrepancy.MISSING);
            return result;
        }
        if (!Objects.equals(id(expectedRoom), id(foundRoom))) {
            result.add(Discrepancy.WRONG_ROOM);
        }
        if (foundCondition != null && foundCondition != expectedCondition) {
            result.add(Discrepancy.CONDITION);
        }
        if (expectedQuantity != null && countedQuantity != null && countedQuantity.compareTo(expectedQuantity) < 0) {
            result.add(Discrepancy.SHORTAGE);
        }
        return result;
    }

    private static Long id(Room room) {
        return room == null ? null : room.getId();
    }

    public Long getId() {
        return id;
    }

    public Integer getLineNo() {
        return lineNo;
    }

    public void setLineNo(Integer lineNo) {
        this.lineNo = lineNo;
    }

    public Equipment getEquipment() {
        return equipment;
    }

    /** Gắn thiết bị và chụp luôn mã, tên của nó. */
    public void setEquipment(Equipment equipment) {
        this.equipment = equipment;
        if (equipment != null) {
            this.equipmentCode = equipment.getCode();
            this.equipmentName = equipment.getName();
        }
    }

    /** Mã thiết bị của hồ sơ, hồ sơ đã xoá thì lấy bản chụp lúc lập phiếu. */
    public String getEquipmentCode() {
        return equipment != null ? equipment.getCode() : equipmentCode;
    }

    public String getEquipmentName() {
        return equipment != null ? equipment.getName() : equipmentName;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getDetails() {
        return details;
    }

    public void setDetails(String details) {
        this.details = details == null ? "{}" : details;
    }

    public InventorySession getSession() {
        return session;
    }

    public void setSession(InventorySession session) {
        this.session = session;
    }

    public BigDecimal getExpectedQuantity() {
        return expectedQuantity;
    }

    public void setExpectedQuantity(BigDecimal expectedQuantity) {
        this.expectedQuantity = expectedQuantity;
    }

    public BigDecimal getCountedQuantity() {
        return countedQuantity;
    }

    public void setCountedQuantity(BigDecimal countedQuantity) {
        this.countedQuantity = countedQuantity;
    }

    public Room getExpectedRoom() {
        return expectedRoom;
    }

    public void setExpectedRoom(Room expectedRoom) {
        this.expectedRoom = expectedRoom;
    }

    public EquipmentCondition getExpectedCondition() {
        return expectedCondition;
    }

    public void setExpectedCondition(EquipmentCondition expectedCondition) {
        this.expectedCondition = expectedCondition;
    }

    public Boolean getFound() {
        return found;
    }

    public void setFound(Boolean found) {
        this.found = found;
    }

    public Room getFoundRoom() {
        return foundRoom;
    }

    public void setFoundRoom(Room foundRoom) {
        this.foundRoom = foundRoom;
    }

    public EquipmentCondition getFoundCondition() {
        return foundCondition;
    }

    public void setFoundCondition(EquipmentCondition foundCondition) {
        this.foundCondition = foundCondition;
    }
}
