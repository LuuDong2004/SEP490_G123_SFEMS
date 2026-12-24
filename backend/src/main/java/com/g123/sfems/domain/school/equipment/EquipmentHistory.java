package com.g123.sfems.domain.school.equipment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Lịch sử của một thiết bị: mỗi dòng là một thay đổi, kèm phiếu đã gây ra thay đổi đó.
 * Phiếu hoàn tất và sửa tay trên hồ sơ đều ghi vào đây. Chỉ thêm, không sửa.
 */
@Entity
@Table(name = "equipment_history")
public class EquipmentHistory {

    /** Loại thay đổi. */
    public enum Action {
        GHI_TANG,
        CAP_NHAT,
        KIEM_KE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Action action;

    /** Trường dữ liệu bị đổi (phòng, người giữ, tình trạng…), {@code null} khi dòng là một sự kiện. */
    @Column(length = 40)
    private String field;

    @Column(name = "from_value", length = 500)
    private String fromValue;

    @Column(name = "to_value", length = 500)
    private String toValue;

    @Column(name = "voucher_resource", length = 60)
    private String voucherResource;

    @Column(name = "voucher_id")
    private Long voucherId;

    @Column(name = "voucher_code", length = 40)
    private String voucherCode;

    @Column(length = 500)
    private String note;

    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "actor_name", length = 150)
    private String actorName;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected EquipmentHistory() {
    }

    public EquipmentHistory(Long equipmentId, Action action, String field, String fromValue, String toValue,
            String voucherResource, Long voucherId, String voucherCode, String note, Long actorId,
            String actorName) {
        this.equipmentId = equipmentId;
        this.action = action;
        this.field = field;
        this.fromValue = truncate(fromValue);
        this.toValue = truncate(toValue);
        this.voucherResource = voucherResource;
        this.voucherId = voucherId;
        this.voucherCode = voucherCode;
        this.note = truncate(note);
        this.actorId = actorId;
        this.actorName = actorName;
        this.createdAt = Instant.now();
    }

    private static String truncate(String value) {
        return value == null || value.length() <= 500 ? value : value.substring(0, 497) + "...";
    }

    public Long getId() {
        return id;
    }

    public Long getEquipmentId() {
        return equipmentId;
    }

    public Action getAction() {
        return action;
    }

    public String getField() {
        return field;
    }

    public String getFromValue() {
        return fromValue;
    }

    public String getToValue() {
        return toValue;
    }

    public String getVoucherResource() {
        return voucherResource;
    }

    public Long getVoucherId() {
        return voucherId;
    }

    public String getVoucherCode() {
        return voucherCode;
    }

    public String getNote() {
        return note;
    }

    public Long getActorId() {
        return actorId;
    }

    public String getActorName() {
        return actorName;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
