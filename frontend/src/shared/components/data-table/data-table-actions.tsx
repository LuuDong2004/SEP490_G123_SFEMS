"use client";

import { useState, type ReactNode } from "react";
import type { BaseRecord, CrudFilter, HttpError } from "@refinedev/core";
import {
  useCan,
  useDataProvider,
  useGo,
  useResourceParams,
  useTranslate,
} from "@refinedev/core";
import type { UseTableReturnType } from "@refinedev/react-table";
import type { Column } from "@tanstack/react-table";
import {
  Columns3Icon,
  DatabaseIcon,
  DownloadIcon,
  FileSpreadsheetIcon,
  Loader2Icon,
  RefreshCwIcon,
  SettingsIcon,
  UploadIcon,
} from "lucide-react";

import { downloadXlsx } from "@/shared/api/xlsx-export";
import { Button } from "@/shared/ui/button";
import { useColumnsKey, writeColumnPrefs } from "@/shared/components/data-table/column-prefs";
import {
  DropdownMenu,
  DropdownMenuCheckboxItem,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuSub,
  DropdownMenuSubContent,
  DropdownMenuSubTrigger,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu";
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@/shared/ui/tooltip";
import { cn } from "@/shared/lib/utils";
import { safeDownloadName } from "@/shared/lib/download-filename";
import { formatDateTime, formatPlainDate } from "@/shared/lib/format";
import { useSchoolYear, yearLabel } from "@/shared/hooks/use-school-year";

/**
 * Nút tải lại danh sách. Không dùng `RefreshButton` vì nút đó cần id của một bản ghi.
 * Quay theo `isFetching` vì `isLoading` chỉ đúng ở lần tải đầu.
 */
export function DataTableRefresh<TData extends BaseRecord>({
  table,
  className,
}: {
  table: UseTableReturnType<TData, HttpError>;
  className?: string;
}) {
  const { tableQuery } = table.refineCore;
  const t = useTranslate();
  const isFetching = tableQuery.isFetching;

  return (
    <Tooltip>
      <TooltipTrigger asChild>
        <Button
          type="button"
          variant="outline"
          size="icon"
          aria-label={t("buttons.refresh", "Refresh")}
          disabled={isFetching}
          onClick={() => void tableQuery.refetch()}
          className={className}
        >
          <RefreshCwIcon className={cn(isFetching && "animate-spin")} />
        </Button>
      </TooltipTrigger>
      <TooltipContent>{t("buttons.refresh", "Refresh")}</TooltipContent>
    </Tooltip>
  );
}

/** Nhãn của cột: chữ ở tiêu đề, không có thì lấy `meta.label` hoặc id của cột. */
function columnLabel<TData>(column: Column<TData, unknown>) {
  const header = column.columnDef.header;
  if (typeof header === "string" && header.trim()) return header;
  const label = (column.columnDef.meta as { label?: string } | undefined)?.label;
  return label ?? column.id;
}

/** Menu ẩn hiện cột. Cột thao tác không nằm trong menu này vì ẩn đi thì mất các nút của dòng. */
export function DataTableColumnToggle<TData extends BaseRecord>({
  table,
  className,
}: {
  table: UseTableReturnType<TData, HttpError>;
  className?: string;
}) {
  const t = useTranslate();
  const columnsKey = useColumnsKey(table);
  const columns = table.reactTable
    .getAllLeafColumns()
    .filter((column) => column.getCanHide() && column.id !== "actions" && column.id !== "select");

  if (columns.length === 0) return null;

  const hidden = columns.filter((column) => !column.getIsVisible()).length;

  return (
    <DropdownMenu>
      <Tooltip>
        <TooltipTrigger asChild>
          <DropdownMenuTrigger asChild>
            <Button
              type="button"
              variant="outline"
              size={hidden > 0 ? "default" : "icon"}
              aria-label={t("buttons.columns", "Columns")}
              className={className}
            >
              <Columns3Icon />
              {hidden > 0 && (
                <span className="text-muted-foreground tabular-nums">
                  {columns.length - hidden}/{columns.length}
                </span>
              )}
            </Button>
          </DropdownMenuTrigger>
        </TooltipTrigger>
        <TooltipContent>{t("buttons.columns", "Columns")}</TooltipContent>
      </Tooltip>
      <DropdownMenuContent align="end" className="max-h-80 w-52 overflow-y-auto">
        <DropdownMenuLabel>{t("buttons.columnsShown", "Columns shown")}</DropdownMenuLabel>
        <DropdownMenuSeparator />
        {columns.map((column) => (
          <DropdownMenuCheckboxItem
            key={column.id}
            checked={column.getIsVisible()}
            // Giữ menu mở khi chọn, để bật tắt được nhiều cột.
            onSelect={(event) => event.preventDefault()}
            onCheckedChange={(value) => { column.toggleVisibility(!!value); writeColumnPrefs(columnsKey, { [column.id]: !!value }); }}
          >
            <span className="truncate">{columnLabel(column)}</span>
          </DropdownMenuCheckboxItem>
        ))}
        {hidden > 0 && (
          <>
            <DropdownMenuSeparator />
            <DropdownMenuItem
              onSelect={() => {
                columns.forEach((column) => column.toggleVisibility(true));
                writeColumnPrefs(columnsKey, Object.fromEntries(columns.map((column) => [column.id, true])));
              }}
            >
              {t("buttons.showAll", "Show all")}
            </DropdownMenuItem>
          </>
        )}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

/** Đổi giá trị một ô thành chữ để xuất ra tệp. Giá trị là đối tượng thì lấy tên, không có tên thì ghi JSON. */
function toField(value: unknown): string {
  if (value == null) return "";
  if (typeof value === "object") {
    const record = value as Record<string, unknown>;
    for (const key of ["fullName", "name", "title", "code", "username"]) {
      if (typeof record[key] === "string") return record[key] as string;
    }
    if (Array.isArray(value)) return value.map(toField).join("; ");
    return "";
  }
  return String(value);
}

/**
 * Chặn chèn công thức: ô bắt đầu bằng = + - @, tab hoặc xuống dòng sẽ bị Excel chạy như công thức,
 * nên thêm dấu ' phía trước. Số âm giữ nguyên.
 */
function neutralize(field: string): string {
  return /^[=+\-@\t\r]/.test(field) && !/^-\d+([.,]\d+)?$/.test(field) ? `'${field}` : field;
}

/** Đổi ngày ISO sang dạng trên màn: "2026-12-13" thành "13/12/2026". */
function readableDate(field: string): string {
  if (/^\d{4}-\d{2}-\d{2}$/.test(field)) return formatPlainDate(field);
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(field)) return formatDateTime(field);
  return field;
}

function at(record: unknown, path: string): unknown {
  return path.split(".").reduce<unknown>((o, k) => (o == null ? undefined : (o as Record<string, unknown>)[k]), record);
}

/** Nhãn của các bộ lọc không gắn với cột nào trên bảng. */
const FILTER_LABELS: Record<string, string> = { schoolYear: "Năm học", school: "Trường", room: "Phòng", campus: "Cơ sở" };

/**
 * Viết một bộ lọc thành chữ để ghi vào tệp Excel, ví dụ "school.id = 3" thành "Trường: THCS Lê Lợi".
 * Nhãn và giá trị lấy từ các dòng xuất ra, không xác định được thì bỏ.
 */
function describeFilter<TData>(
  filter: CrudFilter,
  records: TData[],
  columns: Column<TData, unknown>[],
  valueOf: (c: Column<TData, unknown>, r: TData) => unknown,
  year: { id: number | null; label: string | null },
): string | null {
  if (!("field" in filter)) return null;
  const { field, value } = filter;
  const values = (Array.isArray(value) ? value : [value]).filter((v) => v != null && v !== "");
  if (!values.length) return null;
  if (field === "q") return `Tìm: "${values.join(", ")}"`;
  if (field === "awaiting") return values[0] === true || values[0] === "true" ? "Chờ tôi duyệt" : null;
  // Dòng danh sách thường không có năm học nên lấy tên từ ô năm học ở đầu trang.
  if (field === "schoolYear.id" && year.label && String(values[0]) === String(year.id)) return `Năm học: ${year.label}`;
  const key = field.replace(/\.id$/, "");
  const column = columns.find((c) => c.id === key || (c.columnDef as { accessorKey?: string }).accessorKey === key);
  const label = column ? columnLabel(column) : FILTER_LABELS[key];
  if (!label) return null;
  const names = values.map((v) => {
    const hit = records.find((r) => String(at(r, field)) === String(v));
    if (hit == null) return null;
    const shown = column ? valueOf(column, hit) : toField(at(hit, key));
    return shown == null || shown === "" ? null : String(shown);
  });
  return names.every(Boolean) ? `${label}: ${[...new Set(names)].join(", ")}` : null;
}

/**
 * Xuất bảng ra tệp Excel (.xlsx) với các cột đang hiện. "Trang này" lấy các dòng đã có trong trình duyệt,
 * "Tất cả" đọc lại qua API theo trang với cùng bộ lọc và cách sắp xếp, nên vẫn nằm trong phạm vi dữ liệu được đọc.
 */
export function useTableExport<TData extends BaseRecord>(
  table: UseTableReturnType<TData, HttpError>,
) {
  const { resource, identifier } = useResourceParams();
  // Bảng đọc resource khác với resource của trang thì khai ở `meta.exportResource`, ví dụ `equipment_items`.
  const override = (table.reactTable.options.meta as { exportResource?: string } | undefined)?.exportResource;
  const name = override ?? identifier ?? resource?.name ?? "export";
  // Tên tệp và tiêu đề trang tính lấy theo tên màn.
  const translate = useTranslate();
  const { id: yearId, year } = useSchoolYear();
  const metaTitle = (table.reactTable.options.meta as { exportTitle?: string } | undefined)?.exportTitle;
  const title = metaTitle ?? (override === "equipment_items" ? "Danh sách thiết bị"
    : translate(`${name}.titles.list`, String(resource?.meta?.label ?? resource?.meta?.mgmtLabel ?? "Dữ liệu")));
  const filename = safeDownloadName(title);
  const { filters, sorters } = table.refineCore;
  const dataProvider = useDataProvider();
  const [isLoading, setLoading] = useState(false);

  /**
   * Tệp Excel giống bảng trên màn: cùng cột, cùng tên cột. Giá trị lấy từ `meta.exportValue`, không có thì
   * từ accessor. Cột không có giá trị (STT, thao tác, ô chọn) không đưa vào tệp.
   */
  const build = (records: TData[]) => {
    const columns = table.reactTable.getVisibleLeafColumns().filter((c) => {
      const meta = c.columnDef.meta as { exportValue?: unknown; export?: boolean } | undefined;
      return c.id !== "actions" && c.id !== "select" && meta?.export !== false && (c.accessorFn || meta?.exportValue);
    });
    const valueOf = (c: (typeof columns)[number], r: TData) => {
      const meta = c.columnDef.meta as { exportValue?: (row: TData) => unknown } | undefined;
      const v = meta?.exportValue ? meta.exportValue(r) : c.accessorFn?.(r, 0);
      if (v == null || v === "") return null;
      if (typeof v === "number") return v;
      if (typeof v === "boolean") return v ? "Có" : "Không";
      return neutralize(readableDate(toField(v))) || null;
    };
    const cells = records.map((r) => columns.map((c) => valueOf(c, r)));
    return {
      describe: (filter: CrudFilter) => describeFilter(filter, records, columns, valueOf, { id: yearId, label: yearLabel(year) || null }),
      columns: columns.map((c, i) => ({
        key: `c${i}`,
        label: columnLabel(c),
        type: cells.some((row) => typeof row[i] === "number") ? ("number" as const) : ("text" as const),
      })),
      rows: cells.map((row) => Object.fromEntries(row.map((v, i) => [`c${i}`, v]))),
    };
  };
  const save = async (records: TData[], what: string, suffix: string, groupBy?: (r: TData) => string | null | undefined) => {
    const { columns, rows, describe: describeOne } = build(records);
    // Phụ đề là bộ lọc viết bằng chữ, ví dụ "Năm học: 2026-2027 · Trạng thái: Hoàn tất".
    const describe = (w: string) => [w, ...filters.map(describeOne)].filter(Boolean).join(" · ");
    // Mỗi nhóm (trường) một trang tính, xếp theo tên. Trang đầu là tổng hợp.
    const parts = groupBy ? [...new Set(records.map((r) => groupBy(r) ?? "Không rõ"))].sort((a, b) => a.localeCompare(b, "vi"))
      .map((g) => ({ name: g, title: `${title} · ${g}`, rows: rows.filter((_, i) => (groupBy(records[i]) ?? "Không rõ") === g) })) : undefined;
    await downloadXlsx({ resource: name, filename: `${filename}${suffix}.xlsx`, title, subtitle: describe(what), columns, rows, parts, detail: describe(what) });
  };
  /** Đọc mọi dòng qua API theo trang, cùng bộ lọc và thứ tự, cộng thêm `extra`. Tối đa 50.000 dòng. */
  const fetchAll = async (extra: CrudFilter[] = []) => {
    const source = override ?? resource?.name;
    if (!source) return [] as TData[];
    const provider = dataProvider();
    const all: TData[] = [];
    for (let page = 1; all.length < 50_000; page++) {
      const res = await provider.getList<TData>({
        resource: source, filters: [...filters, ...extra], sorters, pagination: { currentPage: page, pageSize: 500, mode: "server" },
      });
      all.push(...res.data);
      if (res.data.length < 500 || all.length >= res.total) break;
    }
    return all;
  };
  /** Dùng cho hộp xuất riêng của màn, ví dụ Thiết bị: chọn trường, mỗi trường một trang tính. */
  const exportWith = async (o: { extra?: CrudFilter[]; groupBy?: (r: TData) => string | null | undefined }) => {
    setLoading(true);
    try {
      await save(await fetchAll(o.extra), "Mọi dòng khớp bộ lọc", "", o.groupBy);
    } finally {
      setLoading(false);
    }
  };
  // Màn có hộp xuất riêng (`meta.openExport`) thì hai mục xuất mở hộp đó thay vì tải ngay.
  const openExport = (table.reactTable.options.meta as { openExport?: () => void } | undefined)?.openExport;

  const exportPage = () => {
    if (openExport) return openExport();
    setLoading(true);
    void save(table.reactTable.getRowModel().rows.map((r) => r.original), "Trang đang xem", " - trang đang xem")
      .catch(() => undefined).finally(() => setLoading(false));
  };
  const exportAll = () => {
    if (openExport) return openExport();
    setLoading(true);
    void fetchAll().then((all) => save(all, "Mọi dòng khớp bộ lọc", "")).catch(() => undefined).finally(() => setLoading(false));
  };

  return { exportPage, exportAll, exportWith, isLoading };
}

export function DataTableExport<TData extends BaseRecord>({
  table,
  className,
}: {
  table: UseTableReturnType<TData, HttpError>;
  className?: string;
}) {
  const t = useTranslate();
  const [open, setOpen] = useState(false);
  const { exportPage, exportAll, isLoading } = useTableExport(table);

  return (
    <DropdownMenu open={open} onOpenChange={setOpen}>
      <Tooltip>
        <TooltipTrigger asChild>
          <DropdownMenuTrigger asChild>
            <Button
              type="button"
              variant="outline"
              size="icon"
              aria-label={t("buttons.export.label", "Export")}
              className={className}
            >
              {isLoading ? <Loader2Icon className="animate-spin" /> : <DownloadIcon />}
            </Button>
          </DropdownMenuTrigger>
        </TooltipTrigger>
        <TooltipContent>{t("buttons.export.label", "Export")}</TooltipContent>
      </Tooltip>
      <DropdownMenuContent align="end" className="w-56">
        <DropdownMenuLabel>{t("buttons.export.title", "Tải về tệp Excel")}</DropdownMenuLabel>
        <DropdownMenuSeparator />
        <DropdownMenuItem onSelect={exportPage}>
          <span className="flex flex-col">
            <span>{t("buttons.export.page", "This page")}</span>
            <span className="text-muted-foreground text-xs">
              {t("buttons.export.pageHint", "The rows and columns on screen")}
            </span>
          </span>
        </DropdownMenuItem>
        <DropdownMenuItem
          disabled={isLoading}
          onSelect={exportAll}
        >
          <span className="flex flex-col">
            <span>{t("buttons.export.all", "All rows")}</span>
            <span className="text-muted-foreground text-xs">
              {t("buttons.export.allHint", "Every match for the current filters")}
            </span>
          </span>
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

/** Các resource nhập được qua màn Nhập dữ liệu đầu vào. */
const IMPORTABLE = new Set(["equipment", "rooms", "buildings", "campuses", "staff", "school_classes", "students", "schools", "wards"]);

/** Menu bánh răng của bảng: làm mới, chọn cột, nhập và xuất dữ liệu. */
export function DataTableMoreActions<TData extends BaseRecord>({
  table,
  className,
  extraItems,
}: {
  table: UseTableReturnType<TData, HttpError>;
  className?: string;
  /** Các mục riêng của màn, đứng đầu menu. */
  extraItems?: ReactNode;
}) {
  const t = useTranslate();
  const { tableQuery } = table.refineCore;
  // Mục Nhập dữ liệu chỉ hiện ở màn có dữ liệu nhập được và khi tài khoản vào được màn Nhập dữ liệu đầu vào.
  const go = useGo();
  const { resource } = useResourceParams();
  const mayImport = useCan({ resource: "data_imports", action: "list" }).data?.can ?? false;
  const importable = mayImport && IMPORTABLE.has(resource?.name ?? "");
  const { exportPage, exportAll, isLoading } = useTableExport(table);
  // Đổi key để bánh răng quay lại từ đầu mỗi lần bấm.
  const [spin, setSpin] = useState(0);
  // Các cột bật tắt được trong menu này.
  const columns = table.reactTable.getAllLeafColumns().filter((column) => column.getCanHide() && column.id !== "actions" && column.id !== "select");
  const hidden = columns.filter((column) => !column.getIsVisible()).length;
  const columnsKey = useColumnsKey(table);

  return (
    <DropdownMenu onOpenChange={(open) => open && setSpin((n) => n + 1)}>
      <Tooltip>
        <TooltipTrigger asChild>
          <DropdownMenuTrigger asChild>
            <Button
              type="button"
              variant="outline"
              size="icon"
              aria-label={t("buttons.moreActions", "Thao tác khác")}
              className={className}
            >
              {isLoading || tableQuery.isFetching ? (
                <Loader2Icon className="animate-spin" />
              ) : (
                <SettingsIcon
                  key={spin}
                  className={cn(spin > 0 && "animate-[spin_0.6s_ease-in-out_1]")}
                />
              )}
            </Button>
          </DropdownMenuTrigger>
        </TooltipTrigger>
        <TooltipContent>{t("buttons.moreActions", "Thao tác khác")}</TooltipContent>
      </Tooltip>
      <DropdownMenuContent align="end" className="w-56">
        {extraItems ? (
          <>
            {extraItems}
            <DropdownMenuSeparator />
          </>
        ) : null}
        <DropdownMenuItem onSelect={() => void tableQuery.refetch()}>
          <RefreshCwIcon />
          {t("buttons.refresh", "Làm mới")}
        </DropdownMenuItem>
        {columns.length ? (
          <DropdownMenuSub>
            <DropdownMenuSubTrigger className="gap-2 [&_svg]:size-4 [&_svg]:text-muted-foreground">
              <Columns3Icon />
              {t("buttons.columns", "Columns")}
              {hidden > 0 ? (
                <span className="text-muted-foreground ms-auto text-xs tabular-nums">{columns.length - hidden}/{columns.length}</span>
              ) : null}
            </DropdownMenuSubTrigger>
            <DropdownMenuSubContent className="max-h-80 w-52 overflow-y-auto">
              {columns.map((column) => (
                <DropdownMenuCheckboxItem
                  key={column.id}
                  checked={column.getIsVisible()}
                  // Giữ menu mở để tích được nhiều cột liên tiếp.
                  onSelect={(event) => event.preventDefault()}
                  onCheckedChange={(value) => { column.toggleVisibility(!!value); writeColumnPrefs(columnsKey, { [column.id]: !!value }); }}
                >
                  <span className="truncate">{columnLabel(column)}</span>
                </DropdownMenuCheckboxItem>
              ))}
              {hidden > 0 ? (
                <>
                  <DropdownMenuSeparator />
                  <DropdownMenuItem onSelect={(event) => { event.preventDefault(); columns.forEach((column) => column.toggleVisibility(true)); writeColumnPrefs(columnsKey, Object.fromEntries(columns.map((column) => [column.id, true]))); }}>
                    {t("buttons.showAll", "Show all")}
                  </DropdownMenuItem>
                </>
              ) : null}
            </DropdownMenuSubContent>
          </DropdownMenuSub>
        ) : null}
        {importable ? (
          <DropdownMenuItem onSelect={() => go({ to: "/data-imports" })}>
            <UploadIcon />
            {t("buttons.importExcel", "Nhập Excel")}
          </DropdownMenuItem>
        ) : null}
        <DropdownMenuSub>
          <DropdownMenuSubTrigger className="gap-2 [&_svg]:size-4 [&_svg]:text-muted-foreground">
            <DatabaseIcon />
            {t("buttons.exportExcel", "Xuất Excel")}
          </DropdownMenuSubTrigger>
          <DropdownMenuSubContent className="w-44">
            <DropdownMenuItem onSelect={exportPage}>
              <FileSpreadsheetIcon />
              {t("buttons.export.page", "Trang này")}
            </DropdownMenuItem>
            <DropdownMenuItem disabled={isLoading} onSelect={exportAll}>
              <DownloadIcon />
              {t("buttons.export.all", "Tất cả")}
            </DropdownMenuItem>
          </DropdownMenuSubContent>
        </DropdownMenuSub>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

DataTableMoreActions.displayName = "DataTableMoreActions";
DataTableRefresh.displayName = "DataTableRefresh";
DataTableColumnToggle.displayName = "DataTableColumnToggle";
DataTableExport.displayName = "DataTableExport";
