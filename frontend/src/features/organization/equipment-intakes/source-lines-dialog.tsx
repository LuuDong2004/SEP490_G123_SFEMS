import { useState } from "react";

import { TableEmpty } from "@/shared/components/data-table/table-empty";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { Input } from "@/shared/ui/input";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/shared/ui/table";
import { sourceUsage, type SourceLine, type SourcePick } from "./source-lines";

/* eslint-disable @typescript-eslint/no-explicit-any */

/** Tên hoá đơn cho đi: một hoá đơn thì gọi tên, nhiều thì nói chung. */
function giver(places: { key: string; label: string }[], docKey: string) {
  const list = places.filter((p) => p.key !== docKey);
  return list.length === 1 ? list[0].label.toLowerCase() : "các chứng từ khác";
}

const money = new Intl.NumberFormat("vi-VN");

/**
 * "Thêm từ kế hoạch" / "Thêm từ biên bản": chỉ thiết bị của phiếu nguồn, lấy vào MỘT hoá đơn. Phần chưa xếp hoá đơn nào
 * điền sẵn; muốn tách hoá đơn thì gõ số cần chuyển từ hoá đơn khác sang.
 */
export function SourceLinesDialog({ open, onOpenChange, sources, lines, docKey, target, noun, plan, labelOf, onPick }: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  sources: SourceLine[];
  lines: any[];
  /** Hoá đơn đang thêm vào. */
  docKey: string;
  /** "Hoá đơn 2" — null khi nguồn không có chứng từ. */
  target: string | null;
  noun: string | null;
  /** Phiếu nguồn là đề xuất trong kế hoạch (không thì biên bản kiểm kê). */
  plan: boolean;
  labelOf: (key: string) => string;
  onPick: (picks: SourcePick[]) => void;
}) {
  const [typed, setTyped] = useState<Record<number, number>>({});
  const rows = sources.map((source) => {
    const usage = sourceUsage(lines, source, docKey);
    const take = Math.min(typed[source.catalogId] ?? usage.unplaced, usage.max);
    const mine = lines.filter((l) => Number(l?.catalog?.id) === source.catalogId && Number(l?.receivedQuantity ?? 0) > 0);
    const places = [...new Set(mine.map((l) => String(l?.docKey ?? "")))].map((k) => ({
      key: k,
      label: labelOf(k),
      quantity: mine.filter((l) => l?.docKey === k).reduce((s, l) => s + Number(l?.receivedQuantity ?? 0), 0),
    }));
    return { source, usage, take, places, moving: Math.max(0, take - usage.unplaced) };
  });
  // Cột chỉ có nghĩa khi có phiếu ghi tăng khác của cùng phiếu nguồn.
  const hasOthers = sources.some((s) => s.others > 0);
  const columns = 4 + (hasOthers ? 1 : 0) + (noun ? 1 : 0);
  const chosen = rows.filter((r) => r.take > 0);
  const close = (o: boolean) => {
    if (!o) setTyped({});
    onOpenChange(o);
  };
  return (
    <Dialog open={open} onOpenChange={close}>
      <DialogContent size="formFit" className="sm:max-w-4xl">
        <DialogHeader>
          <DialogTitle>{plan ? "Thêm từ kế hoạch" : "Thêm từ biên bản kiểm kê"}{target ? ` vào ${target.toLowerCase()}` : ""}</DialogTitle>
          <DialogDescription className="sr-only">Chọn thiết bị của phiếu nguồn và số lượng lấy.</DialogDescription>
        </DialogHeader>
        <div className="min-h-0 overflow-auto rounded-md border">
          <Table>
            <TableHeader sticky>
              <TableRow>
                <TableHead>Thiết bị</TableHead>
                <TableHead className="text-end">{plan ? "Kế hoạch" : "Biên bản"}</TableHead>
                {hasOthers ? <TableHead className="text-end">Phiếu khác đã nhận</TableHead> : null}
                {noun ? <TableHead className="ps-8">Đã xếp vào</TableHead> : null}
                <TableHead className="text-end">Chưa xếp</TableHead>
                <TableHead className="w-52 ps-8">{target ? `Lấy vào ${target.toLowerCase()}` : "Lấy"}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {rows.length === 0 ? (
                <TableEmpty colSpan={columns} compact title="Không có thiết bị" description="Phiếu nguồn không còn thiết bị nào." />
              ) : rows.map(({ source, usage, take, places, moving }) => (
                <TableRow key={source.catalogId}>
                  <TableCell className="whitespace-normal">
                    <div className="font-medium">{source.name}</div>
                    <div className="text-muted-foreground text-xs">
                      <span className="font-mono">{source.catalogCode}</span>{source.unitName ? ` · ${source.unitName}` : ""}
                    </div>
                  </TableCell>
                  <TableCell className="text-end tabular-nums">{money.format(source.planned)}</TableCell>
                  {hasOthers ? <TableCell className="text-end tabular-nums">{money.format(source.others)}</TableCell> : null}
                  {noun ? (
                    <TableCell className="ps-8 whitespace-normal">
                      <div className="flex flex-wrap gap-1.5">
                        {places.map((p) => (
                          <Badge key={p.key} variant={p.key === docKey ? "info" : "neutral"} className="tabular-nums">
                            {p.label} · SL {money.format(p.quantity)}
                          </Badge>
                        ))}
                      </div>
                    </TableCell>
                  ) : null}
                  <TableCell className={usage.unplaced ? "text-warning-text text-end font-semibold tabular-nums" : "text-muted-foreground text-end tabular-nums"}>
                    {money.format(usage.unplaced)}
                  </TableCell>
                  <TableCell className="py-2 ps-8">
                    <Input inputMode="numeric" className="h-9 w-24 text-right tabular-nums" aria-label={`Số lượng lấy của ${source.name}`}
                      disabled={usage.max === 0}
                      value={String(take)}
                      onChange={(e) => {
                        const n = Math.min(Number(e.target.value.replace(/\D/g, "") || 0), usage.max);
                        setTyped((prev) => ({ ...prev, [source.catalogId]: n }));
                      }} />
                    {/* Nói rõ số gõ vào lấy từ đâu: phần chưa xếp, hay chuyển từ hoá đơn khác. */}
                    <div className="text-muted-foreground mt-1 text-xs whitespace-normal">
                      {moving > 0 ? <span className="text-info-text">Chuyển {money.format(moving)} từ {giver(places, docKey)}</span>
                        : usage.max === 0 ? "Đã xếp hết vào đây" : `Tối đa ${money.format(usage.max)}`}
                    </div>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </div>
        <DialogFooter>
          {/* Nút "Đóng" */}
          <Button type="button" variant="outline" onClick={() => close(false)}>Đóng</Button>
          {/* Nút "Thêm … thiết bị / Thêm" */}
          <Button type="button" disabled={!chosen.length}
            onClick={() => {
              onPick(chosen.map((r) => ({ source: r.source, quantity: r.take })));
              close(false);
            }}>
            {chosen.length ? `Thêm ${chosen.length} thiết bị` : "Thêm"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
