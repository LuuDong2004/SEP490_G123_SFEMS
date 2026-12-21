package com.g123.sfems.module.catalog.standard;

import com.g123.sfems.shared.data.RecordAccess;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

/**
 * Tệp đính kèm của một văn bản căn cứ trong bộ tiêu chuẩn ({@code resource = equipment_standard_documents}).
 * Văn bản là dòng con của bộ nên kiểm theo quyền {@code equipment_standards}, không có phạm vi dòng riêng.
 */
@Component
public class EquipmentStandardDocumentAccess implements RecordAccess {

    public static final String RESOURCE_NAME = "equipment_standard_documents";

    private final EntityManager entityManager;

    public EquipmentStandardDocumentAccess(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public String resource() {
        return RESOURCE_NAME;
    }

    @Override
    public String permission() {
        return "equipment_standards";
    }

    @Override
    public void checkReadable(Long id) {
        requireExists(id);
    }

    @Override
    public void checkWritable(Long id) {
        requireExists(id);
    }

    private void requireExists(Long id) {
        boolean found = !entityManager
                .createQuery("select d.id from EquipmentStandardDocument d where d.id = :id", Long.class)
                .setParameter("id", id)
                .getResultList()
                .isEmpty();
        if (!found) {
            throw new ResourceNotFoundException(RESOURCE_NAME, id);
        }
    }
}
