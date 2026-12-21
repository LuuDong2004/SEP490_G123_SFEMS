"use client";

import type { HttpError, BaseRecord } from "@refinedev/core";
import { useNavigation, useResourceParams, useTranslate } from "@refinedev/core";
import type { UseTableReturnType } from "@refinedev/react-table";
import type { Column, Row, RowData } from "@tanstack/react-table";
import { flexRender } from "@tanstack/react-table";
import {
  ArrowDown,
  ArrowUp,
  ChevronsUpDown,
  Inbox,
  SearchX,
} from "lucide-react";
import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from "react";

import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/shared/ui/table";
import { DataTablePagination } from "@/shared/components/data-table/data-table-pagination";
import { Skeleton } from "@/shared/ui/skeleton";
import { LIFT_ROW } from "@/shared/lib/row-lift";
import { HelpHint } from "@/shared/components/form/help-hint";
import { cn } from "@/shared/lib/utils";
import { isScopedResource } from "@/shared/api/session";
import { readColumnPrefs, useColumnsKey } from "@/shared/components/data-table/column-prefs";
import { useInListView } from "@/shared/components/views/list-view";
import { useFillHeight } from "@/shared/hooks/use-fill-height";
import { useRemainingHeight } from "@/shared/components/data-table/table-empty";
import { TAB_HINT } from "@/shared/lib/tab-style";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

/**
 * `defaultColumn` cho bảng cho kéo giãn cột. TanStack mặc định mọi cột đều kéo được, giá trị này đảo lại:
 * chỉ cột khai `enableResizing: true` mới kéo được. Phải đi cùng `enableColumnResizing: true` của bảng.
 */
export const RESIZABLE_COLUMN_DEFAULTS = {
  enableResizing: false,
  minSize: 80,
  maxSize: 900,
};

/**
 * Bề rộng cột thao tác chứa `buttons` nút `icon-sm`: lề ô 6, mỗi nút 8, khe giữa hai nút 1, tổng là 9n + 5 đơn vị.
 * Đơn vị lấy theo mật độ rộng nhất (4.6px) vì `size` là số cố định, không đổi theo mật độ hiển thị.
 * Trả cả `minSize` vì `RESIZABLE_COLUMN_DEFAULTS` chặn dưới ở 80px.
 */
export function actionsColumnWidth(buttons: number) {
  const SPACIOUS_UNIT = 4.6;
  // Cộng 1px để bù sai số làm tròn, thiếu thì nút cuối bị cắt.
  const width = Math.ceil(SPACIOUS_UNIT * (9 * buttons + 5)) + 1;

  return { size: width, minSize: width };
}

type DataTableProps<TData extends BaseRecord> = {
  table: UseTableReturnType<TData, HttpError>;
  /** Thanh công cụ và chip lọc, vẽ trong cùng khung thẻ, phía trên hàng tiêu đề cột. */
  toolbar?: ReactNode;
  /**
   * Bảng đang bị thu hẹp bởi bộ lọc không nằm trong `refineCore.filters` (cây lọc bên trái). Không báo thì lúc rỗng
   * bảng hiện câu "không có dữ liệu trong phạm vi của bạn" như bị chặn quyền.
   */
  externallyFiltered?: boolean;
  /**
   * Lấp đầy chiều cao khối cha, thân bảng cuộn bên trong. Khối cha phải có chiều cao xác định (xem `useFillHeight`).
   * Không khai thì bảng của màn danh sách tự cao kín cửa sổ, `false` thì bảng cao theo số dòng.
   */
  fill?: boolean;
  /** Câu riêng khi bảng trống, thay cho câu chung "Chưa có dữ liệu". */
  empty?: { title: string; description?: string; filteredTitle?: string; filteredDescription?: string };
  /**
   * Bấm một dòng. Mặc định mở trang chi tiết của resource nếu có. Màn xem chi tiết bằng hộp thoại thì truyền
   * hàm riêng.
   */
  onRowDoubleClick?: (record: TData) => void;
  /**
   * Vẽ phần thân bằng thứ khác thay cho bảng, ví dụ dạng khối. Bộ lọc, khung thẻ và phân trang vẫn của `DataTable`.
   * Nhận các dòng của trang hiện tại, đã lọc và sắp xếp.
   */
  renderBody?: (rows: TData[]) => ReactNode;
  /** Class thêm cho từng dòng theo bản ghi, ví dụ làm nổi phiếu nháp hoặc làm mờ phiếu đã huỷ. */
  rowClassName?: (record: TData) => string | undefined;
  /** Dòng nổi lên khi rê chuột, mặc định bật. */
  liftRows?: boolean;
  /** Bấm chuột phải lên một dòng. Có hàm này thì menu của trình duyệt không hiện. */
  onRowContextMenu?: (record: TData, event: React.MouseEvent, row: Row<TData>) => void;
  /** Đang chọn nhiều: bấm dòng là tích hoặc bỏ tích, không mở chi tiết. */
  rowClickSelects?: boolean;
};


