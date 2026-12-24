import { useQuery } from "@tanstack/react-query";

import { kyInstance } from "@/shared/api/data";
import type { VoucherApprovers, VoucherEvent } from "@/domains/voucher/types";

/** Nhật ký duyệt của một phiếu. `VoucherActions` làm mới khoá truy vấn này sau mỗi bước. */
export function useVoucherEvents(resource: string, id: number | undefined) {
  return useQuery({
    queryKey: ["voucher_events", resource, id],
    enabled: id != null,
    queryFn: () =>
      kyInstance
        .get("voucher_events", { searchParams: { resource, voucherId: String(id) } })
        .json<VoucherEvent[]>(),
  });
}

/**
 * Người duyệt của phiếu lúc này. Khoá nằm dưới `["voucher_events", resource, id]` nên được làm mới cùng nhật
 * ký duyệt, thêm `status` để đổi trạng thái là đọc lại.
 */
export function useVoucherApprovers(resource: string, id: number | undefined, status?: string) {
  return useQuery({
    queryKey: ["voucher_events", resource, id, "approvers", status],
    enabled: id != null,
    queryFn: () =>
      kyInstance
        .get("voucher_events/approvers", { searchParams: { resource, voucherId: String(id) } })
        .json<VoucherApprovers>(),
  });
}
