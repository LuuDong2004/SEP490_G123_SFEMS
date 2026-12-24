import { useQuery } from "@tanstack/react-query";
import { TriangleAlert } from "lucide-react";
import { Fragment, useMemo } from "react";
import { Link } from "react-router";

import { kyInstance } from "@/shared/api/data";
import { cn } from "@/shared/lib/utils";
import type { ProposalOverlap } from "@/domains/procurement/types";
import { voucherStatusText } from "@/domains/voucher/types";

/** Theo thiết bị: các đề xuất còn hiệu lực khác của trường đang xin nó. Chỉ để cảnh báo, không chặn. */
export type OverlapIndex = Map<number, ProposalOverlap[]>;

export function useProposalOverlaps(schoolId: number | null | undefined, excludeId?: number, enabled = true) {
  const { data } = useQuery({
    queryKey: ["purchase_proposals", "overlaps", schoolId ?? null, excludeId ?? null],
    enabled,
    queryFn: () => {
      const searchParams: Record<string, string> = {};
      if (schoolId != null) searchParams.schoolId = String(schoolId);
      if (excludeId != null) searchParams.excludeId = String(excludeId);
      return kyInstance.get("purchase_proposals/overlaps", { searchParams }).json<ProposalOverlap[]>();
    },
  });
  return useMemo(() => {
    const index: OverlapIndex = new Map();
    for (const o of data ?? []) {
      const list = index.get(o.catalogId) ?? [];
      list.push(o);
      index.set(o.catalogId, list);
    }
    return index;
  }, [data]);
}

/** Tổng số lượng các đề xuất khác đang xin cho một thiết bị. */
export const overlapQuantity = (list: ProposalOverlap[] | undefined) => (list ?? []).reduce((s, o) => s + o.quantity, 0);

export const overlapName = (o: ProposalOverlap) => o.code ?? `phiếu nháp #${o.proposalId}`;

/** Một phiếu trong câu cảnh báo, ví dụ "MS-2026-00003 (1 Bộ, chờ lãnh đạo trường duyệt)". */
function OverlapLink({ o, newTab }: { o: ProposalOverlap; newTab?: boolean }) {
  const state = voucherStatusText(o.status, o.approvalStep, o.returned).toLowerCase();
  return (
    <>
      <Link to={`/purchase-proposals/show/${o.proposalId}`} target={newTab ? "_blank" : undefined}
        rel={newTab ? "noreferrer" : undefined} className="font-medium underline-offset-2 hover:underline"
        onClick={(e) => e.stopPropagation()}>
        {overlapName(o)}
      </Link>
      <span> ({o.quantity}{o.unitName ? ` ${o.unitName}` : ""}, {state})</span>
    </>
  );
}

/**
 * Dòng cảnh báo dưới một thiết bị, ví dụ "Đã có trong MS-2026-00003 (1 Bộ, chờ duyệt)".
 * `newTab`: mở tab mới để không mất phiếu đang lập. `duplicateOf`: thiết bị đã có ở dòng khác của chính phiếu này.
 */
export function OverlapNote({ list, duplicateOf, newTab, className }: {
  list: ProposalOverlap[] | undefined;
  duplicateOf?: number;
  newTab?: boolean;
  className?: string;
}) {
  if (!list?.length && duplicateOf == null) return null;
  return (
    <div className={cn("text-warning-text flex items-start gap-1.5 text-xs", className)}>
      <TriangleAlert className="mt-px size-3.5 shrink-0" />
      <span>
        {duplicateOf != null ? <span>Trùng với dòng {duplicateOf} của phiếu này. </span> : null}
        {list?.length ? (
          <>
            Đã có trong{" "}
            {list.map((o, i) => (
              <Fragment key={`${o.proposalId}`}>
                {i > 0 ? ", " : null}
                <OverlapLink o={o} newTab={newTab} />
              </Fragment>
            ))}
          </>
        ) : null}
      </span>
    </div>
  );
}

/** Thẻ nhắc ở bên phải form: "2 thiết bị đã có trong đề xuất khác". Vẫn trình được. */
export function OverlapSummary({ count }: { count: number }) {
  if (!count) return null;
  return (
    <div className="text-warning-text mt-2 flex items-start gap-2 text-sm">
      <TriangleAlert className="mt-0.5 size-4 shrink-0" />
      <span>
        {count} thiết bị đã có trong đề xuất khác. Xem lại để không xin trùng — vẫn trình được nếu cần xin thêm.
      </span>
    </div>
  );
}