/** Bề rộng các thanh xương lúc đang tải. */
const SKELETON_WIDTHS = ["72%", "48%", "86%", "60%", "38%", "66%", "54%"];

export function DataTable<TData extends BaseRecord>({
  table,
  toolbar,
  onRowDoubleClick,
  renderBody,
  rowClassName,
  liftRows = true,
  externallyFiltered,
  fill: fillProp,
  empty,
  onRowContextMenu,
  rowClickSelects,
}: DataTableProps<TData>) {
  const autoFill = useInListView() && fillProp === undefined;
  const fillBox = useFillHeight();
  const measure = fillBox.ref;
  const autoRef = useCallback((el: HTMLElement | null) => measure(el?.closest("[data-slot=dialog-content]") ? null : el), [measure]);
  const fill = fillProp || (autoFill && fillBox.height != null);
  const { resource: currentResource, identifier: currentIdentifier } = useResourceParams();
  const { show, showUrl } = useNavigation();
  const canOpen = !!onRowDoubleClick || !!currentResource?.show;
  const openRecord = (record: TData, newTab = false) => {
    if (onRowDoubleClick) {
      onRowDoubleClick(record);
    } else if (currentResource?.show && record?.id != null) {
      const name = currentIdentifier ?? currentResource.name;
      if (newTab) window.open(showUrl(name, record.id), "_blank");
      else show(name, record.id);
    }
  };
  const {
    reactTable: { getHeaderGroups, getRowModel, getTotalSize },
    refineCore: {
      tableQuery,
      currentPage,
      setCurrentPage,
      pageCount,
      pageSize,
      setPageSize,
    },
  } = table;
  const t = useTranslate();

  // Chỉ lấy cột đang hiện, nếu không dòng xương và `colSpan` của dòng trống sẽ lệch số cột.
  const leafColumns = table.reactTable.getVisibleLeafColumns();
  // Chia phần bề rộng dư theo tỷ lệ cỡ cột. Cột hẹp (từ 100px trở xuống), cột ghim và cột `meta.fixed` giữ nguyên,
  // cột `meta.fill` nhận gấp đôi. Đo bằng ResizeObserver rồi tính ra px vì Chrome coi `calc()` có % trên ô bảng là
  // `auto`.
  const [boxW, setBoxW] = useState(0);
  const spread = useMemo(() => {
    const weight = (c: Column<TData>) => {
      const meta = c.columnDef.meta as { fill?: boolean; fixed?: boolean } | undefined;
      return c.getSize() <= 100 || c.getIsPinned() || meta?.fixed ? 0 : c.getSize() * (meta?.fill ? 2 : 1);
    };
    const all = leafColumns.reduce((s, c) => s + weight(c), 0);
    const total = leafColumns.reduce((s, c) => s + c.getSize(), 0);
    const extra = Math.max(0, boxW - total);
    return {
      table: Math.max(total, boxW),
      width: new Map(leafColumns.map((c) => [c.id, Math.floor(c.getSize() + (all ? (extra * weight(c)) / all : 0))])),
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [boxW, leafColumns.map((c) => `${c.id}:${c.getSize()}:${c.getIsPinned()}`).join("|")]);

  // Áp lại các cột người dùng đã bật, tắt trước đó (xem `column-prefs.ts`).
  const columnsKey = useColumnsKey(table);
  const restored = useRef<string | null>(null);
  const setColumnVisibility = table.reactTable.setColumnVisibility;
  useEffect(() => {
    if (restored.current === columnsKey) return;
    restored.current = columnsKey;
    const prefs = readColumnPrefs(columnsKey);
    if (Object.keys(prefs).length) setColumnVisibility((prev) => ({ ...prev, ...prefs }));
  }, [columnsKey, setColumnVisibility]);
  const isLoading = tableQuery.isLoading;

  // TanStack mặc định cột nào cũng kéo được, nên phải xét theo tuỳ chọn của bảng.
  const canResizeColumns = table.reactTable.options.enableColumnResizing === true;
  const columnSizing = table.reactTable.getState().columnSizing;
  const isResizing = Boolean(
    table.reactTable.getState().columnSizingInfo.isResizingColumn
  );

  const tableContainerRef = useRef<HTMLDivElement>(null);
  const tableRef = useRef<HTMLTableElement>(null);
  const [isOverflowing, setIsOverflowing] = useState({
    horizontal: false,
    vertical: false,
  });

  // Đo phần nhìn thấy của vùng cuộn. Đo cả khung thì dính bề rộng thanh cuộn dọc và sinh thanh cuộn ngang thừa.
  const scrollRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const box = tableContainerRef.current;
    if (!box) return;
    const measure = () => {
      const s = scrollRef.current;
      const w = s && getComputedStyle(s).display !== "contents" ? s.clientWidth : box.clientWidth;
      setBoxW(Math.floor(w));
    };
    measure();
    const ro = new ResizeObserver(measure);
    ro.observe(box);
    if (scrollRef.current) ro.observe(scrollRef.current);
    return () => ro.disconnect();
  }, [fill]);

  useEffect(() => {
    const checkOverflow = () => {
      if (tableRef.current && tableContainerRef.current) {
        const table = tableRef.current;
        const container = tableContainerRef.current;

        const horizontalOverflow = table.offsetWidth > container.clientWidth;
        const verticalOverflow = table.offsetHeight > container.clientHeight;

        setIsOverflowing({
          horizontal: horizontalOverflow,
          vertical: verticalOverflow,
        });
      }
    };

    checkOverflow();

    window.addEventListener("resize", checkOverflow);

    const timeoutId = setTimeout(checkOverflow, 100);

    return () => {
      window.removeEventListener("resize", checkOverflow);
      clearTimeout(timeoutId);
    };
    // Có `columnSizing` để kéo giãn cột cũng đo lại, bóng của cột ghim cần giá trị này.
  }, [tableQuery.data?.data, pageSize, columnSizing]);

  return (
    <div ref={autoFill ? autoRef : undefined} style={autoFill ? { height: fillBox.height } : undefined}
      // `flex-1` đặt `flex-basis: 0%` nên đè mất `height`, vì vậy không dùng khi đã tự đo chiều cao.
      className={cn("flex", "flex-col", autoFill && fillBox.height != null ? "shrink-0" : "flex-1", "gap-4", fill && "min-h-0", "print:!h-auto")}>
      <div
        ref={tableContainerRef}
        className={cn(
          fill && "flex min-h-0 flex-1 flex-col",
          "overflow-hidden",
          "rounded-lg",
          "border",
          "border-border",
          "bg-card",
          "shadow-e1"
        )}
      >
        {toolbar && (
          // `px-3` bằng lề của ô bảng để ô tìm thẳng hàng với cột đầu.
          <div className="shrink-0 space-y-3 border-b border-border px-3 py-3">
            {toolbar}
          </div>
        )}

        {renderBody ? (
          <div className={fill ? "scrollbar-fade min-h-0 flex-1 overflow-auto" : "contents"}>
            {isLoading ? (
              <div className="space-y-2 p-3">
                <Skeleton className="h-24 w-full" />
                <Skeleton className="h-24 w-full" />
              </div>
            ) : (
              renderBody(getRowModel().rows.map((r) => r.original))
            )}
          </div>
        ) : (
        <div ref={scrollRef} className={fill ? "scrollbar-fade min-h-0 flex-1 overflow-auto print:overflow-visible [&>[data-slot=table-container]]:overflow-visible [&_tbody_tr:last-child]:border-b" : "contents"}>
        <Table
          ref={tableRef}
          // `minWidth` để bảng luôn kín thẻ khi tổng cỡ cột nhỏ hơn khung. Lớn hơn thì cuộn ngang.
          style={{
            tableLayout: "fixed",
            width: spread.table ? spread.table : canResizeColumns ? getTotalSize() : "100%",
            minWidth: "100%",
          }}
          className={cn(isResizing && "select-none")}
        >
          <TableHeader sticky={fill}>
            {getHeaderGroups().map((headerGroup) => (
              <TableRow key={headerGroup.id}>
                {headerGroup.headers.map((header) => {
                  const isPlaceholder = header.isPlaceholder;

                  // Chỉ cột khai `enableSorting: true` mới có nút sắp xếp, vì API chỉ sắp theo các thuộc tính nó
                  // biết và bỏ qua thuộc tính lạ.
                  const sortable =
                    !isPlaceholder &&
                    header.column.columnDef.enableSorting === true &&
                    header.column.getCanSort();
                  const sorted = header.column.getIsSorted();
                  // Dấu "?" phải nằm ngoài nút sắp xếp vì nút lồng trong nút là HTML sai.
                  const hint = header.column.columnDef.meta?.hint;

                  return (
                    <TableHead
                      key={header.id}
                      aria-sort={
                        !sortable
                          ? undefined
                          : sorted === "asc"
                          ? "ascending"
                          : sorted === "desc"
                          ? "descending"
                          : "none"
                      }
                      style={{
                        ...getCommonStyles({
                          column: header.column,
                          isOverflowing: isOverflowing,
                          spread,
                        }),
                      }}
                      className={cn(getPinnedClasses({ column: header.column }), header.column.columnDef.meta?.numeric && "pe-6 text-right")}
                    >
                      <div className={cn("flex max-w-full items-center gap-1", header.column.columnDef.meta?.numeric && "justify-end")}>
                      {isPlaceholder ? null : sortable ? (
                        // Giữ được Shift và bấm để sắp nhiều cột, và vòng tăng, giảm, bỏ.
                        <button
                          type="button"
                          onClick={header.column.getToggleSortingHandler()}
                          className={cn(
                            "group/sort -mx-1 flex max-w-full min-w-0 items-center gap-1",
                            "rounded -my-0.5 px-1 py-1 text-inherit",
                            // Preflight xoá `text-transform` trên `button` nên phải đặt lại `text-overline`.
                            "text-overline",
                            "transition-colors hover:text-foreground",
                            "focus-visible:outline-none focus-visible:ring-2",
                            "focus-visible:ring-ring/50",
                            sorted && "text-foreground"
                          )}
                        >
                          <TruncateTip>
                            {flexRender(
                              header.column.columnDef.header,
                              header.getContext()
                            )}
                          </TruncateTip>
                          <SortIndicator sorted={sorted} />
                        </button>
                      ) : (
                        <div className={cn("flex", "min-w-0", "items-center", "gap-1")}>
                          <TruncateTip>
                            {flexRender(
                              header.column.columnDef.header,
                              header.getContext()
                            )}
                          </TruncateTip>
                        </div>
                      )}
                      {hint && !isPlaceholder ? <HelpHint>{hint}</HelpHint> : null}
                      </div>

                      {canResizeColumns && header.column.getCanResize() && (
                        <div
                          role="separator"
                          aria-orientation="vertical"
                          aria-label={t("table.resizeColumn", { column: header.column.id }, `Resize column ${header.column.id}`)}
                          onMouseDown={header.getResizeHandler()}
                          onTouchStart={header.getResizeHandler()}
                          // Thả chuột sau khi kéo giãn không được tính là bấm sắp xếp.
                          onClick={(event) => event.stopPropagation()}
                          onDoubleClick={() => header.column.resetSize()}
                          className={cn(
                            "absolute inset-y-0 -right-1 z-20 flex w-2 touch-none",
                            "cursor-col-resize select-none items-center justify-center",
                            // Vùng bắt chuột rộng 8px, vạch hiện ra chỉ 2px.
                            "after:h-1/2 after:w-0.5 after:rounded-full",
                            "after:bg-transparent after:transition-colors",
                            "hover:after:bg-primary/60",
                            header.column.getIsResizing() &&
                              "after:bg-primary after:h-full"
                          )}
                        />
                      )}
                    </TableHead>
                  );
                })}
              </TableRow>
            ))}
          </TableHeader>
          <TableBody className="relative">
            {isLoading ? (
              // Dòng xương lúc đang tải, hiện lần lượt từ trên xuống.
              Array.from({ length: Math.min(pageSize < 1 ? 1 : pageSize, 12) }).map((_, rowIndex) => (
                <TableRow key={`skeleton-row-${rowIndex}`} aria-hidden="true"
                  className="animate-skeleton-in hover:bg-transparent" style={{ animationDelay: `${rowIndex * 45}ms` }}>
                  {leafColumns.map((column, colIndex) => (
                    <TableCell
                      key={`skeleton-cell-${rowIndex}-${column.id}`}
                      style={{ ...getCommonStyles({ column, isOverflowing: isOverflowing, spread }) }}
                      className={cn("truncate", getPinnedClasses({ column }))}
                    >
                      <div className="flex h-8 items-center">
                        {column.id === "actions" ? (
                          <Skeleton className="ms-auto size-6 rounded-full" />
                        ) : (
                          <Skeleton className="h-3.5 rounded-full" style={{ width: SKELETON_WIDTHS[(rowIndex * 3 + colIndex) % SKELETON_WIDTHS.length] }} />
                        )}
                      </div>
                    </TableCell>
                  ))}
                </TableRow>
              ))
            ) : getRowModel().rows?.length ? (
              getRowModel().rows.map((row) => {
                return (
                  <TableRow
                    key={row.original?.id ?? row.id}
                    data-state={row.getIsSelected() && "selected"}
                    className={cn("group/row", canOpen ? "cursor-pointer" : "cursor-default", liftRows && LIFT_ROW, rowClassName?.(row.original))}
                    onContextMenu={onRowContextMenu ? (e) => {
                      e.preventDefault();
                      onRowContextMenu(row.original, e, row);
                    } : undefined}
                    onClick={(e) => {
                      if (rowClickSelects) {
                        if ((e.target as HTMLElement).closest("button, a, input, [role=checkbox]")) return;
                        row.toggleSelected();
                        return;
                      }
                      // Bấm một lần là mở chi tiết, Ctrl hoặc Cmd thì mở tab mới. Không mở khi bấm vào nút, ô
                      // nhập, liên kết trong dòng hoặc khi đang bôi đen chữ.
                      if (!canOpen) return;
                      if ((e.target as HTMLElement).closest("button, a, input, textarea, select, label, [role=checkbox], [role=menuitem], [data-no-row-open]")) return;
                      if (window.getSelection()?.toString()) return;
                      openRecord(row.original, e.ctrlKey || e.metaKey);
                    }}
                  >
                    {row.getVisibleCells().map((cell) => {
                      return (
                        <TableCell
                          key={cell.id}
                          style={{
                            ...getCommonStyles({
                              column: cell.column,
                              isOverflowing: isOverflowing,
                              spread,
                            }),
                          }}
                          className={cn(getPinnedClasses({ column: cell.column }), cell.column.columnDef.meta?.numeric && "pe-6 text-right")}
                        >
                          {/* `truncate` ở khối bọc chỉ cắt được chữ là con trực tiếp. Ô có hai dòng (tên
                              trên, mã dưới) là khối flex nên phải đặt thêm cho các phần tử con. */}
                          <div className="min-w-0 truncate [&>div]:min-w-0 [&>div>span]:truncate">
                            {flexRender(
                              cell.column.columnDef.cell,
                              cell.getContext()
                            )}
                          </div>
                        </TableCell>
                      );
                    })}
                  </TableRow>
                );
              })
            ) : (
              <DataTableNoData
                isOverflowing={isOverflowing}
                columnsLength={leafColumns.length}
                filtered={externallyFiltered || (table.refineCore.filters?.length ?? 0) > 0}
              empty={empty}
              />
            )}
          </TableBody>
        </Table>
        </div>
        )}

        {!isLoading && getRowModel().rows?.length > 0 && (
          <div
            data-print="hide"
            className={cn("shrink-0 border-t border-border px-3 py-1.5")}
          >
            <DataTablePagination
              currentPage={currentPage}
              pageCount={pageCount}
              setCurrentPage={setCurrentPage}
              pageSize={pageSize}
              setPageSize={setPageSize}
              total={tableQuery.data?.total}
            />
          </div>
        )}
      </div>
    </div>
  );
}

