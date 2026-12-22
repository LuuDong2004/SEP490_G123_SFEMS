import { useCustom, useList } from "@refinedev/core";
import { ArrowRightLeft, Check, ChevronDown, Copy, ChevronLeft, ChevronRight, CircleAlert, PackageSearch, Plus, Trash2 } from "lucide-react";
import { Fragment, useEffect, useRef, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { useFieldArray, useFormContext, useWatch, type Control } from "react-hook-form";

import { Link } from "react-router";

import { CatalogPickerDialog } from "./catalog-picker";
import type { PickedCatalog } from "@/domains/equipment-catalog/types";
import { kyInstance } from "@/shared/api/data";
import { getAuthorities } from "@/shared/api/session";
import { API_URL } from "@/shared/api/constants";
import { TableEmpty } from "@/shared/components/data-table/table-empty";
import { HelpHint } from "@/shared/components/form/help-hint";
import { MoneyInput } from "@/shared/components/form/money-input";
import { customResult } from "@/shared/hooks/use-custom-result";
import { useOriginRules } from "@/shared/hooks/use-origin-rules";
import { useVoucherForm } from "@/shared/hooks/use-voucher-form";
import { maxLengthOf, mergeRules, numberError, numberMax, numberRules, textError, textRules } from "@/shared/lib/field-rules";
import { cn } from "@/shared/lib/utils";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { FormControl, FormField, FormItem, FormLabel, FormMessage } from "@/shared/ui/form";
import { AlertDialog } from "@/shared/ui/alert-dialog";
import { Checkbox } from "@/shared/ui/checkbox";
import { ConfirmContent } from "@/shared/components/confirm/confirm-content";
import { Input } from "@/shared/ui/input";
import { Label } from "@/shared/ui/label";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/shared/ui/select";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/shared/ui/table";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from "@/shared/ui/dropdown-menu";
import { SectionHead } from "./section-head";
import { SourceLinesDialog } from "./source-lines-dialog";
import { moveToDocument, sourceUsage, takeFromSource, type SourceLine } from "./source-lines";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import { intakeLineOutcome } from "@/domains/equipment-intake/types";
import { DocumentFields, DocumentFiles, hasDocumentHead } from "./document-fields";
import { headFieldsOf } from "./head-fields";
import { isPurchaseCode, lineIssues, serialError, serialsOf } from "./readiness";
import { newDocument, UNIT_KEYS, unitValue, type DocumentForm, type UnitInfo } from "./fields";

/* eslint-disable @typescript-eslint/no-explicit-any */

const money = new Intl.NumberFormat("vi-VN");

export const EMPTY_LINE = {
  catalog: { id: null },
  name: "",
  physicalOrDigital: "PHYSICAL",
  assetCategory: null,
  documentQuantity: 1,
  receivedQuantity: 1,
  varianceReason: "",
  unitPrice: null,
  // Model, hãng là của từng lô nên không chép từ dòng trước.
  model: null,
  manufacturer: null,
  /** Cấu hình, công suất, xuất xứ… chép xuống từng thiết bị khi duyệt. */
  otherInfo: null,
  room: { id: null },
  warrantyMonths: null,
  /** Chỉ trên form: `key` của hoá đơn mà dòng thuộc về. */
  docKey: "",
  /** Chỉ trên form: số nhận khác số trên hoá đơn. */
  differs: false,
  /** Chỉ trên form: số serial, mỗi dòng một số. */
  serialText: "",
  /** Chỉ trên form: phòng nhận riêng của từng cái theo vị trí, null là theo phòng nhận của dòng. */
  unitRooms: [] as (number | null)[],
  /** Chỉ trên form: model, hãng, bảo hành, thông tin khác của từng cái. Trống là theo dòng. */
  units: [] as UnitInfo[],
};

/** Lưới cột của bảng dòng ở màn xem (`show.tsx`). Form lập phiếu dùng bảng riêng bên dưới. */
export const LINES_GRID =
  "grid grid-cols-[1.75rem_minmax(12rem,1fr)_7.5rem_5.5rem_8rem_3.25rem] items-center gap-x-5 [&>*]:min-w-0";

/**
 * Mã danh mục của một dòng, bấm mở thiết bị đó trong danh mục. `newTab` dùng trên form đang lập để không rời phiếu
 * chưa lưu.
 */
export function CatalogCodeLink({ id, code, newTab }: { id: number; code?: string | null; newTab?: boolean }) {
  return (
    <Link to={`/equipment-catalogs/show/${id}`} title="Mở thiết bị trong Danh mục thiết bị"
      {...(newTab ? { target: "_blank", rel: "noopener" } : {})}
      onClick={(e) => e.stopPropagation()}
      className="text-primary font-mono text-xs hover:underline">
      {code ?? `#${id}`}
    </Link>
  );
}

/** Dấu đủ thông tin, hoặc cảnh báo kèm số chỗ còn thiếu. */
export function LineStatus({ issues }: { issues: string[] }) {
  if (!issues.length) {
    return (
      <span className="flex justify-center" aria-label="Dòng đã đủ thông tin">
        <Check className="text-success-text size-4" strokeWidth={2.5} />
      </span>
    );
  }
  return (
    <Tooltip>
      <TooltipTrigger asChild>
        <span className="flex justify-center">
          <Badge variant="warning" className="gap-0.5 px-1.5 tabular-nums">
            <CircleAlert className="size-3" />
            {issues.length}
          </Badge>
        </span>
      </TooltipTrigger>
      <TooltipContent>
        <ul className="space-y-0.5">
          {issues.map((i) => <li key={i}>{i}</li>)}
        </ul>
      </TooltipContent>
    </Tooltip>
  );
}

/** Lỗi chặn lưu nháp: dòng phải có thiết bị, và nhận khác hoá đơn phải có lý do (CSDL bắt buộc cả hai). */
export function lineSaveProblem(line: any): string | null {
  if (!line?.catalog?.id) return "Chưa chọn thiết bị";
  if (line.differs && Number(line.documentQuantity ?? 0) !== Number(line.receivedQuantity ?? 0) && !String(line.varianceReason ?? "").trim()) {
    return "Nhận khác hoá đơn, phải ghi lý do";
  }
  if (line.receivedQuantity == null || Number(line.receivedQuantity) < 0) return "Số lượng không hợp lệ";
  // Bảo hành riêng từng cái cùng khoảng 0 – 600 tháng như bảo hành của dòng.
  const units = (line.units ?? []) as UnitInfo[];
  const bad = units.findIndex((u) => numberError("WARRANTY_MONTHS", "Bảo hành (tháng)", u?.warrantyMonths));
  if (bad >= 0) return `Thiết bị ${bad + 1}: ${numberError("WARRANTY_MONTHS", "Bảo hành (tháng)", units[bad]?.warrantyMonths)}`;
  return null;
}

// Mã dự kiến

/** Mã thiết bị dự kiến của một dòng, hỏi backend mã kế tiếp của bộ đếm mà không tăng bộ đếm. */
function useCodePreview(catalogId: unknown, schoolId: number | null, physicalOrDigital: unknown, intakeDate: unknown) {
  const query: Record<string, string> = {};
  if (catalogId) query.catalogId = String(catalogId);
  if (schoolId) query.schoolId = String(schoolId);
  if (physicalOrDigital) query.physicalOrDigital = String(physicalOrDigital);
  if (intakeDate) query.receivedDate = String(intakeDate);
  const { result } = useCustom<{ code: string | null; reason: string | null }>({
    url: `${API_URL}/equipment/next-code`,
    method: "get",
    config: { query },
    queryOptions: { enabled: !!catalogId && !!schoolId, staleTime: 30_000, retry: false },
  });
  return customResult(result?.data, "code");
}

/** Số trang hiện trên thanh chuyển trang (từ 0), `null` là chỗ "…". */
function pageButtons(page: number, pages: number): (number | null)[] {
  if (pages <= 7) return Array.from({ length: pages }, (_, k) => k);
  const keep = new Set([0, pages - 1, page - 1, page, page + 1].filter((k) => k >= 0 && k < pages));
  const out: (number | null)[] = [];
  [...keep].sort((x, y) => x - y).forEach((k, j, arr) => {
    if (j > 0 && k - arr[j - 1] > 1) out.push(null);
    out.push(k);
  });
  return out;
}

/** Tách `79.T6.08.TB.007.26` thành bộ đếm `79.T6.08.TB.26` và số thứ tự 7. */
function splitCode(code: string): { counter: string; seq: number } | null {
  const parts = code.split(".");
  if (parts.length !== 6 || !/^\d{3,4}$/.test(parts[4])) return null;
  return { counter: [...parts.slice(0, 4), parts[5]].join("."), seq: Number(parts[4]) };
}

function withSeq(code: string, seq: number) {
  const parts = code.split(".");
  parts[4] = String(seq).padStart(4, "0");
  return parts.join(".");
}

/** Mã dự kiến, tô màu phần số thứ tự (phần thứ 5 của mã). */
function SeqCode({ code }: { code: string }) {
  const parts = code.split(".");
  if (parts.length < 6) return <>{code}</>;
  return (
    <>
      {parts.slice(0, 4).join(".")}.
      <span className="text-primary font-semibold">{parts[4]}</span>
      .{parts.slice(5).join(".")}
    </>
  );
}

type Preview = { counter: string | null; code: string | null; reason: string | null };


// Ô trong bảng

/** Ô trong bảng không có khung, khung chỉ hiện khi rê chuột, đang gõ hoặc có lỗi. */
const CELL_INPUT =
  "h-8 border-transparent bg-transparent shadow-none hover:border-input hover:bg-field focus-visible:border-ring focus-visible:bg-card " +
  "aria-invalid:border-destructive aria-invalid:bg-destructive-subtle " +
  "[appearance:textfield] [&::-webkit-inner-spin-button]:appearance-none [&::-webkit-outer-spin-button]:appearance-none";

/** Chữ gợi ý trong ô của bảng từng thiết bị. */
const UNIT_PH = "placeholder:text-[0.6875rem] placeholder:italic placeholder:text-muted-foreground/60";

function IntInput({ value, onChange, className, ...rest }: {
  value: unknown;
  onChange: (v: number | null) => void;
  className?: string;
} & Omit<React.InputHTMLAttributes<HTMLInputElement>, "value" | "onChange">) {
  return (
    <Input {...rest} inputMode="numeric" className={cn("text-right tabular-nums", className)}
      value={value == null || value === "" ? "" : String(value)}
      onChange={(e) => {
        const digits = e.target.value.replace(/\D/g, "");
        onChange(digits === "" ? null : Number(digits));
      }} />
  );
}

type Room = { id: number; name: string; roomType?: { code?: string; systemKey?: string | null } | null };

/** Kho của trường: phòng loại KHO, cùng quy tắc `isStoreroom` ở backend. Không có mã loại thì theo tên. */
export function storeroomOf(rooms: Room[]): Room | undefined {
  return rooms.find((r) => r.roomType?.systemKey === "KHO") ?? rooms.find((r) => /(^|\s)kho(\s|$)/i.test(r.name ?? ""));
}

const NO_ROOM = "__store__";

/** `placeholder`: dùng cho ô áp một lượt ở thanh chọn nhiều cái, luôn trống. */
function RoomCell({ value, onChange, rooms, label, placeholder }: { value: any; onChange: (v: { id: number | null }) => void; rooms: Room[]; label: string; placeholder?: string }) {
  // Chưa chọn phòng là về kho: trường có phòng kho thì hiện phòng đó, không thì để trống.
  const store = storeroomOf(rooms);
  const id = value?.id ? String(value.id) : store ? String(store.id) : "";
  const options = [
    ...(id && !rooms.some((r) => String(r.id) === id) ? [{ id: Number(id), name: value?.name ?? "…" }] : []),
    ...rooms,
  ];
  return (
    <Select value={placeholder ? "" : id || NO_ROOM} onValueChange={(v) => { if (v) onChange({ id: v === NO_ROOM ? null : Number(v) }); }}>
      <SelectTrigger size="sm" aria-label={label} className="bg-card h-8 w-full shadow-none">
        <SelectValue placeholder={placeholder} />
      </SelectTrigger>
      <SelectContent className="max-h-72">
        {!storeroomOf(rooms) ? <SelectItem value={NO_ROOM}>Kho thiết bị</SelectItem> : null}
        {options.map((r) => <SelectItem key={r.id} value={String(r.id)}>{r.name}</SelectItem>)}
      </SelectContent>
    </Select>
  );
}

// Hàng công cụ

/**
 * Hàng công cụ đầu bảng với nút thêm thiết bị. `locked` là lý do chưa thêm được (thông tin phiếu chưa khai xong).
 * Phiếu lập từ phiếu nguồn: `label` là tên nút, `full` là lý do không còn gì để thêm, `hint` là gợi ý, hai thứ sau
 * hiện khi rê chuột.
 */
function LinesToolbar({ onBrowse, locked, label = "Thêm thiết bị", full, hint }: {
  onBrowse: () => void;
  locked?: string;
  label?: string;
  full?: string;
  hint?: string;
}) {
  return (
    // `data-field` để mục "Thêm ít nhất một thiết bị" của "Trước khi trình" đưa con trỏ tới nút này.
    <div className="flex flex-wrap items-center justify-end gap-2" data-field="catalog-search">
      {locked ? (
        <span className="text-warning-text me-1 inline-flex items-center gap-1.5 text-xs font-medium">
          <CircleAlert className="size-3.5 shrink-0" />
          {locked}
        </span>
      ) : null}
      {/* Nút mờ không nhận rê chuột nên đặt chú thích ở khung bọc. */}
      <span title={locked ? undefined : (full ?? hint)}>
        <Button type="button" variant="outline" className="h-9" onClick={onBrowse} disabled={!!locked || !!full}>
          <Plus />
          {label}
        </Button>
      </span>
    </div>
  );
}

// Một dòng

const COLS = 9;

/** Một dòng của bảng: số lượng, đơn giá gõ tại chỗ, nút Chi tiết mở phần chi tiết ngay dưới dòng. */
function LineRow({ control, path, index, catalog, estimate, rooms, schoolId, issues, expanded, onToggle, onRemove, onSplit, separate, priceNo, preview, offset, onPreview, moveTargets, onMove }: {
  /** Đơn giá dự toán của kế hoạch mua sắm, chỉ hiện làm chữ gợi ý trong ô. */
  estimate?: number | null;
  /** Các hoá đơn khác của phiếu, để chuyển thiết bị sang khi khai nhầm. */
  moveTargets: { key: string; label: string }[];
  onMove: (key: string) => void;
  control: Control<any>;
  path: string;
  index: number;
  catalog: any;
  rooms: Room[];
  schoolId: number | null;
  issues: string[];
  expanded: boolean;
  onToggle: () => void;
  onRemove: () => void;
  onSplit: (positions: number[]) => void;
  /** Phần tách ra (đơn giá khác) của một thiết bị đã có ở dòng trên. */
  separate?: boolean;
  /** Thứ tự đơn giá khi cùng thiết bị được tách thành nhiều dòng. */
  priceNo?: number;
  preview: Preview | undefined;
  offset: number;
  onPreview: (p: Preview) => void;
}) {
  const { setValue, getValues } = useFormContext();
  const line = useWatch({ control, name: path }) as any;
  const intakeDate = useWatch({ control, name: "intakeDate" });
  const next = useCodePreview(line?.catalog?.id, schoolId, line?.physicalOrDigital, intakeDate);
  const code = next?.code ?? null;
  const reason = next?.reason ?? null;
  const counter = code ? (splitCode(code)?.counter ?? null) : null;
  useEffect(() => onPreview({ counter, code, reason }), [counter, code, reason, onPreview]);

  const tracking: string | undefined = catalog?.trackingType;
  const received = Number(line?.receivedQuantity ?? 0);
  const amount = line?.unitPrice == null || line?.unitPrice === "" ? null : Number(line.unitPrice) * received;
  const serialBad = tracking === "serial" && !!serialError(line);
  const serialCount = serialsOf(line).length;
  const name = line?.name || catalog?.name;
  // Số lượng vật tư, hoá chất luôn theo đơn vị tính của danh mục (g, ml…).
  const unitName = catalog?.unit?.name;

  return (
    <>
      {/* Dòng đang mở và phần chi tiết chung một màu nền. */}
      <TableRow data-row={index} className={cn("hover:bg-muted/30", expanded && "bg-info-subtle hover:bg-info-subtle border-b-0")}>
        <TableCell className="text-muted-foreground text-center tabular-nums">{index + 1}</TableCell>
        <TableCell className="truncate">
          {/* Mở ở thẻ mới để không rời phiếu đang lập. */}
          {catalog?.id ? (
            <CatalogCodeLink id={catalog.id} code={catalog.code} newTab />
          ) : <span className="text-muted-foreground font-mono text-xs">…</span>}
        </TableCell>
        <TableCell className="min-w-0">
          <div className="flex min-w-0 items-center gap-1.5">
            <span className="line-clamp-2 min-w-0 leading-tight font-medium whitespace-normal" title={name}>{name || (line?.catalog?.id ? "Đang tải…" : "Chưa chọn thiết bị")}</span>
            {separate && priceNo ? <Badge variant="warning" className="shrink-0 px-1.5" title="Cùng thiết bị với mục trên, tách ra để nhập đơn giá khác">Đơn giá số {priceNo}</Badge> : null}
            {line?.differs && Number(line.documentQuantity ?? 0) !== received ? (
              <Badge variant="warning" className="shrink-0 px-1.5 tabular-nums" title="Số lượng trên hoá đơn">HĐ {line.documentQuantity ?? 0}</Badge>
            ) : null}
            {issues.length ? (
              <Tooltip>
                <TooltipTrigger asChild>
                  <button type="button" className="shrink-0" aria-label={`Dòng ${index + 1} còn ${issues.length} chỗ cần sửa`} onClick={onToggle}>
                    <CircleAlert className="text-warning-text size-4" />
                  </button>
                </TooltipTrigger>
                <TooltipContent>
                  <ul className="space-y-0.5">{issues.map((i) => <li key={i}>{i}</li>)}</ul>
                </TooltipContent>
              </Tooltip>
            ) : null}
          </div>
        </TableCell>
        <TableCell className="p-1">
          <FormField
            control={control}
            name={`${path}.receivedQuantity`}
            rules={mergeRules(numberRules(line?.differs ? "QUANTITY_OR_ZERO" : "QUANTITY", "Số lượng"), { required: "Vui lòng nhập số lượng" })}
            render={({ field, fieldState }) => (
              <IntInput value={field.value} name={field.name} onBlur={field.onBlur} aria-label={`Số lượng dòng ${index + 1}`}
                aria-invalid={!!fieldState.error || undefined} title={fieldState.error?.message} className={CELL_INPUT}
                onChange={(v) => {
                  // Chưa khai "nhận khác hoá đơn" thì số trên hoá đơn lấy bằng số nhận.
                  if (!getValues(`${path}.differs`)) setValue(`${path}.documentQuantity`, v, { shouldDirty: true });
                  field.onChange(v);
                }} />
            )}
          />
        </TableCell>
        <TableCell className="text-muted-foreground px-2 leading-tight whitespace-normal" title={unitName ?? undefined}>{unitName ?? ""}</TableCell>
        <TableCell className="p-1">
          <FormField
            control={control}
            name={`${path}.unitPrice`}
            rules={numberRules("UNIT_PRICE", "Đơn giá")}
            render={({ field, fieldState }) => (
              <MoneyInput value={field.value} onChange={field.onChange} onBlur={field.onBlur} name={field.name}
                // "~" là dự toán.
                placeholder={estimate ? `~${money.format(estimate)}` : "0"}
                maxValue={numberMax("UNIT_PRICE")}
                aria-label={`Đơn giá dòng ${index + 1}`} aria-invalid={!!fieldState.error || undefined}
                title={fieldState.error?.message ?? (estimate ? `Dự toán theo kế hoạch: ${money.format(estimate)} đ — nhập giá thật theo chứng từ` : undefined)}
                className={cn(CELL_INPUT, "px-2 text-right")} />
            )}
          />
        </TableCell>
        <TableCell className="text-right font-medium tabular-nums">
          {amount != null && amount > 0 ? money.format(amount) : <span className="text-muted-foreground text-xs font-normal">Nhập đơn giá</span>}
        </TableCell>
        <TableCell className="p-1">
          <button type="button" onClick={onToggle} aria-expanded={expanded}
            title={tracking === "serial" ? `${serialCount}/${received} máy đã có serial — bấm để xem chi tiết`
              : tracking === "bulk" ? "Hãng, thông tin khác, nơi nhận của lô" : "Model, hãng, bảo hành, nhận khác hoá đơn, hoá đơn riêng"}
            className={cn("hover:bg-muted ms-auto flex h-8 max-w-full items-center gap-1 rounded-md px-2 text-xs tabular-nums",
              serialBad ? "text-warning-text font-medium" : "text-muted-foreground")}>
            <span className="truncate">
              {tracking === "serial" ? `${serialCount}/${received}` : "Chi tiết"}
            </span>
            <ChevronDown className={cn("size-3.5 shrink-0 transition-transform", expanded && "rotate-180")} />
          </button>
        </TableCell>
        <TableCell className="p-1 text-right whitespace-nowrap">
          {moveTargets.length ? (
            <DropdownMenu>
              <DropdownMenuTrigger asChild>
                <Button type="button" variant="ghost" size="icon" className="size-8" title="Chuyển cả dòng sang chứng từ khác">
                  <ArrowRightLeft />
                </Button>
              </DropdownMenuTrigger>
              <DropdownMenuContent align="end">
                {moveTargets.map((t) => <DropdownMenuItem key={t.key} onSelect={() => onMove(t.key)}>Chuyển sang {t.label}</DropdownMenuItem>)}
              </DropdownMenuContent>
            </DropdownMenu>
          ) : null}
          <Button type="button" variant="ghost" size="icon" className="hover:text-destructive size-8" onClick={onRemove} title="Xoá dòng">
            <Trash2 />
          </Button>
        </TableCell>
      </TableRow>
      {expanded ? (
        <TableRow className="bg-muted/60 hover:bg-muted/60">
          <TableCell colSpan={COLS} className="px-4 pt-2 pb-5 whitespace-normal [&:has([role=checkbox])]:pr-4">
            <LineDetail control={control} path={path} line={line} catalog={catalog} preview={preview} offset={offset} onSplit={onSplit} rooms={rooms} priceNo={priceNo} />
          </TableCell>
        </TableRow>
      ) : null}
    </>
  );
}

/** Phần chi tiết mở ngay dưới dòng. */
function LineDetail({ control, path, line, catalog, preview, offset, onSplit, rooms, priceNo }: {
  priceNo?: number;
  control: Control<any>;
  path: string;
  line: any;
  catalog: any;
  preview: Preview | undefined;
  offset: number;
  onSplit: (positions: number[]) => void;
  rooms: Room[];
}) {
  const { setValue } = useFormContext();
  const tracking: string | undefined = catalog?.trackingType;
  const received = Number(line?.receivedQuantity ?? 0);
  const unitCount = tracking === "bulk" ? Math.min(received, 1) : received;
  const textField = (key: "model" | "manufacturer" | "otherInfo", label: string, rule: "SHORT_TEXT" | "NOTE", max: number | undefined, placeholder: string, className?: string) => (
    <FormField
      control={control}
      name={`${path}.${key}`}
      rules={textRules(rule, label, max ? { max } : undefined)}
      render={({ field }) => (
        <FormItem className={className}>
          <FormLabel>{label}</FormLabel>
          <FormControl>
            <Input value={field.value ?? ""} onChange={(e) => field.onChange(e.target.value || null)} onBlur={field.onBlur} name={field.name} ref={field.ref}
              maxLength={maxLengthOf(rule, max)} placeholder={placeholder} />
          </FormControl>
          <FormMessage />
        </FormItem>
      )}
    />
  );
  return (
    <div className="grid gap-3">
      {/* Chưa chọn thiết bị thì hiện hàng ô chung. Thiết bị từng cái và theo lô dùng bảng ở dưới. */}
      {tracking !== "serial" && tracking !== "bulk" ? (
      <div className="grid items-start gap-x-3 gap-y-3 sm:grid-cols-2 lg:grid-cols-[9rem_minmax(0,1fr)_minmax(0,1fr)_minmax(0,2fr)]">
        <FormField
          control={control}
          name={`${path}.warrantyMonths`}
          rules={numberRules("WARRANTY_MONTHS", "Bảo hành (tháng)")}
          render={({ field }) => (
            <FormItem>
              <FormLabel>Bảo hành</FormLabel>
              <div className="relative">
                <FormControl>
                  <IntInput value={field.value} onChange={field.onChange} onBlur={field.onBlur} name={field.name}
                    placeholder="Không" className="pe-14 text-left" />
                </FormControl>
                <span className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-sm">tháng</span>
              </div>
              <FormMessage />
            </FormItem>
          )}
        />
        {textField("model", "Model", "SHORT_TEXT", 50, "Không bắt buộc")}
        {textField("manufacturer", "Hãng sản xuất", "SHORT_TEXT", 100, "Không bắt buộc")}
        {textField("otherInfo", "Thông tin khác", "NOTE", undefined, "Ghi thêm nếu cần: kích cỡ, chất liệu, cấu hình…")}
        <div className="grid gap-2">
          <Label>Nhận vào <span className="text-destructive">*</span></Label>
          <div className="[&_button]:bg-field [&_button]:h-9 [&_button]:rounded-md [&_button]:border-input">
            <RoomCell value={line?.room} rooms={rooms} label="Nhận vào"
              onChange={(v) => { setValue(`${path}.room`, v, { shouldDirty: true }); setValue(`${path}.unitRooms`, [], { shouldDirty: true }); }} />
          </div>
        </div>
      </div>
      ) : null}

      {tracking === "bulk" ? (
        <LotPanel control={control} path={path} line={line} catalog={catalog} rooms={rooms} received={received}
          code={preview?.code ?? null} reason={line?.catalog?.id ? preview?.reason ?? null : null} offset={offset} priceNo={priceNo} />
      ) : (
        <UnitsPanel control={control} path={path} tracking={tracking} count={unitCount} received={received}
          outcome={intakeLineOutcome(tracking, received)}
          code={preview?.code ?? null} reason={line?.catalog?.id ? preview?.reason ?? null : null} offset={offset} onSplit={onSplit} rooms={rooms} lineRoomId={line?.room?.id ?? null} priceNo={priceNo} />
      )}
    </div>
  );
}

/**
 * Bảng từng thiết bị sẽ sinh ra khi duyệt: mã dự kiến, serial và thông tin riêng của từng cái, lưu theo vị trí.
 * Dán một cột serial từ Excel vào ô nào thì điền từ cái đó trở xuống.
 */
function UnitsPanel({ control, path, tracking, count, received, outcome, code, reason, offset, onSplit, rooms, lineRoomId, priceNo }: {
  priceNo?: number;
  control: Control<any>;
  path: string;
  tracking: string | undefined;
  count: number;
  received: number;
  outcome: string;
  code: string | null;
  reason: string | null;
  offset: number;
  onSplit: (positions: number[]) => void;
  rooms: Room[];
  lineRoomId: number | null;
}) {
  const { setValue } = useFormContext();
  // Nơi nhận của từng cái, mặc định theo phòng nhận của dòng.
  const unitRooms = (useWatch({ control, name: `${path}.unitRooms` }) ?? []) as (number | null)[];
  const roomAt = (i: number) => unitRooms[i] ?? lineRoomId;
  const setRooms = (positions: number[], id: number | null) => {
    const next = Array.from({ length: Math.max(unitRooms.length, ...positions.map((p) => p + 1)) }, (_, k) => unitRooms[k] ?? null);
    for (const p of positions) next[p] = id == null || id === lineRoomId ? null : id;
    while (next.length && next[next.length - 1] == null) next.pop();
    setValue(`${path}.unitRooms`, next, { shouldDirty: true });
  };
  // Cột của bảng từng cái. Tiêu đề và ô dùng chung một lưới.
  // Từ 54rem mỗi thiết bị một hàng, hẹp hơn thì hai hàng thay vì cuộn ngang.
  const cols = cn("gap-x-2", received >= 2
    ? "grid-cols-[1.25rem_1.5rem_9.5rem_minmax(0,1.2fr)_minmax(0,1fr)_minmax(0,1.1fr)_1.5rem] @min-[54rem]:grid-cols-[1.25rem_1.5rem_9.5rem_minmax(5rem,1fr)_minmax(5rem,1fr)_minmax(5rem,1fr)_4.5rem_minmax(5.5rem,1.4fr)_minmax(8.5rem,11rem)_1.5rem]"
    : "grid-cols-[1.5rem_9.5rem_minmax(0,1.2fr)_minmax(0,1fr)_minmax(0,1.1fr)_1.5rem] @min-[54rem]:grid-cols-[1.5rem_9.5rem_minmax(5rem,1fr)_minmax(5rem,1fr)_minmax(5rem,1fr)_4.5rem_minmax(5.5rem,1.4fr)_minmax(8.5rem,11rem)_1.5rem]");
  // Vị trí các ô ở hàng hai của khung hẹp.
  const at = received >= 2
    ? { warranty: "col-start-3 row-start-2", other: "col-span-2 col-start-4 row-start-2", room: "col-start-6 row-start-2", copy: "col-start-7 row-start-1" }
    : { warranty: "col-start-2 row-start-2", other: "col-span-2 col-start-3 row-start-2", room: "col-start-5 row-start-2", copy: "col-start-6 row-start-1" };
  const wide = "@min-[54rem]:col-auto @min-[54rem]:row-auto";
  const units = (useWatch({ control, name: `${path}.units` }) ?? []) as UnitInfo[];
  const lineNow = { ...(useWatch({ control, name: path }) ?? {}), units };
  const valueAt = (i: number, key: (typeof UNIT_KEYS)[number]) => unitValue(lineNow, i, key);
  /** Ghi ô `key` cho các cái ở `positions`. Ô chưa sửa lấy giá trị đang hiện. */
  const setUnit = (positions: number[], key: (typeof UNIT_KEYS)[number], v: unknown) => {
    const next: UnitInfo[] = Array.from({ length: received }, (_, k) => {
      const cur = units[k] ?? {};
      return Object.fromEntries(UNIT_KEYS.map((x) => [x, cur[x] !== undefined ? cur[x] : valueAt(k, x)])) as UnitInfo;
    });
    for (const p of positions) if (p < received) next[p] = { ...next[p], [key]: v === "" ? null : v };
    setValue(`${path}.units`, next, { shouldDirty: true });
  };
  const roomName = (id: number | null) => (id == null ? "Kho thiết bị" : rooms.find((r) => r.id === id)?.name ?? "…");
  // Chỉ sao chép sang các cái đã đánh dấu.
  const targets = (i: number) => chosen.filter((k) => k !== i);
  /** Chép cả hàng (model, hãng, bảo hành, thông tin khác, nơi nhận) sang các cái đã chọn. */
  const copyRow = (i: number, t: number[]) => {
    const vals = Object.fromEntries(UNIT_KEYS.map((k) => [k, valueAt(i, k)])) as UnitInfo;
    const next: UnitInfo[] = Array.from({ length: received }, (_, k) => {
      const cur = units[k] ?? {};
      return Object.fromEntries(UNIT_KEYS.map((x) => [x, cur[x] !== undefined ? cur[x] : valueAt(k, x)])) as UnitInfo;
    });
    for (const k of t) next[k] = { ...vals };
    setValue(`${path}.units`, next, { shouldDirty: true });
    setRooms(t, roomAt(i));
  };
  const same = (a: unknown, b: unknown) => String(a ?? "").trim() === String(b ?? "").trim();
  /** Nút sao chép chỉ hiện ở hàng đã chọn, ô đã có giá trị và còn cái khác giá trị. */
  /** Chỉ chép sang những cái đã chọn còn khác giá trị. */
  const cellTargets = (i: number, key: (typeof UNIT_KEYS)[number]) => targets(i).filter((k) => !same(valueAt(k, key), valueAt(i, key)));
  const rowTargets = (i: number) => targets(i).filter((k) => UNIT_KEYS.some((key) => !same(valueAt(k, key), valueAt(i, key))) || roomAt(k) !== roomAt(i));
  const canCopy = (i: number, key: (typeof UNIT_KEYS)[number]) => {
    const v = valueAt(i, key);
    return picked.has(i) && v != null && String(v).trim() !== "" && cellTargets(i, key).length > 0;
  };
  /** Còn cái đã chọn khác ở bất kỳ ô nào thì hiện nút chép cả hàng. */
  const canCopyRow = (i: number) => picked.has(i) && rowTargets(i).length > 0;
  // Hỏi lại trước khi ghi đè, nói rõ chép từ cái nào sang cái nào.
  const [copying, setCopying] = useState<{ from: number; to: number[]; what: string; facts: [string, unknown][]; run: (to: number[]) => void } | null>(null);
  const copyButton = (from: number, to: number[], what: string, facts: [string, unknown][], onCopy: (to: number[]) => void, inline = false) => {
    const label = `Chép ${what} sang ${to.length} thiết bị đã chọn`;
    return (
      <button type="button" onClick={() => setCopying({ from, to, what, facts, run: onCopy })}
        title={label} aria-label={label}
        className={cn("text-primary hover:bg-info-subtle rounded p-0.5", inline ? "mx-auto block" : "absolute top-1/2 right-1 -translate-y-1/2")}>
        <Copy className="size-3.5" />
      </button>
    );
  };
  const listNo = (t: number[]) => (t.length <= 6 ? t.map((k) => k + 1).join(", ") : `${t.slice(0, 5).map((k) => k + 1).join(", ")} và ${t.length - 5} cái khác`);
  /** Enter ở ô serial (máy quét mã vạch tự gõ Enter) thì xuống ô tiếp theo, sang trang nếu cần. */
  const serialId = (i: number) => `${path}-serial-${i}`.replace(/\./g, "-");
  const nextSerial = (i: number) => {
    if (i + 1 >= received) return;
    const p = Math.floor((i + 1) / PAGE);
    if (p !== page) setPageNo(p);
    requestAnimationFrame(() => document.getElementById(serialId(i + 1))?.focus());
  };
  // Các cái được đánh dấu, dùng để sao chép hoặc tách thành một dòng riêng có đơn giá khác.
  const [picked, setPicked] = useState<Set<number>>(new Set());
  // 10 cái một trang.
  const PAGE = 10;
  const pages = Math.max(1, Math.ceil(received / PAGE));
  const [pageNo, setPageNo] = useState(0);
  const page = Math.min(pageNo, pages - 1);
  const shown = Array.from({ length: Math.max(0, Math.min(PAGE, received - page * PAGE)) }, (_, k) => page * PAGE + k);
  const canPick = received >= 2;
  const toggle = (i: number) => setPicked((prev) => { const next = new Set(prev); if (!next.delete(i)) next.add(i); return next; });
  const chosen = [...picked].filter((i) => i < received).sort((a, b) => a - b);
  const text = useWatch({ control, name: `${path}.serialText` }) as string | undefined;
  const slots = String(text ?? "").split(/\r?\n/);
  const serial = tracking === "serial";
  const filled = serial ? slots.slice(0, received).filter((s) => s.trim()).length : 0;
  const split = code ? splitCode(code) : null;
  const first = split ? split.seq + offset : null;
  const write = (next: string[]) => {
    const list = [...next];
    while (list.length && !list[list.length - 1].trim()) list.pop();
    setValue(`${path}.serialText`, list.join("\n"), { shouldDirty: true, shouldValidate: true });
  };
  const setAt = (i: number, v: string) => {
    const next = Array.from({ length: Math.max(slots.length, i + 1) }, (_, k) => slots[k] ?? "");
    next[i] = v.replace(/\s+/g, "").toUpperCase();
    write(next);
  };
  const pasteAt = (i: number, raw: string) => {
    const values = raw.split(/\r?\n/).map((s) => s.trim()).filter((s, k, arr) => s || k < arr.length - 1);
    const next = Array.from({ length: Math.max(slots.length, i + values.length) }, (_, k) => slots[k] ?? "");
    values.forEach((v, k) => { if (i + k < received) next[i + k] = v.replace(/\s+/g, "").toUpperCase(); });
    write(next);
  };
  // Lý do số thứ tự bắt đầu từ số này.
  const pad = (n: number) => String(n).padStart(4, "0");
  const why = split && first != null
    ? (split.seq > 1 ? `Đã có ${split.seq - 1} thiết bị cùng loại` : "Chưa có thiết bị nào cùng loại")
      + (offset ? `, dòng trên dùng ${offset} số` : "") + ` và STT sẽ bắt đầu là ${pad(first)}`
    : "Mã sinh tự động sau khi duyệt";
  // Lỗi của từng ô serial, cùng luật với backend: 3–50 ký tự kiểu SERIAL, không trùng cái khác trong dòng.
  const slotError = (i: number) => {
    const v = (slots[i] ?? "").trim();
    if (!v) return undefined;
    const e = textError("SERIAL", "Serial", v, undefined, 3);
    if (e) return e;
    return slots.findIndex((x) => x.trim() === v) !== i ? `Trùng serial máy ${slots.findIndex((x) => x.trim() === v) + 1}` : undefined;
  };
  return (
    <section className="bg-card overflow-hidden rounded-md border">
      <AlertDialog open={copying != null} onOpenChange={(o) => !o && setCopying(null)}>
        {copying ? (
          <ConfirmContent icon={<Copy />} title={`Chép ${copying.what} từ thiết bị ${copying.from + 1} sang thiết bị ${listNo(copying.to)}?`}
            description={
              <div className="grid gap-2">
                <span>Sau khi chép, {copying.to.length > 1 ? `${copying.to.length} thiết bị này` : "thiết bị này"} sẽ có:</span>
                <dl className="bg-surface-subtle text-foreground grid grid-cols-[auto_1fr] gap-x-3 gap-y-1 rounded-md border px-3 py-2">
                  {copying.facts.map(([k, v]) => (
                    <div key={k} className="contents">
                      <dt className="text-muted-foreground">{k}:</dt>
                      <dd className={cn("min-w-0 break-words", (v == null || v === "") && "text-muted-foreground italic")}>{v == null || v === "" ? "để trống" : String(v)}</dd>
                    </div>
                  ))}
                </dl>
                <span>Giá trị đang có ở đó bị thay. Số serial giữ nguyên.</span>
              </div>
            }
            cancelLabel="Không chép" confirmLabel="Chép" onConfirm={() => { copying.run(copying.to); setCopying(null); }} />
        ) : null}
      </AlertDialog>
      <div className="flex flex-wrap items-center gap-x-3 gap-y-2 px-4 py-2">
        <h4 className="text-muted-foreground flex-1 text-xs font-semibold tracking-wide uppercase">
          {serial ? `${priceNo ? `Đơn giá số ${priceNo}` : "Từng thiết bị"} · ${received} cái` : "Khi duyệt"}
        </h4>
        {serial && received > 0 ? (
          <>
            <span className="text-muted-foreground text-xs tabular-nums">{filled}/{received} có serial</span>
          </>
        ) : null}
      </div>
      {serial && received > 0 ? (
        <div className="@container border-t">
          <div className={cn("bg-muted text-foreground/80 sticky top-0 z-10 grid items-center border-b px-4 py-1.5 text-xs font-semibold", cols)}>
            {canPick ? (
              <Checkbox aria-label="Chọn tất cả" checked={chosen.length === received ? true : chosen.length ? "indeterminate" : false}
                onCheckedChange={(v) => setPicked(v === true ? new Set(Array.from({ length: received }, (_, i) => i)) : new Set())} />
            ) : null}
            <span>#</span>
            <span className="flex items-center gap-1">Mã dự kiến <HelpHint>{why}</HelpHint></span>
            {/* Thụt bằng lề trong của ô nhập (px-3) để tiêu đề thẳng với chữ trong ô. */}
            <span className="truncate px-3">Số serial</span>
            <span className="truncate px-3">Model</span>
            <span className="truncate px-3">Hãng</span>
            <span className={cn("truncate px-3", at.warranty, wide)} title="Bảo hành (tháng)">Bảo hành</span>
            <span className={cn("truncate px-3", at.other, wide)}>Thông tin khác</span>
            <span className={cn("truncate px-3", at.room, wide)}>Nhận vào</span>
            <span className={cn(at.copy, wide)} />
          </div>
          {shown.map((i) => (
            <div key={i} className={cn("grid items-center border-b px-4 py-0.5 last:border-b-0", cols, picked.has(i) && "bg-info-subtle")}>
              {canPick ? <Checkbox aria-label={`Chọn thiết bị ${i + 1}`} checked={picked.has(i)} onCheckedChange={() => toggle(i)} /> : null}
              <span className="text-muted-foreground text-sm tabular-nums">{i + 1}</span>
              <span className="truncate font-mono text-xs">
                {split && first != null && first + i <= 9999 ? <SeqCode code={withSeq(code!, first + i)} /> : reason ? <span className="text-warning-text font-sans" title={reason}>Chưa cấp mã</span> : "…"}
              </span>
              <Input id={serialId(i)} value={slots[i] ?? ""} aria-label={`Số serial thiết bị ${i + 1}`} placeholder="Quét hoặc nhập serial" maxLength={50}
                onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); nextSerial(i); } }}
                aria-invalid={!!slotError(i) || undefined} title={slotError(i)}
                className={cn(CELL_INPUT, "font-mono text-xs uppercase placeholder:font-sans placeholder:normal-case", UNIT_PH)}
                onChange={(e) => setAt(i, e.target.value)}
                onPaste={(e) => {
                  const t = e.clipboardData.getData("text");
                  if (!/\r?\n/.test(t.trim())) return;
                  e.preventDefault();
                  pasteAt(i, t);
                }} />
              <div className="relative min-w-0">
                <Input value={String(valueAt(i, "model") ?? "")} aria-label={`Model thiết bị ${i + 1}`} maxLength={maxLengthOf("SHORT_TEXT", 50)}
                  className={cn(CELL_INPUT, "pe-6 text-xs", UNIT_PH, units[i]?.model === undefined && "text-muted-foreground")} placeholder="Nhập model"
                  onChange={(e) => setUnit([i], "model", e.target.value)} />
                {canCopy(i, "model") ? copyButton(i, cellTargets(i, "model"), "model", [["Model", valueAt(i, "model")]], (to) => setUnit(to, "model", valueAt(i, "model"))) : null}
              </div>
              <div className="relative min-w-0">
                <Input value={String(valueAt(i, "manufacturer") ?? "")} aria-label={`Hãng thiết bị ${i + 1}`} maxLength={maxLengthOf("SHORT_TEXT", 100)}
                  className={cn(CELL_INPUT, "pe-6 text-xs", UNIT_PH, units[i]?.manufacturer === undefined && "text-muted-foreground")} placeholder="Nhập hãng"
                  onChange={(e) => setUnit([i], "manufacturer", e.target.value)} />
                {canCopy(i, "manufacturer") ? copyButton(i, cellTargets(i, "manufacturer"), "hãng", [["Hãng", valueAt(i, "manufacturer")]], (to) => setUnit(to, "manufacturer", valueAt(i, "manufacturer"))) : null}
              </div>
              <div className={cn("relative min-w-0", at.warranty, wide)}>
                <IntInput value={valueAt(i, "warrantyMonths")} aria-label={`Bảo hành thiết bị ${i + 1}`} placeholder="Số tháng"
                  className={cn(CELL_INPUT, "pe-6 text-left text-xs", UNIT_PH, numberError("WARRANTY_MONTHS", "Bảo hành (tháng)", units[i]?.warrantyMonths) && "border-destructive")}
                  title={numberError("WARRANTY_MONTHS", "Bảo hành (tháng)", units[i]?.warrantyMonths)} onChange={(v) => setUnit([i], "warrantyMonths", v)} />
                {canCopy(i, "warrantyMonths") ? copyButton(i, cellTargets(i, "warrantyMonths"), "bảo hành", [["Bảo hành (tháng)", valueAt(i, "warrantyMonths")]], (to) => setUnit(to, "warrantyMonths", valueAt(i, "warrantyMonths"))) : null}
              </div>
              <div className={cn("relative min-w-0", at.other, wide)}>
                <Input value={String(valueAt(i, "otherInfo") ?? "")} aria-label={`Thông tin khác thiết bị ${i + 1}`} maxLength={maxLengthOf("NOTE", undefined)}
                  className={cn(CELL_INPUT, "pe-6 text-xs", UNIT_PH, units[i]?.otherInfo === undefined && "text-muted-foreground")} placeholder="Ghi thêm nếu cần"
                  onChange={(e) => setUnit([i], "otherInfo", e.target.value)} />
                {canCopy(i, "otherInfo") ? copyButton(i, cellTargets(i, "otherInfo"), "thông tin khác", [["Thông tin khác", valueAt(i, "otherInfo")]], (to) => setUnit(to, "otherInfo", valueAt(i, "otherInfo"))) : null}
              </div>
              <div className={cn("min-w-0", at.room, wide, unitRooms[i] != null && "[&_button]:text-primary [&_button]:font-medium")} title={unitRooms[i] != null ? "Khác nơi nhận chung của lô" : undefined}>
                <RoomCell value={{ id: roomAt(i), name: roomName(roomAt(i)) }} rooms={rooms} label={`Nhận vào, thiết bị ${i + 1}`}
                  onChange={(v) => setRooms([i], v.id)} />
              </div>
              <div className={cn(at.copy, wide)}>
                {canCopyRow(i) ? copyButton(i, rowTargets(i), "tất cả thông tin", [["Model", valueAt(i, "model")], ["Hãng", valueAt(i, "manufacturer")], ["Bảo hành (tháng)", valueAt(i, "warrantyMonths")], ["Thông tin khác", valueAt(i, "otherInfo")], ["Nhận vào", roomName(roomAt(i))]], (to) => copyRow(i, to), true) : null}
              </div>
            </div>
          ))}
          {/* Trang cuối ít hơn 10 cái thì thêm hàng trống để khung không co lại. */}
          {pages > 1 ? Array.from({ length: PAGE - shown.length }, (_, k) => (
            <div key={`pad-${k}`} aria-hidden className={cn("grid items-center border-b px-4 py-0.5", cols)}><div className="h-16 @min-[54rem]:h-8" /></div>
          )) : null}
          {pages > 1 ? (
            <div className="flex flex-wrap items-center justify-between gap-3 border-t px-4 py-2 text-sm">
              <span className="text-muted-foreground tabular-nums">
                Hiện <span className="text-foreground font-medium">{page * PAGE + 1}–{Math.min(received, (page + 1) * PAGE)}</span> trong {received} cái
              </span>
              <div className="flex items-center gap-1">
                <Button type="button" variant="outline" size="sm" className="h-8" disabled={page === 0} onClick={() => setPageNo(page - 1)}>
                  <ChevronLeft /> Trước
                </Button>
                {pageButtons(page, pages).map((k, j) => k == null ? (
                  <span key={`gap-${j}`} className="text-muted-foreground px-1">…</span>
                ) : (
                  <Button key={k} type="button" size="sm" variant={k === page ? "default" : "outline"} className="h-8 min-w-8 px-2 tabular-nums"
                    aria-current={k === page ? "page" : undefined} onClick={() => setPageNo(k)}>{k + 1}</Button>
                ))}
                <Button type="button" variant="outline" size="sm" className="h-8" disabled={page >= pages - 1} onClick={() => setPageNo(page + 1)}>
                  Sau <ChevronRight />
                </Button>
              </div>
            </div>
          ) : null}
        </div>
      ) : (
        <div className="text-muted-foreground grid gap-1 border-t px-4 py-3 text-sm">
          <span>{outcome}</span>
          {split && first != null && count > 0 ? (
            <span className="text-xs" title={why}>Mã dự kiến <span className="text-foreground font-mono"><SeqCode code={withSeq(code!, first)} /></span> <HelpHint>{why}</HelpHint></span>
          ) : reason ? <span className="text-warning-text text-xs">{reason}</span> : null}
        </div>
      )}
      <FormField control={control} name={`${path}.serialText`}
        rules={{ validate: (_v: unknown, values: any) => serialError(pathValue(values, path)) ?? true }}
        render={() => <FormItem className="px-4 empty:hidden [&:not(:has(p))]:hidden"><FormMessage /></FormItem>} />
      {chosen.length ? (
        <div className="bg-info-subtle flex flex-wrap items-center gap-3 border-t px-4 py-2 text-sm">
          <span className="flex-1 font-medium">Đã chọn {chosen.length} cái</span>
          <div className="w-52"><RoomCell value={{ id: null, name: "" }} rooms={rooms} label="Chuyển các cái đã chọn vào" placeholder="Chuyển vào…" onChange={(v) => setRooms(chosen, v.id)} /></div>
          <button type="button" className="text-muted-foreground hover:text-foreground hover:underline" onClick={() => setPicked(new Set())}>Bỏ chọn</button>
          <Button type="button" size="sm" className="h-8" disabled={chosen.length >= received}
            title={chosen.length >= received ? "Phải để lại ít nhất một cái" : "Các thiết bị đã chọn thành một mục riêng ngay dưới, để khai đơn giá khác"}
            onClick={() => { onSplit(chosen); setPicked(new Set()); }}>
            Tách đơn giá khác
          </Button>
        </div>
      ) : null}
    </section>
  );
}

