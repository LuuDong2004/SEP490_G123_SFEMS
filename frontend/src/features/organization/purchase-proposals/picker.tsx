import { useState } from "react";

import { CatalogPickerDialog } from "@/features/organization/equipment-intakes/catalog-picker";
import type { PickedCatalog } from "@/domains/equipment-catalog/types";
import { ConfirmContent } from "@/shared/components/confirm/confirm-content";
import { Segmented } from "@/shared/components/segmented";
import { AlertDialog } from "@/shared/ui/alert-dialog";
import { Button } from "@/shared/ui/button";
import type { NormRow, SchoolAdequacy } from "@/domains/procurement/types";

import { TriangleAlert } from "lucide-react";

import { AdequacyTable } from "./adequacy-table";
import { overlapName, overlapQuantity, type OverlapIndex } from "./overlap";

/** Một thiết bị được chọn để thêm thành dòng đề xuất. */
export type PickedForProposal = { catalogId: number; label: string; quantity: number };

type Tab = "norm" | "catalog";

/** Số lượng gợi ý: phần còn thiếu trừ phần đã xin ở phiếu khác. Đã xin đủ hoặc chưa tính được số thiếu thì là 1. */
function suggestedQuantity(row: NormRow, overlaps: OverlapIndex) {
  const proposed = Math.max(row.proposed, overlapQuantity(overlaps.get(row.catalogId!)));
  return Math.max((row.shortage ?? 0) - proposed, 1);
}

/** Phần đã xin ở phiếu khác đã đủ bù phần thiếu. */
function alreadyCovered(row: NormRow, overlaps: OverlapIndex) {
  const proposed = Math.max(row.proposed, overlapQuantity(overlaps.get(row.catalogId!)));
  return proposed > 0 && proposed >= (row.shortage ?? 0);
}

/**
 * Hộp "Chọn thiết bị cần mua". Tab "Theo định mức" lọc sẵn "Còn thiếu", tab "Toàn bộ danh mục" để mua thiết bị
 * ngoài định mức.
 */
export function ProposalPickerDialog({ open, onOpenChange, schoolId, adequacy, overlaps, exclude, onPick }: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  schoolId: number | null;
  adequacy: SchoolAdequacy | undefined;
  overlaps: OverlapIndex;
  /** Thiết bị đã có dòng trên phiếu, vẫn hiện nhưng không tích được. */
  exclude: Set<number>;
  onPick: (rows: PickedForProposal[]) => void;
}) {
  const [tab, setTab] = useState<Tab>("norm");
  const [selected, setSelected] = useState<Map<number, NormRow>>(new Map());
  // Đã tích mà đóng hộp thì hỏi lại.
  const [askDiscard, setAskDiscard] = useState(false);

  const close = (o: boolean) => {
    if (!o) {
      setSelected(new Map());
      setTab("norm");
    }
    onOpenChange(o);
  };
  const requestClose = (o: boolean) => {
    if (!o && tab === "norm" && selected.size > 0) {
      setAskDiscard(true);
      return;
    }
    close(o);
  };

  const toggle = (row: NormRow) =>
    setSelected((prev) => {
      const next = new Map(prev);
      if (next.has(row.catalogId!)) next.delete(row.catalogId!);
      else next.set(row.catalogId!, row);
      return next;
    });

  const confirmNorm = () => {
    onPick([...selected.values()].map((r) => ({
      catalogId: r.catalogId!,
      label: `${r.catalogCode} · ${r.normName}`,
      quantity: suggestedQuantity(r, overlaps),
    })));
    close(false);
  };

  const tabs = (
    <Segmented label="Nguồn thiết bị" value={tab} onChange={setTab}
      options={[{ value: "norm" as const, label: "Theo định mức", hint: "Thiết bị trường còn thiếu so với định mức" },
        { value: "catalog" as const, label: "Toàn bộ danh mục", hint: "Chọn bất kỳ thiết bị nào trong danh mục" }]} />
  );

  // Thiết bị đã đề xuất đủ vẫn thêm được nhưng với số lượng 1, nên báo ngay khi tích và ghi rõ đã xin ở phiếu nào.
  const covered = [...selected.values()].filter((r) => alreadyCovered(r, overlaps));
  const coveredCodes = [...new Set(covered.flatMap((r) => (overlaps.get(r.catalogId!) ?? []).map(overlapName)))];

  const normBody = (
    <>
      {/* Chỉ bảng cuộn bên trong, hàng nút luôn ở đáy hộp. */}
      <div className="min-h-0 flex-1 overflow-y-auto pe-1">
        <AdequacyTable
          data={adequacy}
          collapsed
          select={{
            selected: new Set(selected.keys()),
            onToggle: toggle,
            disabled: (r) => (exclude.has(r.catalogId!) ? "Phiếu đã có dòng cho thiết bị này" : null),
          }}
        />
      </div>
      <div className="flex shrink-0 flex-wrap items-center gap-3 border-t pt-4">
        {covered.length ? (
          <p className="text-warning-text flex w-full items-start gap-2 text-sm">
            <TriangleAlert className="mt-0.5 size-4 shrink-0" />
            <span>
              {covered.length} thiết bị đã xin đủ ở phiếu khác
              {coveredCodes.length ? ` (${coveredCodes.slice(0, 3).join(", ")}${coveredCodes.length > 3 ? "…" : ""})` : ""}
              {" "}— sẽ thêm số lượng 1, sửa lại được trên phiếu.
            </span>
          </p>
        ) : null}
        <p className="text-muted-foreground text-xs">
          Số lượng tự điền phần còn thiếu, đã trừ số đã đề xuất ở phiếu khác. Sửa lại được ở từng dòng.
        </p>
        <div className="ms-auto flex items-center gap-3">
          <span className="text-muted-foreground text-sm">
            Đã chọn <span className="text-foreground font-semibold tabular-nums">{selected.size}</span>
          </span>
          <Button type="button" variant="outline" onClick={() => requestClose(false)}>Huỷ</Button>
          <Button type="button" className="min-w-28" disabled={selected.size === 0} onClick={confirmNorm}>
            Thêm {selected.size > 0 ? selected.size : ""} thiết bị
          </Button>
        </div>
      </div>
    </>
  );

  return (
    <>
    <CatalogPickerDialog
      open={open}
      onOpenChange={requestClose}
      size="wide"
      schoolId={schoolId}
      exclude={exclude}
      title="Chọn thiết bị cần mua"
      description="Chọn thiết bị theo định mức còn thiếu hoặc từ toàn bộ danh mục để thêm vào đề xuất mua sắm."
      header={tabs}
      body={tab === "norm" ? normBody : undefined}
      onPick={(rows: PickedCatalog[]) => {
        onPick(rows.map((c) => ({ catalogId: c.id, label: `${c.code} · ${c.name}`, quantity: 1 })));
        close(false);
      }}
    />
    <AlertDialog open={askDiscard} onOpenChange={setAskDiscard}>
      <ConfirmContent
        tone="warning"
        title={`Bỏ ${selected.size} thiết bị đã chọn?`}
        description="Các thiết bị vừa tích chưa được thêm vào đề xuất."
        cancelLabel="Ở lại"
        confirmLabel="Bỏ chọn"
        destructive
        onConfirm={() => { setAskDiscard(false); close(false); }}
      />
    </AlertDialog>
    </>
  );
}
