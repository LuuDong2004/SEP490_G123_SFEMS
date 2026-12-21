package com.g123.sfems.module.school.equipment;

import com.g123.sfems.domain.school.equipment.Equipment;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.AssetStatus;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.EquipmentCondition;
import com.g123.sfems.domain.school.equipment.EquipmentHistory.Action;
import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.module.school.equipment.history.EquipmentHistoryService;
import com.g123.sfems.module.school.equipment.history.EquipmentHistoryService.VoucherRef;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Đổi vị trí, người quản lý, trạng thái, tình trạng của thiết bị và ghi luôn một dòng lịch sử.
 * Phiếu phải đổi qua lớp này, gọi thẳng setter của {@code Equipment} thì lịch sử bị thiếu.
 */
@Component
public class EquipmentLifecycle {

    private final EquipmentHistoryService history;

    public EquipmentLifecycle(EquipmentHistoryService history) {
        this.history = history;
    }

    public void room(Equipment item, Room room, Action action, VoucherRef voucher, String note) {
        String from = roomLabel(item.getRoom());
        item.setRoom(room);
        history.change(item, action, "room", from, roomLabel(room), voucher, note);
    }

    /**
     * Người quản lý khi phiếu xếp thiết bị vào phòng: người nhận trên phiếu, không ghi thì lấy cán bộ phụ trách phòng.
     */
    public static Staff keeperOf(Staff receiver, Room room) {
        if (receiver != null) {
            return receiver;
        }
        return room == null ? null : room.getManagingStaff();
    }

    public void status(Equipment item, AssetStatus status, Action action, VoucherRef voucher, String note) {
        String from = statusLabel(item.getStatus());
        item.setStatus(status);
        history.change(item, action, "status", from, statusLabel(status), voucher, note);
    }

    public void condition(Equipment item, EquipmentCondition condition, Action action, VoucherRef voucher,
            String note) {
        if (condition == null) {
            return;
        }
        String from = conditionLabel(item.getCondition());
        item.setCondition(condition);
        history.change(item, action, "condition", from, conditionLabel(condition), voucher, note);
    }

    /** Đổi số lượng của lô theo số lượng, vd. kiểm kê đếm thiếu. */
    public void quantity(Equipment item, BigDecimal quantity, Action action, VoucherRef voucher, String note) {
        if (quantity == null) {
            return;
        }
        String from = quantityLabel(item.getQuantity());
        item.setQuantity(quantity);
        history.change(item, action, "quantity", from, quantityLabel(quantity), voucher, note);
    }

    public static String quantityLabel(BigDecimal quantity) {
        return quantity == null ? null : quantity.stripTrailingZeros().toPlainString();
    }

    /** Ghi một sự kiện không đổi dữ liệu nào, vd. kiểm kê thấy đúng. */
    public void event(Equipment item, Action action, VoucherRef voucher, String note) {
        history.event(item, action, voucher, note);
    }

    static String roomLabel(Room room) {
        return room == null ? "Kho" : room.getName();
    }

    static String staffLabel(Staff staff) {
        return staff == null ? null : staff.getName();
    }

    public static String statusLabel(AssetStatus status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case IN_STOCK -> "Trong kho";
            case IN_USE -> "Đang sử dụng";
            case LOST -> "Mất";
        };
    }

    public static String conditionLabel(EquipmentCondition condition) {
        if (condition == null) {
            return null;
        }
        return switch (condition) {
            case TOT -> "Tốt";
            case TRUNG_BINH -> "Trung bình";
            case KEM -> "Kém";
        };
    }
}
