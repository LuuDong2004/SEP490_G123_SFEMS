package com.g123.sfems.module.school.equipment;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.school.equipment.EquipmentEnums.AssetStatus;
import org.junit.jupiter.api.Test;

/** Cột Trạng thái của tệp xuất danh sách thiết bị ghi tiếng Việt cho MỌI trạng thái, kể cả "Mất" (BC-X01). */
class EquipmentStatusLabelTest {

    @Test
    void everyAssetStatusHasAVietnameseLabel() {
        for (AssetStatus status : AssetStatus.values()) {
            assertThat(EquipmentItemsController.statusLabel(status.name())).as(status.name()).isNotEqualTo(status.name());
        }
        assertThat(EquipmentItemsController.statusLabel("LOST")).isEqualTo("Mất");
    }
}
