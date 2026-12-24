package com.g123.sfems.module.school.inventory;

import com.g123.sfems.domain.school.inventory.InventorySession;
import com.g123.sfems.module.school.voucher.VoucherPolicies;
import org.springframework.stereotype.Component;

/** Phân quyền dòng của phiếu kiểm kê. */
@Component
public class InventorySessionPolicies extends VoucherPolicies<InventorySession> {

    @Override
    public String resource() {
        return "inventory_sessions";
    }

    @Override
    public Class<InventorySession> entityClass() {
        return InventorySession.class;
    }
}
