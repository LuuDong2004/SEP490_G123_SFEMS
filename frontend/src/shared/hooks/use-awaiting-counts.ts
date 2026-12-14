import { createContext, useContext } from "react";
import { useCan, useList, type CrudFilter } from "@refinedev/core";

/** Làm mới số việc chờ trên menu mỗi phút. */
const REFRESH_MS = 60_000;

/** Số bản ghi đang chờ người đang đăng nhập xử lý của một loại, 0 khi không có quyền duyệt loại đó. */
function useWaiting(resource: string, filter: CrudFilter): number {
  const { data: can } = useCan({ resource, action: "approve" });
  const { result } = useList({
    resource,
    filters: [filter],
    pagination: { currentPage: 1, pageSize: 1 },
    queryOptions: { enabled: !!can?.can, refetchInterval: REFRESH_MS },
  });
  return can?.can ? (result?.total ?? 0) : 0;
}

const AWAITING_ME: CrudFilter = { field: "awaiting", operator: "eq", value: "me" };

/**
 * Số việc đang chờ người đang đăng nhập duyệt, theo loại. Phiếu của trường dùng bộ lọc `awaiting=me`,
 * kế hoạch mua sắm và đợt kiểm kê lọc theo trạng thái `PENDING`. Menu cộng dồn lên mục chứa loại đó.
 */
export function useAwaitingCounts(): Record<string, number> {
  return {
    purchase_proposals: useWaiting("purchase_proposals", AWAITING_ME),
    equipment_intakes: useWaiting("equipment_intakes", AWAITING_ME),
    inventory_sessions: useWaiting("inventory_sessions", AWAITING_ME),
    procurement_plans: useWaiting("procurement_plans", { field: "status", operator: "eq", value: "PENDING" }),
    // Đợt kiểm kê chuyên viên Sở trình, chờ Lãnh đạo Sở duyệt.
    inventory_campaigns: useWaiting("inventory_campaigns", { field: "status", operator: "eq", value: "PENDING" }),
  };
}

export const AwaitingCountsContext = createContext<Record<string, number>>({});

export const useAwaitingCountsContext = () => useContext(AwaitingCountsContext);