/** Chi tiết của dòng theo lô (vật tư, hoá chất): một hàng vì cả lô chung một mã. */
function LotPanel({ control, path, line, catalog, rooms, received, code, reason, offset, priceNo }: {
  control: Control<any>;
  path: string;
  line: any;
  catalog: any;
  rooms: Room[];
  received: number;
  code: string | null;
  reason: string | null;
  offset: number;
  priceNo?: number;
}) {
  const { setValue } = useFormContext();
  const unit: string = catalog?.unit?.name ?? "";
  const split = code ? splitCode(code) : null;
  const first = split ? split.seq + offset : null;
  const pad = (n: number) => String(n).padStart(4, "0");
  const why = split && first != null
    ? (split.seq > 1 ? `Đã có ${split.seq - 1} thiết bị cùng loại` : "Chưa có thiết bị nào cùng loại")
      + (offset ? `, dòng trên dùng ${offset} số` : "") + ` và STT sẽ bắt đầu là ${pad(first)}`
    : "Mã sinh tự động sau khi duyệt";
  // Cùng kiểu lưới với bảng từng thiết bị nhưng không có model và bảo hành.
  const cols = "gap-x-2 grid-cols-[1.5rem_9.5rem_minmax(0,1fr)_minmax(0,1.4fr)_minmax(8.5rem,1fr)]";
  const text = (key: "manufacturer" | "otherInfo", label: string, rule: "SHORT_TEXT" | "NOTE", max: number | undefined, placeholder: string) => (
    <FormField
      control={control}
      name={`${path}.${key}`}
      rules={textRules(rule, label, max ? { max } : undefined)}
      render={({ field, fieldState }) => (
        <Input value={field.value ?? ""} onChange={(e) => field.onChange(e.target.value || null)} onBlur={field.onBlur} name={field.name} ref={field.ref}
          maxLength={maxLengthOf(rule, max)} placeholder={placeholder} aria-label={label}
          aria-invalid={!!fieldState.error || undefined} title={fieldState.error?.message}
          className={cn(CELL_INPUT, "text-xs", UNIT_PH)} />
      )}
    />
  );
  return (
    <section className="bg-card overflow-hidden rounded-md border">
      <div className="flex flex-wrap items-center gap-x-3 gap-y-2 px-4 py-2">
        <h4 className="text-muted-foreground flex-1 text-xs font-semibold tracking-wide uppercase">
          {priceNo ? `Đơn giá số ${priceNo}` : "Lô vật tư"} · {received.toLocaleString("vi-VN", { useGrouping: false })} {unit}
        </h4>
        <span className="text-muted-foreground text-xs">Cả lô chung một mã</span>
      </div>
      {received > 0 ? (
        <div className="border-t">
          <div className={cn("bg-muted text-foreground/80 grid items-center border-b px-4 py-1.5 text-xs font-semibold", cols)}>
            <span>#</span>
            <span className="flex items-center gap-1">Mã dự kiến <HelpHint>{why}</HelpHint></span>
            <span className="truncate px-3">Hãng sản xuất</span>
            <span className="truncate px-3">Thông tin khác</span>
            <span className="truncate px-3">Nhận vào</span>
          </div>
          <div className={cn("grid items-center px-4 py-0.5", cols)}>
            <span className="text-muted-foreground text-sm tabular-nums">1</span>
            <span className="truncate font-mono text-xs">
              {split && first != null && first <= 9999 ? <SeqCode code={withSeq(code!, first)} /> : reason ? <span className="text-warning-text font-sans" title={reason}>Chưa cấp mã</span> : "…"}
            </span>
            {text("manufacturer", "Hãng sản xuất", "SHORT_TEXT", 100, "Nhập hãng")}
            {text("otherInfo", "Thông tin khác", "NOTE", undefined, "VD: lọ 500 g, độ tinh khiết 99%")}
            <div className="min-w-0">
              <RoomCell value={line?.room} rooms={rooms} label="Nhận vào"
                onChange={(v) => { setValue(`${path}.room`, v, { shouldDirty: true }); setValue(`${path}.unitRooms`, [], { shouldDirty: true }); }} />
            </div>
          </div>
        </div>
      ) : (
        <div className="text-muted-foreground border-t px-4 py-3 text-sm">{intakeLineOutcome("bulk", received)}</div>
      )}
    </section>
  );
}

