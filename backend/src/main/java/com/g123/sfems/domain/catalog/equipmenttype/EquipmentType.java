package com.g123.sfems.domain.catalog.equipmenttype;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Loại thiết bị, danh mục dùng chung cho mọi trường. */
@Entity
@Table(name = "equipment_types")
public class EquipmentType extends CatalogEntity {
}
