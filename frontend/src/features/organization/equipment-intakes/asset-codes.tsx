import { ChevronDown } from "lucide-react";
import { Link } from "react-router";

import { ASSET_STATUS_LABELS } from "@/domains/equipment/types";
import { ASSET_STATUS_VARIANTS } from "@/shared/lib/status-variants";
import { cn } from "@/shared/lib/utils";
import { Badge } from "@/shared/ui/badge";
import type { IntakeAsset } from "./use-intake-assets";

/** Tách mã `TT.TR.MH.LT.ST.NC` thành phần đầu chung, số thứ tự và đuôi năm. */
function splitCode(code: string): { head: string; seq: number; seqText: string; tail: string } | null {
  const m = /^(.*\.)(\d{2,3})(\.\d{2})$/.exec(code);
  return m ? { head: m[1], seq: Number(m[2]), seqText: m[2], tail: m[3] } : null;
}

/** Dãy mã viết gọn "79.T6.00.TB.003.26 → 042.26" khi các mã liền nhau, cùng phần đầu và cùng năm. Không thì null. */
function codeRange(assets: IntakeAsset[]): string | null {
  if (assets.length < 2) return null;
  const parts = assets.map((a) => splitCode(a.code));
  if (parts.some((p) => p == null)) return null;
  const first = parts[0]!;
  const consecutive = parts.every((p, i) => p!.head === first.head && p!.tail === first.tail && p!.seq === first.seq + i);
  if (!consecutive) return null;
  const last = parts[parts.length - 1]!;
  return `${assets[0].code} → ${last.seqText}${last.tail}`;
}

function CodeLink({ asset }: { asset: IntakeAsset }) {
  return (
    <Link
      to={`/equipment/show/${asset.id}`}
      onClick={(e) => e.stopPropagation()}
      className="text-primary font-mono text-[0.78125rem] hover:underline"
      title="Mở hồ sơ thiết bị"
    >
      {asset.code}
    </Link>
  );
}

/**
 * Ô "Mã thiết bị" của một dòng phiếu đã ghi tăng: số thiết bị và nút mở danh sách mã.
 * Danh sách vẽ ở `AssetCodeList`, thành hàng riêng dưới dòng.
 */
export function AssetCodesCell({ assets, loading, open, onToggle }: {
  assets: IntakeAsset[] | undefined;
  loading: boolean;
  open: boolean;
  onToggle: () => void;
}) {
  if (loading) return <span className="text-muted-foreground text-xs">Đang tải…</span>;
  if (!assets || assets.length === 0) return <span className="text-muted-foreground">Chưa có thiết bị</span>;
  // Mã, serial, vị trí, tình trạng nằm trong danh sách mở ra.
  return (
    <button
      type="button"
      onClick={(e) => { e.stopPropagation(); onToggle(); }}
      onKeyDown={(e) => e.stopPropagation()}
      aria-expanded={open}
      title={codeRange(assets) ?? undefined}
      className="text-primary inline-flex w-fit items-center gap-0.5 text-sm font-medium hover:underline"
    >
      {assets.length} thiết bị
      <ChevronDown className={cn("size-3.5 transition-transform", open && "rotate-180")} />
    </button>
  );
}

/**
 * Danh sách thiết bị đã ghi tăng của một dòng: mã (bấm mở hồ sơ), số serial, vị trí, tình trạng. Cao tối đa 10 hàng
 * rồi cuộn.
 */
export function AssetCodeList({ assets, grid, unit, unitPrice, lineNo, quantityEach = 1, className }: {
  assets: IntakeAsset[];
  /** Số lượng của mỗi bản ghi: thiết bị từng cái là 1, lô vật tư là số lượng của cả lô. */
  quantityEach?: number;
  /** Số dòng phiếu, để đánh số thiết bị "1.1", "1.2". */
  lineNo?: number | null;
  /** Lưới cột của bảng dòng phiếu để các cột thẳng hàng với dòng trên. Không có thì dùng lưới riêng và có khung. */
  grid?: string;
  unit?: string | null;
  unitPrice?: number | null;
  className?: string;
}) {
  const money = new Intl.NumberFormat("vi-VN");
  const inTable = !!grid;
  grid ??= "grid grid-cols-[1.75rem_minmax(9rem,12rem)_8rem_minmax(6rem,1fr)_4.5rem_4rem_6.5rem_7rem_0] items-center gap-x-3 [&>*]:min-w-0";
  // Các cột xếp trùng với bảng dòng phiếu. Kéo ra sát mép dòng (-mx-3) để cột trùng khớp.
  return (
    // Nền và vạch bên trái cho biết đây là thiết bị của dòng trên.
    <div className={cn(inTable ? "bg-info-subtle col-span-full -mx-3 mt-3 -mb-3 border-t border-l-[3px] border-l-primary" : "bg-info-subtle overflow-hidden rounded-md border", className)}
      // Chỉ chặn cú bấm nổi lên dòng phiếu (bấm dòng là mở, thu).
      role="presentation" onClick={(e) => e.stopPropagation()}>
      <div className={cn(grid, "text-table-head-text py-1.5 text-[0.6875rem] font-semibold uppercase tracking-wide", inTable ? "ps-[calc(0.75rem-3px)] pe-3" : "px-3")}>
        <span className="text-center">#</span><span>Mã thiết bị</span><span>Số serial</span><span>Vị trí</span>
        <span className="text-right">Số lượng</span><span>ĐVT</span><span className="text-right">Đơn giá</span>
        <span className="text-right">Tình trạng</span><span />
      </div>
      <div className="max-h-[23rem] overflow-y-auto">
        {assets.map((a, i) => (
          <div key={a.id} className={cn(grid, "border-t border-white/70 py-1.5 text-sm dark:border-white/5", inTable ? "ps-[calc(0.75rem-3px)] pe-3" : "px-3")}>
            <span className="text-muted-foreground text-center text-xs tabular-nums">{lineNo != null ? `${lineNo}.${i + 1}` : i + 1}</span>
            <CodeLink asset={a} />
            {a.serialNumber ? <span className="truncate font-mono text-xs">{a.serialNumber}</span> : <span className="text-muted-foreground text-xs">Không có</span>}
            <span className="truncate">{a.room ?? "Kho"}</span>
            <span className="text-right tabular-nums">{money.format(quantityEach)}</span>
            <span className="text-muted-foreground truncate">{unit ?? ""}</span>
            <span className="text-right tabular-nums">{unitPrice != null ? money.format(unitPrice) : ""}</span>
            <span className="flex justify-end">{a.status ? <Badge variant={ASSET_STATUS_VARIANTS[a.status] ?? "secondary"}>{ASSET_STATUS_LABELS[a.status] ?? a.status}</Badge> : null}</span>
            <span />
          </div>
        ))}
      </div>
    </div>
  );
}