/** Dấu sắp xếp của cột, vẽ mờ khi chưa sắp để người dùng biết cột bấm được. */
function SortIndicator({ sorted }: { sorted: false | "asc" | "desc" }) {
  if (sorted === "asc") {
    return <ArrowUp className="text-primary size-3 shrink-0" />;
  }
  if (sorted === "desc") {
    return <ArrowDown className="text-primary size-3 shrink-0" />;
  }
  return (
    <ChevronsUpDown
      className={cn(
        "size-3 shrink-0 opacity-35 transition-opacity",
        "group-hover/sort:opacity-80"
      )}
    />
  );
}

function DataTableNoData({
  isOverflowing,
  columnsLength,
  filtered,
  empty,
}: {
  empty?: { title: string; description?: string; filteredTitle?: string; filteredDescription?: string };
  isOverflowing: { horizontal: boolean; vertical: boolean };
  columnsLength: number;
  /** Đang có bộ lọc: ô tìm, lọc nâng cao hoặc cây bên trái. */
  filtered: boolean;
}) {
  // Tài khoản bị giới hạn phạm vi thì câu báo trống nói rõ là do phạm vi dữ liệu, không phải hệ thống chưa có dữ
  // liệu.
  const { resource } = useResourceParams();
  // Đang lọc mà rỗng thì lý do là bộ lọc, không phải phạm vi dữ liệu.
  const scoped = !filtered && isScopedResource(resource?.name);
  const t = useTranslate();
  // Dòng trống cao kín phần còn lại của khung.
  const [cellRef, height] = useRemainingHeight();

  return (
    <TableRow className="hover:bg-transparent !border-b-0">
      <TableCell
        ref={cellRef}
        colSpan={columnsLength}
        className={cn("relative", "text-center")}
        style={{ height: height ?? 490 }}
      >
        <div
          className={cn(
            "absolute",
            "inset-0",
            "flex",
            "flex-col",
            "items-center",
            "justify-center",
            "gap-2",
            "bg-card"
          )}
          style={{
            position: isOverflowing.horizontal ? "sticky" : "absolute",
            left: "50%",
            transform: "translateX(-50%)",
            zIndex: isOverflowing.horizontal ? 2 : 1,
            width: isOverflowing.horizontal ? "fit-content" : "100%",
            minWidth: "300px",
          }}
        >
          <span
            className={cn(
              "mb-1 flex size-14 items-center justify-center rounded-full",
              "bg-accent text-muted-foreground [&_svg]:size-6"
            )}
          >
            {filtered ? <SearchX /> : <Inbox />}
          </span>
          {/* Tiêu đề có thể chứa từ khoá đang tìm, chữ dài liền phải xuống dòng và cắt ở dòng thứ hai. */}
          <div className={cn("text-base", "font-semibold", "text-foreground", "line-clamp-2 max-w-xl [overflow-wrap:anywhere]")}>
            {filtered
              ? (empty?.filteredTitle ?? t("table.empty.filteredTitle", "Nothing matches the current filters"))
              : scoped
                ? t("table.empty.scopedTitle", "Nothing in your data scope")
                : (empty?.title ?? t("table.empty.title", "No records yet"))}
          </div>
          <div className={cn("max-w-sm", "text-sm", "text-muted-foreground", "[overflow-wrap:anywhere]")}>
            {filtered
              ? (empty?.filteredDescription ?? t("table.empty.filteredDescription", "Clear or change the filters to see more rows."))
              : scoped
              ? t("table.empty.scopedDescription", "You can open this resource, but no rows fall within the scope your roles grant.")
              : empty ? empty.description : t("table.empty.description", "This table is empty for the time being.")}
          </div>
        </div>
      </TableCell>
    </TableRow>
  );
}

