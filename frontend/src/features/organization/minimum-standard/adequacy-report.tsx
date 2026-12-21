import { BookOpen, Boxes, GraduationCap, ListChecks } from "lucide-react";
import { useCallback, useMemo, useState, type ReactNode } from "react";

import { DetailTable, type DetailColumn, type DetailFilter } from "@/shared/components/data-table/detail-table";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import type { NormRow } from "@/domains/procurement/types";

import { STATUS_FILTERS, statusesOf, type AdequacyView, type StatusFilter } from "../purchase-proposals/adequacy-table";

const num = new Intl.NumberFormat("vi-VN", { useGrouping: false });

const COLUMNS: DetailColumn[] = [
  { key: "code", label: "Mã DM thiết bị" },
  { key: "name", label: "Thiết bị" },
  { key: "subject", label: "Môn" },
  { key: "required", label: "Phải có", numeric: true },
  { key: "current", label: "Đang có", numeric: true },
  { key: "shortage", label: "Thiếu", numeric: true },
  { key: "surplus", label: "Thừa", numeric: true },
];

/** Tên báo cáo theo tình trạng đang lọc. */
export function reportTitle(status: StatusFilter): string {
  if (status === "short") return "Danh sách thiết bị còn thiếu";
  if (status === "surplus") return "Danh sách thiết bị vượt định mức";
  return "Đối chiếu danh mục thiết bị tối thiểu";
}

/** Màu của bốn con số, cùng bộ với thẻ "Chuẩn tối thiểu" trên hồ sơ thiết bị. */
const TONE = {
  required: { chip: "bg-gold-subtle text-gold-text", text: "text-gold-text" },
  current: { chip: "bg-info-subtle text-info-text", text: "text-info-text" },
  shortage: { chip: "bg-destructive-subtle text-destructive-text", text: "text-destructive-text" },
  surplus: { chip: "bg-success-subtle text-success-text", text: "text-success-text" },
} as const;

const text = (r: NormRow, c: DetailColumn): string => {
  switch (c.key) {
    case "code": return r.catalogCode ?? r.normCode;
    case "name": return r.normName;
    case "subject": return r.subjectName ?? "Chưa gắn môn";
    case "required": return r.optional ? "Tự chọn" : r.required == null ? "Không ghi số" : num.format(r.required);
    case "current": return num.format(r.current);
    // Số 0 vẫn hiện. Trống (dòng tự chọn hoặc chưa tính được) thì ghi "Không tính".
    case "shortage": return r.shortage == null ? "Không tính" : num.format(r.shortage);
    case "surplus": return r.surplus == null ? "Không tính" : num.format(r.surplus);
    default: return "";
  }
};

const cell = (r: NormRow, c: DetailColumn): ReactNode => {
  const v = text(r, c);
  if (c.key === "required" || c.key === "current") {
    return <span className={cn("font-semibold tabular-nums", c.key === "required" && (r.required == null || r.optional) ? "text-muted-foreground font-normal" : TONE[c.key].text)}>{v}</span>;
  }
  if (c.key === "shortage" || c.key === "surplus") {
    // Chỉ số khác 0 mới tô màu.
    return r[c.key] ? (
      <span className={cn("inline-block rounded-full px-2 py-0.5 text-xs font-semibold tabular-nums", TONE[c.key].chip)}>
        {v}
      </span>
    ) : <span className="text-muted-foreground tabular-nums">{v}</span>;
  }
  return v;
};

/** Tách khối của một dòng: "6,7" thành ["6", "7"]. */
const gradesOf = (r: NormRow) => (r.gradeLevels ?? "").split(",").map((g) => g.trim()).filter(Boolean);

/**
 * Hộp "Xem báo cáo" của chuẩn tối thiểu một trường: lọc theo tình trạng, môn, loại thiết bị, khối lớp, kèm số loại
 * thiết bị của cả trường.
 * Mở ra theo bộ lọc đang chọn ngoài màn (`initial`). Lọc lại trong hộp thì tiêu đề và bản in đổi theo
 * (`onViewChange`).
 */
