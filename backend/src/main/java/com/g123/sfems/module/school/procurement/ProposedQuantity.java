package com.g123.sfems.module.school.procurement;

/**
 * Cách đếm số đang đề xuất của một thiết bị ở một trường, dùng chung cho {@link AdequacyService},
 * {@link YearAdequacyService} và cùng luật với {@link PurchaseProposalService#overlaps}.
 * Đề xuất chưa hoàn tất thì lấy số đề nghị, đã hoàn tất thì lấy số đưa vào kế hoạch, rồi trừ phần đã về
 * theo phiếu ghi tăng hoàn tất.
 */
final class ProposedQuantity {

    private ProposedQuantity() {
    }

    /**
     * Câu SQL trả ba cột {@code school_id, catalog_id, n}.
     *
     * @param statuses các trạng thái đề xuất, đã có dấu nháy ({@code 'PENDING', 'APPROVED'})
     * @param where    điều kiện thêm trên bí danh {@code p}, bắt đầu bằng {@code " AND"} hoặc để rỗng
     */
    static String sql(String statuses, String where) {
        return """
                SELECT q.school_id, q.catalog_id, SUM(GREATEST(q.n - COALESCE(r.n, 0), 0))::int AS n
                FROM (SELECT p.id AS proposal_id, p.school_id, l.catalog_id,
                             SUM(CASE WHEN p.status = 'COMPLETED' THEN COALESCE(l.planned_quantity, l.quantity)
                                      ELSE l.quantity END) AS n
                      FROM purchase_proposals p JOIN purchase_proposal_lines l ON l.proposal_id = p.id
                      WHERE p.status IN (%s)%s
                      GROUP BY 1, 2, 3) q
                LEFT JOIN (SELECT i.source_id, il.catalog_id, SUM(il.received_quantity) AS n
                           FROM equipment_intakes i JOIN equipment_intake_lines il ON il.intake_id = i.id
                           WHERE i.source_resource = 'purchase_proposals' AND i.status = 'COMPLETED'
                           GROUP BY 1, 2) r ON r.source_id = q.proposal_id AND r.catalog_id = q.catalog_id
                GROUP BY 1, 2
                HAVING SUM(GREATEST(q.n - COALESCE(r.n, 0), 0)) > 0""".formatted(statuses, where);
    }
}
