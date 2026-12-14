package com.g123.sfems.domain.catalog.ward;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Phường / xã của TP.HCM theo cấu trúc hành chính từ 2025, không còn cấp quận / huyện.
 * Mã là mã đơn vị hành chính của Tổng cục Thống kê.
 */
@Entity
@Table(name = "wards")
public class Ward extends CatalogEntity {
}
