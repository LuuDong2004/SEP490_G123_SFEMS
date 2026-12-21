package com.g123.sfems.domain.school.equipment;

/** Các giá trị cố định của thiết bị. Database lưu tên hằng, nhãn tiếng Việt ở frontend. */
public final class EquipmentEnums {

    private EquipmentEnums() {
    }

    /** Vật lý, số hay hỗ trợ học tập. Quyết định nhóm TB / PM / HL trong mã thiết bị. */
    public enum PhysicalDigitalType {
        PHYSICAL,
        DIGITAL,
        LEARNING_SUPPORT
    }

    /** Tình trạng kỹ thuật. */
    public enum EquipmentCondition {
        TOT,
        TRUNG_BINH,
        KEM
    }

    /**
     * Trạng thái của thiết bị. {@code IN_STOCK}: ở kho. {@code IN_USE}: đang ở phòng.
     * {@code LOST}: ra khỏi sổ, chỉ do duyệt biên bản kiểm kê đặt.
     */
    public enum AssetStatus {
        IN_STOCK,
        IN_USE,
        LOST
    }
}
