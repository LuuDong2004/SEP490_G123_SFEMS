import { useCan, useList } from "@refinedev/core";

/** Một thiết bị sinh ra từ phiếu ghi tăng, đủ để hiện mã và mở hồ sơ. */
export type IntakeAsset = { id: number; code: string; serialNumber?: string | null; room?: string | null; status?: string | null };

/**
 * Thiết bị đã ghi tăng của một phiếu, gom theo dòng phiếu (`intakeDocument.lineId`), sắp theo mã.
 * Chỉ gọi khi phiếu đã ghi tăng và người xem đọc được thiết bị.
 */
export function useIntakeAssets(intakeId: number | undefined, completed: boolean) {
  const canRead = useCan({ resource: "equipment", action: "list" }).data?.can ?? false;
  const { result, query } = useList<{ id: number; code: string; serialNumber?: string | null; room?: { name?: string } | null; status?: string | null; intakeDocument?: { lineId?: number | null } | null }>({
    resource: "equipment",
    filters: [{ field: "intake.id", operator: "eq", value: intakeId }],
    sorters: [{ field: "code", order: "asc" }],
    // 1.000 là số dòng tối đa backend cho một trang.
    pagination: { currentPage: 1, pageSize: 1000 },
    queryOptions: { enabled: completed && canRead && intakeId != null },
  });
  const byLine = new Map<number, IntakeAsset[]>();
  for (const item of result?.data ?? []) {
    const lineId = item.intakeDocument?.lineId;
    if (lineId == null) continue;
    const list = byLine.get(lineId) ?? [];
    list.push({ id: item.id, code: item.code, serialNumber: item.serialNumber ?? null, room: item.room?.name ?? null, status: item.status ?? null });
    byLine.set(lineId, list);
  }
  return { byLine, loading: completed && canRead && query.isLoading, canRead };
}