export function getCommonStyles<TData>({
  column,
  isOverflowing,
  spread,
}: {
  column: Column<TData>;
  /**
   * Bề rộng px của từng cột sau khi chia phần dư (`spread` trong `DataTable`). Không có thì cột `meta.fill`
   * nhận hết.
   */
  spread?: { table: number; width: Map<string, number> };
  isOverflowing: {
    horizontal: boolean;
    vertical: boolean;
  };
}): React.CSSProperties {
  const isPinned = column.getIsPinned();
  const isLastLeftPinnedColumn =
    isPinned === "left" && column.getIsLastColumn("left");
  const isFirstRightPinnedColumn =
    isPinned === "right" && column.getIsFirstColumn("right");

  return {
    // Bóng mờ chỉ hiện khi có phần bảng trượt bên dưới cột ghim.
    boxShadow:
      isOverflowing.horizontal && isLastLeftPinnedColumn
        ? "6px 0 8px -6px oklch(0 0 0 / 0.12)"
        : isOverflowing.horizontal && isFirstRightPinnedColumn
        ? "-6px 0 8px -6px oklch(0 0 0 / 0.12)"
        : undefined,
    // Không xét `isOverflowing` ở đây: giá trị đó chỉ đo lại khi cửa sổ đổi cỡ hoặc dữ liệu đổi, nên thu gọn thanh
    // bên là sai và cột ghim mất tác dụng. `sticky` khi bảng không tràn thì giống `relative`.
    left: isPinned === "left" ? `${column.getStart("left")}px` : undefined,
    right: isPinned === "right" ? `${column.getAfter("right")}px` : undefined,
    opacity: 1,
    position: isPinned ? "sticky" : "relative",
    // Nền của ô ghim đặt bằng class ở `getPinnedClasses`, vì nền inline sẽ đè màu khi rê chuột và khi chọn dòng.
    borderTopRightRadius:
      isOverflowing.horizontal && isPinned === "right"
        ? "var(--radius)"
        : undefined,
    borderBottomRightRadius:
      isOverflowing.horizontal && isPinned === "right"
        ? "var(--radius)"
        : undefined,
    borderTopLeftRadius:
      isOverflowing.horizontal && isPinned === "left"
        ? "var(--radius)"
        : undefined,
    borderBottomLeftRadius:
      isOverflowing.horizontal && isPinned === "left"
        ? "var(--radius)"
        : undefined,
    // Không có `spread` thì cột `meta.fill` để trống width nên nhận hết phần dư, các cột khác giữ đúng cỡ.
    width: spread?.table
      ? spread.width.get(column.id) ?? column.getSize()
      : column.columnDef.meta?.fill ? undefined : column.getSize(),
    zIndex: isPinned ? 1 : 0,
  };
}

