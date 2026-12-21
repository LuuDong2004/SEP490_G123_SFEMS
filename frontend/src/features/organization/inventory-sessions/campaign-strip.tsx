import { useCan, useList } from "@refinedev/core";
import { useQueries } from "@tanstack/react-query";
import { Megaphone } from "lucide-react";
import { useEffect, useState } from "react";
import { Link } from "react-router";

import { kyInstance } from "@/shared/api/data";
import { getPinnedCampusId } from "@/shared/api/session";
import { VoucherStatusBadge } from "@/shared/components/voucher/voucher-status";
import { formatPlainDate } from "@/shared/lib/format";
import { cn } from "@/shared/lib/utils";
import { usePerspective } from "@/shared/hooks/use-perspective";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import type { CampaignProgress, InventoryCampaign } from "@/domains/inventory/types";
import type { VoucherStatus } from "@/domains/voucher/types";

/**
 * Các đợt kiểm kê của cấp trên đang mở, là nút cạnh nút Lập phiếu, bấm ra hộp danh sách đợt.
 * Trường còn đợt chưa lập phiếu thì hộp tự mở một lần mỗi phiên.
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
  const [show, setShow] = useState(false);
  // Đợt trường chưa lập phiếu: tự mở hộp một lần mỗi phiên cho mỗi tập đợt như vậy.
  const pending = perspective === "school"
    ? visible.filter(({ state }) => {
      const rows = state?.data?.schools;
      return rows?.length === 1 && !rows[0].sessionId;
    }).map(({ campaign }) => campaign.id).sort().join(",")
    : "";
  useEffect(() => {
    if (!pending) return;
    const key = `inventory.campaign-notice.${pending}`;
    try {
      if (window.sessionStorage.getItem(key)) return;
      window.sessionStorage.setItem(key, "1");
    } catch {
      // bộ nhớ bị chặn: vẫn báo, chỉ không nhớ đã báo
    }
    setShow(true);
  }, [pending]);
  if (visible.length === 0) return null;

  return (
    <>
      {/* Nút "Đợt kiểm kê đang mở" */}
      <Button type="button" variant="outline" onClick={() => setShow(true)}>
        <Megaphone />
        Đợt kiểm kê đang mở
        <Badge variant={pending ? "warning" : "info"}>{visible.length}</Badge>
      </Button>
      <Dialog open={show} onOpenChange={setShow}>
        <DialogContent size="picker" className="h-auto max-h-[92dvh]">
          <DialogHeader>
            <DialogTitle>Đợt kiểm kê cấp trên đang mở</DialogTitle>
            <DialogDescription>Cơ quan quản lý yêu cầu kiểm kê. Trường lập phiếu cho từng đợt trước hạn kết thúc.</DialogDescription>
          </DialogHeader>
          <ul className="min-h-0 divide-y overflow-auto rounded-lg border">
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
        </DialogContent>
      </Dialog>
    </>
  );
}
