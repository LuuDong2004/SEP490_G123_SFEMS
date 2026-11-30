package com.g123.sfems.module.school.intake;

import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.shared.data.SecuredRepository;

/** Truy cập phiếu ghi tăng, đọc và ghi theo phạm vi dữ liệu của người gọi. */
public interface EquipmentIntakeRepository extends SecuredRepository<EquipmentIntake, Long> {
}