/**
 * Class của ô ghim. Nền phải đục để che các ô trượt bên dưới, và là `bg-card` cho khớp nền thẻ.
 * Ô đục che mất màu của `<tr>` nên phải nhắc lại màu rê chuột và màu đang chọn qua `group/row`.
 */
export function getPinnedClasses<TData>({
  column,
}: {
  column: Column<TData>;
}): string | undefined {
  if (!column.getIsPinned()) return undefined;

  return cn(
    "bg-card",
    // Ô tiêu đề ghim giữ màu nền của hàng tiêu đề.
    "[&[data-slot=table-head]]:bg-table-head",
    // Pha màu nhấn lên nền thẻ thay vì dùng màu trong suốt, nếu không chữ của các ô bên dưới lộ qua.
    "group-hover/row:bg-[color-mix(in_srgb,var(--accent)_40%,var(--card))]",
    "group-data-[state=selected]/row:bg-[color-mix(in_srgb,var(--accent)_60%,var(--card))]"
  );
}

DataTable.displayName = "DataTable";

declare module "@tanstack/react-table" {
  // eslint-disable-next-line @typescript-eslint/no-unused-vars
  interface ColumnMeta<TData extends RowData, TValue> {
    /** Cột nhận phần bề rộng dư của bảng. */
    fill?: boolean;
    /** Lời giải thích cột, hiện thành dấu "?" cạnh tiêu đề. */
    hint?: ReactNode;
    /** Cột số: tiêu đề và giá trị căn phải, chừa khoảng bên phải để không dính cột đứng sau. */
    numeric?: boolean;
    /**
     * Giá trị của cột trong tệp Excel, dùng khi ô trên màn là nhãn, chip hoặc đối tượng. Không có thì lấy accessor,
     * cột không có cả hai thì không vào tệp.
     */
    exportValue?: (row: TData) => unknown;
    /** `false` thì cột không vào tệp Excel dù có accessor, ví dụ STT. */
    export?: boolean;
    /** Cho phép meta riêng của từng màn. */
    [key: string]: unknown;
  }
}

/** Tiêu đề cột bị cắt khi cột hẹp, rê chuột thì hiện đủ. Chữ không bị cắt thì không hiện. */
function TruncateTip({ children }: { children: ReactNode }) {
  const ref = useRef<HTMLSpanElement>(null);
  const [open, setOpen] = useState(false);
  return (
    <Tooltip delayDuration={300} open={open}
      onOpenChange={(o) => setOpen(o && !!ref.current && ref.current.scrollWidth > ref.current.clientWidth + 1)}>
      <TooltipTrigger asChild>
        {/* `truncate` cắt theo hộp chữ nên mất dấu của chữ hoa ("SỐ PHIẾU"), `py-1 -my-1` nới hộp mà không
            đổi chiều cao hàng. */}
        <span ref={ref} className="-my-1 min-w-0 truncate py-1">{children}</span>
      </TooltipTrigger>
      <TooltipContent side="bottom" sideOffset={4} tone="light" className={TAB_HINT}>{children}</TooltipContent>
    </Tooltip>
  );
}