/** Giá trị theo đường dẫn, ví dụ "lines.3" ra `values.lines.3`. */
function pathValue(values: any, path: string) {
  return path.split(".").reduce((v, k) => v?.[k], values);
}

// Cả bảng

/** Câu đếm, ví dụ "3 loại thiết bị · số lượng 25". Một thiết bị tách nhiều đơn giá vẫn là một loại. */
export function countText(rows: any[], short = false): string {
  const kinds = new Set(rows.map((l) => l?.catalog?.id).filter((id) => id != null && id !== "")).size;
  const units = rows.reduce((s, l) => s + Number(l?.receivedQuantity ?? 0), 0);
  return `${kinds} loại${short ? "" : " thiết bị"} · số lượng ${money.format(units)}`;
}

export function documentNoun(code: string | undefined): string | null {
  const label = headFieldsOf(code).documentNo?.label;
  return label ? label.replace(/^Số /, "") : null;
}
const cap = (s: string) => s.charAt(0).toUpperCase() + s.slice(1);

/**
 * Khối "Hoá đơn và thiết bị": mỗi hoá đơn một khối gồm các ô chứng từ, bảng thiết bị và tệp.
 * Các dòng vẫn là một mảng `lines` (mỗi dòng mang `docKey`), xếp theo thứ tự hoá đơn để số dòng và mã dự kiến khớp
 * với backend khi duyệt.
 * @param reveal dòng mà khối "Trước khi trình" muốn mở (`at` đổi mỗi lần bấm, để bấm lại vẫn mở)
 */
