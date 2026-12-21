package com.g123.sfems.module.school.intake;

import com.g123.sfems.shared.data.RecordAccess;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

/** Quyền đọc, ghi tệp đính kèm theo dòng của phiếu ghi tăng, theo quyền trên phiếu chứa dòng. */
@Component
public class EquipmentIntakeLineAccess implements RecordAccess {

    public static final String RESOURCE_NAME = "equipment_intake_lines";

    private final EntityManager entityManager;
    private final EquipmentIntakeService intakes;

    public EquipmentIntakeLineAccess(EntityManager entityManager, EquipmentIntakeService intakes) {
        this.entityManager = entityManager;
        this.intakes = intakes;
    }

    @Override
    public String resource() {
        return RESOURCE_NAME;
    }

    @Override
    public String permission() {
        return EquipmentIntakeService.RESOURCE_NAME;
    }

    @Override
    public void checkReadable(Long id) {
        intakes.checkReadable(intakeOf(id));
    }

    @Override
    public void checkWritable(Long id) {
        // Chỉ thêm, xoá tệp được khi phiếu còn nháp.
        intakes.checkWritable(intakeOf(id));
    }

    private Long intakeOf(Long lineId) {
        return entityManager
                .createQuery("select l.intake.id from EquipmentIntakeLine l where l.id = :id", Long.class)
                .setParameter("id", lineId)
                .getResultList()
                .stream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, lineId));
    }
}