export function AdequacyReportDialog({ open, onOpenChange, rows, initial, counts, onViewChange, actions }: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  /** Mọi dòng đối chiếu của trường. */
  rows: NormRow[];
  /** Bộ lọc ngoài màn lúc bấm "Xem báo cáo". */
  initial: AdequacyView;
  /** Số loại thiết bị của cả trường, cùng số với màn Chuẩn tối thiểu. */
  counts: { norms: number; met: number; shortItems: number; surplusItems: number };
  /** Báo các dòng và bộ lọc đang xem trong hộp để dựng bản in. */
  onViewChange: (view: AdequacyView) => void;
  actions?: ReactNode;
}) {
  const [status, setStatus] = useState<StatusFilter>(initial.status);
  const totals: { key: keyof typeof TONE; label: string; value: number; unit: string }[] = [
    { key: "required", label: "Phải có", value: counts.norms, unit: "loại thiết bị" },
    { key: "current", label: "Đã đủ", value: counts.met, unit: "loại" },
    { key: "shortage", label: "Còn thiếu", value: counts.shortItems, unit: "loại" },
    { key: "surplus", label: "Thừa", value: counts.surplusItems, unit: "loại" },
  ];

  // Giữ cùng một mảng giữa các lần vẽ vì DetailTable phụ thuộc vào nó. Giá trị chọn sẵn chỉ dùng lúc mở hộp.
  const filters = useMemo<DetailFilter<NormRow>[]>(() => {
    // Dòng không ghi khối là dùng cho mọi lớp của cấp nên khớp mọi khối.
    const allGrades = [...new Set(rows.flatMap(gradesOf))].sort((a, b) => a.localeCompare(b, "vi", { numeric: true }));
    return [
      { key: "status", label: "tình trạng", icon: ListChecks, values: statusesOf, options: STATUS_FILTERS.map((f) => ({ key: f.value, label: f.label })),
        initial: initial.status === "all" ? null : initial.status },
      { key: "grade", label: "khối lớp", icon: GraduationCap, values: (r) => (r.gradeLevels ? gradesOf(r) : allGrades),
        options: allGrades.map((g) => ({ key: g, label: `Lớp ${g}` })) },
      { key: "subject", label: "môn", icon: BookOpen, values: (r) => [r.subjectName ?? "Chưa gắn môn"], initial: initial.subject ?? null },
      { key: "type", label: "loại thiết bị", icon: Boxes, values: (r) => (r.typeName ? [r.typeName] : []) },
    ];
  }, [rows, initial]);

  const report = useCallback((shown: NormRow[], picked: Record<string, string | null>) => {
    const next = (picked.status ?? "all") as StatusFilter;
    setStatus(next);
    const parts = [
      STATUS_FILTERS.find((f) => f.value === next)?.label ?? "Tất cả",
      picked.subject, picked.type, picked.grade ? `Lớp ${picked.grade}` : null,
    ].filter(Boolean);
    onViewChange({ rows: shown, filterLabel: parts.join(" · "), status: next, subject: picked.subject ?? undefined });
  }, [onViewChange]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent size="wide" className="gap-4">
        <DialogHeader>
          <DialogTitle>{reportTitle(status)}</DialogTitle>
          <DialogDescription className="sr-only">Danh sách đối chiếu thiết bị tối thiểu theo bộ lọc đang chọn</DialogDescription>
        </DialogHeader>
        <DetailTable columns={COLUMNS} rows={rows} text={text} cell={cell} filters={filters} initialSearch={initial.term}
          onView={report} searchPlaceholder="Tìm thiết bị, mã DM thiết bị…"
          toolbarEnd={
            <dl className="flex flex-wrap items-baseline gap-x-4 gap-y-1 text-sm">
              {totals.map((t) => (
                <div key={t.key} className="flex items-baseline gap-1.5">
                  <dt className="text-muted-foreground">{t.label}:</dt>
                  <dd><span className={cn("font-semibold tabular-nums", TONE[t.key].text)}>{num.format(t.value)}</span> {t.unit}</dd>
                </div>
              ))}
            </dl>
          } />
        <DialogFooter>
          <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>Đóng</Button>
          {actions}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
