import { useCan, useList } from "@refinedev/core";
import { useQueries } from "@tanstack/react-query";
import { Megaphone } from "lucide-react";
import { Link } from "react-router";

import { kyInstance } from "@/shared/api/data";
import { getPinnedCampusId } from "@/shared/api/session";
import { VoucherStatusBadge } from "@/shared/components/voucher/voucher-status";
import { formatPlainDate } from "@/shared/lib/format";
import { cn } from "@/shared/lib/utils";
import { usePerspective } from "@/shared/hooks/use-perspective";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import type { CampaignProgress, InventoryCampaign } from "@/domains/inventory/types";
import type { VoucherStatus } from "@/domains/voucher/types";

/**
 * Các đợt kiểm kê của cấp trên đang mở, hiện trên danh sách phiếu kiểm kê của trường.
 * Tình trạng đọc từ `/inventory_campaigns/{id}/progress`, backend chỉ trả các trường người xem thấy:
 * tài khoản một trường nhận một dòng, tài khoản thấy nhiều trường nhận số tổng.
 */
export function CampaignStrip() {
  const { perspective } = usePerspective();
  // Phiếu theo đợt gồm mọi cơ sở của trường nên tài khoản chỉ quản lý một cơ sở không lập được, backend cũng từ chối.
  const pinned = getPinnedCampusId() != null;
  // Chỉ cán bộ thiết bị lập phiếu kiểm kê, lãnh đạo trường xem và duyệt.
  const canCreate = useCan({ resource: "inventory_sessions", action: "create" }).data?.can ?? false;
  const { result } = useList<InventoryCampaign>({
    resource: "inventory_campaigns",
    pagination: { currentPage: 1, pageSize: 20 },
    sorters: [{ field: "deadline", order: "asc" }],
    // Chỉ lấy đợt đã duyệt và lọc ở backend. Lọc ở trình duyệt sẽ mất đợt mới khi có nhiều đợt cũ.
    filters: [{ field: "status", operator: "eq", value: "APPROVED" }],
  });
  const open = (result?.data ?? []).filter((c) => c.status === "APPROVED");
  const progress = useQueries({
    queries: open.map((c) => ({
      queryKey: ["inventory_campaigns", c.id, "progress"],
      queryFn: ({ signal }) => kyInstance.get(`inventory_campaigns/${c.id}/progress`, { signal }).json<CampaignProgress>(),
      // Hoàn tất phiếu rồi quay lại danh sách thì phải lấy tiến độ mới, kể cả khi cache còn hạn.
      refetchOnMount: "always" as const,
    })),
  });
  // Trường đã hoàn tất phiếu thì ẩn đợt. Chờ tiến độ tải xong để không hiện lại đợt đã hoàn tất từ cache cũ.
  const visible = open.flatMap((campaign, index) => {
    const state = progress[index];
    if (perspective === "school" && state?.isFetching) return [];
    const rows = state?.data?.schools;
    const own = perspective === "school" && rows?.length === 1 ? rows[0] : undefined;
    return own?.status === "COMPLETED" ? [] : [{ campaign, state }];
  });
  if (visible.length === 0) return null;

  return (
    <section aria-label="Đợt kiểm kê cấp trên đang mở" className="bg-card mb-3 rounded-lg border">
      <h3 className="text-overline text-muted-foreground border-b px-4 py-2">Đợt kiểm kê cấp trên đang mở</h3>
      <ul className="divide-y">
        {visible.map(({ campaign: c, state }) => {
          const p = state?.data;
          const rows = p && "schools" in p ? p.schools : undefined;
          const own = perspective === "school" && rows?.length === 1 ? rows[0] : undefined;
          return (
            <li key={c.id} className="flex flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2.5">
              <Megaphone className="text-primary size-4 shrink-0" aria-hidden />
              <div className="min-w-0 flex-1">
                <div className="truncate text-sm font-medium">{c.title}</div>
                <div className="text-muted-foreground text-xs">
                  {c.managingBody.name}{c.documentNo ? ` · CV số ${c.documentNo}` : ""} · hiệu lực {formatPlainDate(c.cutoffDate)} ·{" "}
                  <span className={cn(c.overdue && "text-destructive font-medium")}>
                    kết thúc {formatPlainDate(c.deadline)}
                    {c.overdue ? " (đã quá hạn)" : ""}
                  </span>
                </div>
              </div>
              {own ? (
                own.sessionId && !own.canOpen ? (
                  // Lãnh đạo trường không xem phiếu nháp của cán bộ thiết bị, chỉ thấy tình trạng.
                  <>
                    <Badge variant="info">{own.status === "DRAFT" ? "Đang kiểm kê" : "Đã lập phiếu"}</Badge>
                    <span className="text-muted-foreground text-xs">
                      {own.status === "DRAFT" ? "Cán bộ thiết bị trình duyệt thì xem được phiếu" : "Tài khoản này không xem được phiếu của cả trường"}
                    </span>
                  </>
                ) : own.sessionId ? (
                  <>
                    <VoucherStatusBadge status={own.status as VoucherStatus} short />
                    <Button asChild type="button" variant="outline" size="sm">
                      <Link to={`/inventory-sessions/show/${own.sessionId}`}>Mở phiếu của trường</Link>
                    </Button>
                  </>
                ) : (
                  <>
                    <Badge variant="warning">Chưa lập phiếu</Badge>
                    {!canCreate ? (
                      <span className="text-muted-foreground text-xs">Cán bộ thiết bị lập phiếu cho đợt này</span>
                    ) : pinned ? (
                      <span className="text-muted-foreground text-xs">Tài khoản quản lý cả trường lập phiếu cho đợt này</span>
                    ) : (
                      <Button asChild type="button" size="sm">
                        <Link to={`/inventory-sessions/create?campaign=${c.id}`}>Lập phiếu cho đợt này</Link>
                      </Button>
                    )}
                  </>
                )
              ) : rows ? (
                <>
                  <span className="text-muted-foreground text-xs tabular-nums">
                    {p?.completed ?? 0}/{p?.total ?? 0} trường đã có biên bản được duyệt
                  </span>
                  <Button asChild type="button" variant="outline" size="sm">
                    <Link to={`/inventory-campaigns/show/${c.id}`}>Xem tiến độ</Link>
                  </Button>
                </>
              ) : null}
            </li>
          );
        })}
      </ul>
    </section>
  );
}