export function IntakeLinesEditor({ control, catalogs, reveal, name = "lines", open = true, onToggle, locked, sourceKind, intakeId, actions, expandAll }: {
  control: Control<any>;
  /** Khối đang mở. Thu gọn thì chỉ hiện tên khối, số thiết bị và tổng tiền. */
  open?: boolean;
  onToggle?: () => void;
  catalogs: Map<number, any>;
  reveal: { index: number; at: number } | null;
  name?: string;
  /** Lý do chưa thêm được thiết bị (thông tin phiếu chưa khai xong), hiện cạnh nút. */
  locked?: string;
  /**
   * Phiếu lập từ phiếu nguồn (đề xuất mua sắm, biên bản kiểm kê): chỉ thêm thiết bị của phiếu nguồn, không quá số
   * còn lại.
   */
  sourceKind?: "plan" | "stocktake";
  /** Id phiếu đang sửa, để kiểm trùng hoá đơn bỏ qua chính nó. */
  intakeId?: number | null;
  actions?: React.ReactNode;
  /** Đổi giá trị thì mở mọi hoá đơn đang thu gọn. */
  expandAll?: number;
}) {
  const config = useVoucherForm("equipment_intakes");
  const originId = useWatch({ control, name: "originSource.id" });
  const { origins, ruleOf } = useOriginRules();
  const rule = ruleOf(originId);
  const originCode = origins.find((o) => String(o.id) === String(originId ?? ""))?.systemKey;
  const noun = documentNoun(originCode);
  // Lập từ kế hoạch mua sắm thì không điền sẵn đơn giá, chỉ hiện dự toán làm chữ gợi ý.
  const source = useWatch({ control, name: "source" }) as { resource?: string; id?: number } | null;
  const proposalId = source?.resource === "purchase_proposals" && source.id ? source.id : null;
  const { data: estimates } = useQuery({
    queryKey: ["intake-estimates", proposalId],
    enabled: proposalId != null,
    staleTime: 5 * 60_000,
    queryFn: async () => {
      const rows = await kyInstance.get(`purchase_proposals/${proposalId}/intake-lines`).json<{ catalogId: number; unitPrice: number | null }[]>();
      return new Map(rows.filter((r) => Number(r.unitPrice) > 0).map((r) => [r.catalogId, Number(r.unitPrice)]));
    },
  });
  // Thiết bị và số còn lại của phiếu nguồn.
  const { data: sources } = useQuery({
    queryKey: ["intake-source-lines", intakeId],
    enabled: !!sourceKind && intakeId != null,
    // Phiếu ghi tăng khác của cùng phiếu nguồn có thể vừa lập nên mở form là đọc lại.
    refetchOnMount: "always",
    queryFn: ({ signal }) => kyInstance.get(`equipment_intakes/${intakeId}/source-lines`, { signal }).json<SourceLine[]>(),
  });
  const headless = !originCode || !hasDocumentHead(originCode);
  const { setValue, getValues } = useFormContext();
  const { fields, insert, remove, replace } = useFieldArray({
    control,
    name,
    rules: {
      validate: (rows: any[]) => {
        const bad = (rows ?? []).findIndex((l) => lineSaveProblem(l));
        return bad < 0 || `Dòng ${bad + 1}: ${lineSaveProblem(rows[bad])}`;
      },
    },
  });
  const { fields: docFields, append: appendDoc, remove: removeDoc } = useFieldArray({ control, name: "documents" });
  // Phiếu mới chưa có trường trên form thì lấy trường của tài khoản, nếu không sẽ không ra mã dự kiến.
  const schoolId = (useWatch({ control, name: "school.id" }) as number | null | undefined) ?? getAuthorities()?.schoolId ?? null;
  const lines = (useWatch({ control, name }) ?? []) as any[];
  const documents = (useWatch({ control, name: "documents" }) ?? []) as DocumentForm[];
  const [expanded, setExpanded] = useState<Set<string>>(new Set());
  // Các hoá đơn đang thu gọn, theo khoá. Mặc định mở hết.
  const [folded, setFolded] = useState<Set<string>>(new Set());
  const fold = (key: string) => setFolded((prev) => {
    const next = new Set(prev);
    if (!next.delete(key)) next.add(key);
    return next;
  });
  // Mở ngay trong lần vẽ này, không chờ effect, vì form đưa con trỏ tới ô bên trong ngay sau đó.
  const [seenExpand, setSeenExpand] = useState(expandAll);
  if (expandAll !== seenExpand) {
    setSeenExpand(expandAll);
    if (folded.size) setFolded(new Set());
  }
  const [browsing, setBrowsing] = useState<string | null>(null);
  const [removing, setRemoving] = useState<number | null>(null);
  const docIndex = (key: string | undefined) => {
    const i = documents.findIndex((d) => d.key === key);
    return i < 0 ? 0 : i;
  };
  const labelOf = (i: number) => {
    const d = documents[i];
    return `${cap(noun ?? "chứng từ")} ${i + 1}${d?.supplier ? ` · ${d.supplier}` : d?.documentNo ? ` · số ${d.documentNo}` : ""}`;
  };

  // Luôn có ít nhất một hoá đơn. Dòng chưa thuộc hoá đơn nào thì vào hoá đơn đầu.
  useEffect(() => {
    if (!documents.length) {
      appendDoc(newDocument(), { shouldFocus: false });
      return;
    }
    const keys = new Set(documents.map((d) => d.key));
    lines.forEach((l, i) => {
      if (l && !keys.has(l.docKey)) setValue(`${name}.${i}.docKey`, documents[0].key);
    });
  }, [documents, lines, name, setValue, appendDoc]);

  const { result: roomList } = useList<Room>({
    resource: "rooms",
    pagination: { currentPage: 1, pageSize: 200 },
    filters: [
      ...(schoolId ? [{ field: "school.id", operator: "eq" as const, value: schoolId }] : []),
      { field: "active", operator: "eq", value: true },
    ],
    sorters: [{ field: "name", order: "asc" }],
  });
  const rooms = (roomList?.data ?? []) as Room[];
  const store = storeroomOf(rooms);



  // Khối "Trước khi trình" bấm vào một dòng thì mở dòng đó và cuộn tới.
  useEffect(() => {
    if (!reveal || !fields[reveal.index]) return;
    const id = fields[reveal.index].id;
    setExpanded((prev) => (prev.has(id) ? prev : new Set(prev).add(id)));
    const docKey = getValues(`${name}.${reveal.index}.docKey`);
    if (docKey) setFolded((prev) => (prev.has(docKey) ? new Set([...prev].filter((k) => k !== docKey)) : prev));
    requestAnimationFrame(() => document.querySelector(`[data-row="${reveal.index}"]`)?.scrollIntoView({ block: "center", behavior: "smooth" }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [reveal]);

  // Mã dự kiến của từng dòng theo id dòng, để dòng sau nối số tiếp dòng trước.
  const [previews, setPreviews] = useState<Record<string, Preview>>({});
  const reporters = useRef(new Map<string, (p: Preview) => void>());
  const reporter = (key: string) => {
    let fn = reporters.current.get(key);
    if (!fn) {
      fn = (p) => setPreviews((prev) => {
        const old = prev[key];
        return old && old.code === p.code && old.reason === p.reason && old.counter === p.counter ? prev : { ...prev, [key]: p };
      });
      reporters.current.set(key, fn);
    }
    return fn;
  };
  const offsetOf = (index: number) => {
    const mine = previews[fields[index]?.id]?.counter;
    if (!mine) return 0;
    return fields.slice(0, index).reduce((sum, f, j) => {
      if (previews[f.id]?.counter !== mine) return sum;
      const q = Number(lines[j]?.receivedQuantity ?? 0);
      return sum + (catalogs.get(Number(lines[j]?.catalog?.id))?.trackingType === "bulk" ? Math.min(q, 1) : q);
    }, 0);
  };

  /**
   * Tách đơn giá khác: các cái đã chọn thành một dòng mới ngay dưới, cùng thiết bị, cùng hoá đơn. Serial đi theo
   * đúng cái đó.
   */
  const [opening, setOpening] = useState<number | null>(null);
  const pendingNested = useRef<{ index: number; unitRooms: (number | null)[]; units: UnitInfo[] } | null>(null);
  const split = (index: number, positions: number[]) => {
    const l = getValues(`${name}.${index}`) as any;
    const n = Number(l?.receivedQuantity ?? 0);
    const pick = new Set(positions.filter((i) => i >= 0 && i < n));
    const k = pick.size;
    if (!(k >= 1 && k < n)) return;
    const slots = String(l?.serialText ?? "").split(/\r?\n/);
    const at = (i: number) => slots[i] ?? "";
    const trim = (list: string[]) => {
      const out = [...list];
      while (out.length && !String(out[out.length - 1] ?? "").trim()) out.pop();
      return out.join("\n");
    };
    const all = Array.from({ length: n }, (_, i) => i);
    const keep = n - k;
    const { id: _id, lineNo: _lineNo, ...rest } = l ?? {};
    void _id; void _lineNo;
    setValue(`${name}.${index}.receivedQuantity`, keep, { shouldDirty: true });
    setValue(`${name}.${index}.documentQuantity`, keep, { shouldDirty: true });
    setValue(`${name}.${index}.serialText`, trim(all.filter((i) => !pick.has(i)).map(at)), { shouldDirty: true });
    const roomsOf = (l?.unitRooms ?? []) as (number | null)[];
    setValue(`${name}.${index}.unitRooms`, all.filter((i) => !pick.has(i)).map((i) => roomsOf[i] ?? null), { shouldDirty: true });
    const unitsOf = (l?.units ?? []) as UnitInfo[];
    if (unitsOf.length) setValue(`${name}.${index}.units`, all.filter((i) => !pick.has(i)).map((i) => unitsOf[i] ?? {}), { shouldDirty: true });
    insert(index + 1, {
      ...rest,
      receivedQuantity: k,
      documentQuantity: k,
      serialText: trim(all.filter((i) => pick.has(i)).map(at)),
      unitRooms: all.filter((i) => pick.has(i)).map((i) => roomsOf[i] ?? null),
      units: unitsOf.length ? all.filter((i) => pick.has(i)).map((i) => unitsOf[i] ?? {}) : [],
    }, { shouldFocus: false });
    // insert() của field array bỏ qua mảng lồng (từng cái) nên ghi lại sau khi dòng mới đã có.
    pendingNested.current = {
      index: index + 1,
      unitRooms: all.filter((i) => pick.has(i)).map((i) => roomsOf[i] ?? null),
      units: unitsOf.length ? all.filter((i) => pick.has(i)).map((i) => unitsOf[i] ?? {}) : [],
    };
    setOpening(index + 1);
  };
  // Mở chi tiết dòng vừa tách và cuộn tới (id của dòng mới chỉ có sau khi vẽ lại).
  useEffect(() => {
    if (opening == null || !fields[opening]) return;
    const nested = pendingNested.current;
    if (nested && nested.index === opening) {
      setValue(`${name}.${opening}.unitRooms`, nested.unitRooms, { shouldDirty: true });
      setValue(`${name}.${opening}.units`, nested.units, { shouldDirty: true });
      pendingNested.current = null;
    }
    const id = fields[opening].id;
    setExpanded((prev) => new Set(prev).add(id));
    const at = opening;
    setOpening(null);
    requestAnimationFrame(() => document.querySelector(`[data-row="${at}"]`)?.scrollIntoView({ block: "center", behavior: "smooth" }));
  }, [opening, fields, name, setValue]);

  /** Chỗ chèn dòng mới của hoá đơn `key`: sau dòng cuối của hoá đơn đó hoặc của các hoá đơn trước nó. */
  const insertAt = (current: any[], key: string) => {
    const di = docIndex(key);
    let pos = 0;
    current.forEach((l, i) => { if (docIndex(l?.docKey) <= di) pos = i + 1; });
    return pos;
  };

  const blankLine = (catalog: { id: number; name?: string | null; assetCategory?: string | null; physicalOrDigital?: string | null }, key: string, roomId?: number | null) => ({
    ...EMPTY_LINE,
    catalog: { id: catalog.id },
    name: catalog.name ?? "",
    assetCategory: (catalog.assetCategory ?? null) as any,
    physicalOrDigital: catalog.physicalOrDigital ?? "PHYSICAL",
    room: { id: (roomId ?? store?.id ?? null) as any },
    docKey: key,
  });

  /**
   * Thêm thiết bị vào hoá đơn `key`. Hoá đơn đã có đúng một dòng cùng thiết bị thì cộng số lượng, còn lại thì thêm
   * dòng.
   */
  const add = (picked: PickedCatalog[], key: string, roomId?: number | null) => {
    const current = [...((getValues(name) ?? []) as any[])];
    for (const catalog of picked) {
      const same = current.filter((l) => Number(l?.catalog?.id) === catalog.id && l?.docKey === key);
      if (same.length === 1) {
        const at = current.indexOf(same[0]);
        const q = Number(same[0].receivedQuantity ?? 0) + 1;
        setValue(`${name}.${at}.receivedQuantity`, q, { shouldDirty: true });
        setValue(`${name}.${at}.documentQuantity`, q, { shouldDirty: true });
        current[at] = { ...same[0], receivedQuantity: q };
        continue;
      }
      const line = blankLine(catalog, key, roomId);
      const pos = insertAt(current, key);
      insert(pos, line, { shouldFocus: false });
      current.splice(pos, 0, line);
    }
  };

  /** Lấy thiết bị của phiếu nguồn vào hoá đơn `key`, dựng lại cả mảng dòng một lượt. */
  const [rebuilt, setRebuilt] = useState<any[] | null>(null);
  const takeSource = (picks: { source: SourceLine; quantity: number }[], key: string) => {
    const next = takeFromSource((getValues(name) ?? []) as any[], documents.map((d) => d.key), key, picks, (s) =>
      blankLine({ id: s.catalogId, name: s.name, assetCategory: s.assetCategory, physicalOrDigital: s.physicalOrDigital }, key), store?.id ?? null);
    replace(next);
    setRebuilt(next);
  };
  // Ghi lại mảng lồng (từng cái) sau khi mảng dòng mới đã có, như lúc tách dòng.
  useEffect(() => {
    if (!rebuilt || fields.length !== rebuilt.length) return;
    rebuilt.forEach((l, i) => {
      setValue(`${name}.${i}.unitRooms`, l?.unitRooms ?? [], { shouldDirty: true });
      setValue(`${name}.${i}.units`, l?.units ?? [], { shouldDirty: true });
    });
    setRebuilt(null);
  }, [rebuilt, fields, name, setValue]);

  /** Chuyển một thiết bị sang hoá đơn khác. Ở đó đã có dòng cùng thiết bị thì cộng vào, không thì dời xuống cuối. */
  const moveLine = (index: number, key: string) => {
    const current = (getValues(name) ?? []) as any[];
    const bulk = catalogs.get(Number(current[index]?.catalog?.id))?.trackingType === "bulk";
    const next = moveToDocument(current, index, documents.map((d) => d.key), key, bulk, store?.id ?? null);
    replace(next);
    setRebuilt(next);
  };

  /** Xoá hoá đơn cùng các thiết bị của nó. */
  const dropDocument = (di: number) => {
    const key = documents[di]?.key;
    const idx = lines.map((l, i) => (l?.docKey === key ? i : -1)).filter((i) => i >= 0);
    if (idx.length) remove(idx);
    removeDoc(di);
  };

  const browsingDoc = browsing ? documents.find((d) => d.key === browsing) : undefined;
  const chosen = new Set<number>(lines.filter((l) => l?.docKey === browsing).map((l) => Number(l?.catalog?.id)).filter((id) => Number.isFinite(id)));
  const purchase = isPurchaseCode(rule?.code);

  return (
    <div>
      <div className={cn("px-5", open ? "pt-4 pb-3" : "py-4")}>
        <SectionHead title={noun ? `Thông tin ${noun} và thiết bị` : "Thông tin thiết bị ghi tăng"} open={open} onToggle={() => onToggle?.()}
          aside={lines.length ? `${noun && documents.length > 1 ? `${documents.length} ${noun} · ` : ""}${countText(lines)}` : undefined}
          summary={lines.length ? countText(lines) : <span className="text-destructive">Chưa có thiết bị</span>}
          actions={actions ? <div className="flex flex-wrap items-center gap-2">{actions}</div> : undefined} />
      </div>
      {sourceKind ? (
        <SourceLinesDialog
          open={browsing != null}
          onOpenChange={(o) => { if (!o) setBrowsing(null); }}
          sources={sources ?? []}
          lines={lines}
          docKey={browsing ?? ""}
          target={noun && documents.length > 1 && browsing ? `${cap(noun)} ${docIndex(browsing) + 1}` : null}
          noun={noun}
          plan={sourceKind === "plan"}
          labelOf={(k) => `${cap(noun ?? "chứng từ")} ${docIndex(k) + 1}`}
          onPick={(picks) => { if (browsing) takeSource(picks, browsing); }}
        />
      ) : null}
      <CatalogPickerDialog
        open={!sourceKind && browsing != null}
        onOpenChange={(o) => { if (!o) setBrowsing(null); }}
        schoolId={schoolId}
        exclude={chosen}
        title={browsingDoc && noun && documents.length > 1 ? `Chọn thiết bị cho ${labelOf(docIndex(browsing ?? undefined)).toLowerCase()}` : undefined}
        onPick={(rows, roomId) => {
          if (browsing) add(rows, browsing, roomId);
          setBrowsing(null);
        }}
      />
      <AlertDialog open={removing != null} onOpenChange={(o) => { if (!o) setRemoving(null); }}>
        {removing != null ? (
          <ConfirmContent tone="danger" title={`Xoá ${labelOf(removing).toLowerCase()}?`}
            description={`${lines.filter((l) => l?.docKey === documents[removing]?.key).length} thiết bị của ${noun ?? "chứng từ"} này cũng bị xoá khỏi phiếu. Muốn giữ thiết bị thì chuyển chúng sang ${noun ?? "chứng từ"} khác trước.`}
            cancelLabel="Không xoá" confirmLabel="Xoá" onConfirm={() => { dropDocument(removing); setRemoving(null); }} />
        ) : null}
      </AlertDialog>
      <div className={cn("grid gap-4 px-5 pt-1 pb-5", !open && "hidden")}>
        {docFields.map((docField, di) => {
          const doc = documents[di];
          if (!doc) return null;
          const docLines = fields.map((f, i) => ({ f, i })).filter(({ i }) => lines[i]?.docKey === doc.key);
          const isFolded = !!noun && folded.has(doc.key);
          const others = documents.map((d, j) => ({ key: d.key, label: labelOf(j) })).filter((d) => d.key !== doc.key);
          return (
            <section key={docField.id} className="bg-card @container overflow-hidden rounded-lg border" data-field={`documents.${di}`}>
              {noun ? (
                <header className={cn("bg-surface-subtle flex items-center gap-3 px-4 py-2", !isFolded && "border-b")}>
                  <button type="button" onClick={() => fold(doc.key)} aria-expanded={!isFolded}
                    title={isFolded ? `Mở ${noun} này` : `Thu gọn ${noun} này`}
                    className="hover:bg-muted -ms-1.5 me-auto flex min-w-0 items-center gap-2 rounded-md px-1.5 py-0.5 text-start">
                    <ChevronDown className={cn("text-muted-foreground size-4 shrink-0 transition-transform", isFolded && "-rotate-90")} />
                    <span className="bg-primary text-primary-foreground rounded-md px-2 py-0.5 text-xs font-semibold whitespace-nowrap">{cap(noun)} {di + 1}</span>
                    {/* Tóm tắt chỉ hiện khi thu gọn. */}
                    {isFolded ? (
                      <span className="text-muted-foreground min-w-0 truncate text-sm">
                        {[doc.supplier, doc.documentNo ? `Số ${doc.documentNo}` : null].filter(Boolean).join(" · ") || "Chưa khai"}
                      </span>
                    ) : null}
                  </button>
                  <span className="text-muted-foreground hidden text-sm whitespace-nowrap tabular-nums sm:inline">
                    {docLines.length ? countText(docLines.map(({ i }) => lines[i])) : "Chưa có thiết bị"}
                  </span>
                  {documents.length > 1 ? (
                    <Button type="button" variant="ghost" size="icon" className="hover:text-destructive size-8" title={`Xoá ${noun} này`}
                      onClick={() => (docLines.length ? setRemoving(di) : removeDoc(di))}>
                      <Trash2 />
                    </Button>
                  ) : null}
                </header>
              ) : null}
              <div className={cn(isFolded && "hidden")}>
                {/* Nguồn hình thành không có chứng từ thì ô nguồn kinh phí đã ở hàng "Thông tin phiếu". */}
                {headless ? null : (
                  <div className="p-4">
                    <DocumentFields control={control} index={di} schoolId={schoolId} intakeId={intakeId} />
                  </div>
                )}
                <div className={cn("flex flex-wrap items-center justify-between gap-2 px-4 py-2.5", !headless && "border-t")}>
                  <span className="text-sm font-medium">
                    Thiết bị
                    {docLines.length ? <span className="text-muted-foreground ms-1.5 font-normal tabular-nums">({countText(docLines.map(({ i }) => lines[i]), true)})</span> : null}
                  </span>
                  <LinesToolbar locked={locked} onBrowse={() => setBrowsing(doc.key)}
                    label={sourceKind === "plan" ? "Thêm từ kế hoạch" : sourceKind ? "Thêm từ biên bản" : undefined}
                    hint={sourceKind ? `Chỉ thiết bị ${sourceKind === "plan" ? "trong kế hoạch" : "thừa của biên bản"}` : undefined}
                    full={!sourceKind ? undefined
                      : !sources ? "Đang tải thiết bị của phiếu nguồn"
                        : sources.every((s) => sourceUsage(lines, s, doc.key).max === 0)
                          ? `Không còn thiết bị nào của ${sourceKind === "plan" ? "kế hoạch" : "biên bản"} để thêm vào đây` : undefined} />
                </div>
                <div className="overflow-x-auto border-t">
                  <Table className="min-w-[46rem] table-fixed">
                    <colgroup>
                      <col className="w-9" />
                      <col className="w-29" />
                      <col />
                      <col className="w-26" />
                      <col className="w-17" />
                      <col className="w-30" />
                      <col className="w-26" />
                      <col className="w-24" />
                      <col className={noun && documents.length > 1 ? "w-19" : "w-10"} />
                    </colgroup>
                    <TableHeader className="bg-surface-subtle">
                      <TableRow>
                        <TableHead className="text-center">#</TableHead>
                        <TableHead title="Mã danh mục thiết bị">Mã DM</TableHead>
                        <TableHead>Thiết bị <span className="text-destructive">*</span></TableHead>
                        <TableHead className="pe-4 text-right">Số lượng <span className="text-destructive">*</span></TableHead>
                        <TableHead>ĐVT</TableHead>
                        <TableHead className="pe-4 text-right" title={purchase ? "Hàng mua phải có đơn giá" : undefined}>
                          Đơn giá{purchase ? <span className="text-destructive"> *</span> : null}
                        </TableHead>
                        <TableHead className="text-right">Thành tiền</TableHead>
                        {/* Phải mở chi tiết vì nơi nhận của thiết bị chọn ở trong đó. */}
                        <TableHead className="pe-3 text-right" title="Chọn nơi nhận của thiết bị trong phần chi tiết">Chi tiết <span className="text-destructive">*</span></TableHead>
                        <TableHead />
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {docLines.length === 0 ? (
                        <TableEmpty colSpan={COLS} compact icon={<PackageSearch />} title="Chưa có thiết bị"
                          description={locked ?? (sourceKind === "plan" ? "Thêm từ kế hoạch, hoặc chuyển từ hoá đơn khác sang."
                            : sourceKind ? "Thêm thiết bị thừa của biên bản." : "Thêm thiết bị trong danh mục.")} />
                      ) : docLines.map(({ f: field, i: index }) => {
                        const l = lines[index];
                        const catalog = l?.catalog?.id ? catalogs.get(Number(l.catalog.id)) : undefined;
                        const same = (x: any) => l?.catalog?.id != null && x?.catalog?.id != null && Number(x.catalog.id) === Number(l.catalog.id) && x?.docKey === l?.docKey;
                        return (
                          <Fragment key={field.id}>
                            <LineRow
                              control={control}
                              path={`${name}.${index}`}
                              index={index}
                              catalog={catalog}
                              estimate={estimates?.get(Number(l?.catalog?.id)) ?? null}
                              rooms={rooms}
                              schoolId={schoolId}
                              issues={lineIssues(l, catalog, config, doc.fundingSource, rule)}
                              expanded={expanded.has(field.id)}
                              onToggle={() => setExpanded((prev) => {
                                const next = new Set(prev);
                                if (!next.delete(field.id)) next.add(field.id);
                                return next;
                              })}
                              onRemove={() => remove(index)}
                              onSplit={(positions) => split(index, positions)}
                              separate={lines.slice(0, index).some(same)}
                              priceNo={lines.filter(same).length > 1 ? lines.slice(0, index).filter(same).length + 1 : undefined}
                              preview={previews[field.id]}
                              offset={offsetOf(index)}
                              onPreview={reporter(field.id)}
                              moveTargets={noun ? others : []}
                              onMove={(key) => moveLine(index, key)}
                            />
                          </Fragment>
                        );
                      })}
                    </TableBody>
                  </Table>
                </div>
                {noun ? (
                  <div className="border-t px-4 py-3">
                    <DocumentFiles control={control} index={di} />
                  </div>
                ) : null}
              </div>
            </section>
          );
        })}
        {noun ? (
          <div className="flex justify-center">
            <Button type="button" variant="outline" className="h-9" onClick={() => appendDoc(newDocument(), { shouldFocus: false })}>
              <Plus />
              Thêm {noun}
            </Button>
          </div>
        ) : null}
      </div>
    </div>
  );
}
