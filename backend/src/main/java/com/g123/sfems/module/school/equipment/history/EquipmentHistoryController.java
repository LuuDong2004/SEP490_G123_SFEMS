package com.g123.sfems.module.school.equipment.history;

import com.g123.sfems.domain.school.equipment.EquipmentHistory;
import com.g123.sfems.module.school.equipment.EquipmentService;
import java.time.Instant;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API lịch sử thiết bị {@code GET /api/equipment/{id}/history}, mới nhất trước.
 * Đọc thiết bị qua {@link EquipmentService#get} trước để thiết bị ngoài phạm vi trả về 404.
 */
@RestController
@RequestMapping("/api/equipment")
public class EquipmentHistoryController {

    public record HistoryResponse(
            Long id,
            EquipmentHistory.Action action,
            String field,
            String fromValue,
            String toValue,
            String voucherResource,
            Long voucherId,
            String voucherCode,
            String note,
            String actorName,
            Instant createdAt) {

        static HistoryResponse from(EquipmentHistory row) {
            return new HistoryResponse(row.getId(), row.getAction(), row.getField(), row.getFromValue(),
                    row.getToValue(), row.getVoucherResource(), row.getVoucherId(), row.getVoucherCode(),
                    row.getNote(), row.getActorName(), row.getCreatedAt());
        }
    }

    private final EquipmentService equipment;
    private final EquipmentHistoryService history;

    public EquipmentHistoryController(EquipmentService equipment, EquipmentHistoryService history) {
        this.equipment = equipment;
        this.history = history;
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('equipment:read')")
    public List<HistoryResponse> history(@PathVariable Long id) {
        equipment.get(id);
        return history.of(id).stream().map(HistoryResponse::from).toList();
    }
}
