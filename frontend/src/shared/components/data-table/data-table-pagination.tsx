"use client";

import {
  ChevronLeft,
  ChevronRight,
  ChevronsLeft,
  ChevronsRight,
} from "lucide-react";
import { useMemo } from "react";
import { useTranslate } from "@refinedev/core";

import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/shared/ui/select";
import { Button } from "@/shared/ui/button";
import { cn } from "@/shared/lib/utils";

type DataTablePaginationProps = {
  currentPage: number;
  pageCount: number;
  setCurrentPage: (page: number) => void;
  pageSize: number;
  setPageSize: (size: number) => void;
  total?: number;
  /** Nhãn của ô chọn cỡ trang khi một dòng không phải một bản ghi, ví dụ "Số phòng mỗi trang". */
  pageSizeLabel?: string;
  /** Dùng cho khung hẹp: bỏ ô số dòng mỗi trang và nút về trang đầu, trang cuối. */
  compact?: boolean;
};

export function DataTablePagination({
  currentPage,
  pageCount,
  setCurrentPage,
  pageSize,
  setPageSize,
  total,
  pageSizeLabel,
  compact,
}: DataTablePaginationProps) {
  const t = useTranslate();
  const pageSizeOptions = useMemo(() => {
    const baseOptions = [10, 20, 30, 40, 50];
    const optionsSet = new Set(baseOptions);

    if (!optionsSet.has(pageSize)) {
      optionsSet.add(pageSize);
    }

    return Array.from(optionsSet).sort((a, b) => a - b);
  }, [pageSize]);

  return (
    <div
      className={cn(
        "flex",
        "items-center",
        "justify-between",
        "flex-wrap",
        "w-full",
        "gap-2"
      )}
    >
      {/* Hiện khoảng dòng đang xem, ví dụ 61 đến 80 trên 137. Trang cuối bị chặn ở tổng số dòng. */}
      <div
        className={cn(
          "flex-1",
          "text-sm",
          "text-muted-foreground",
          "tabular-nums",
          "whitespace-nowrap"
        )}
      >
        {typeof total === "number" ? (
          total === 0 ? (
            t("table.pagination.noRows", "No rows")
          ) : (
            <>
              {t("table.pagination.showing", "Showing")}{" "}
              <span className="text-foreground font-medium">
                {(currentPage - 1) * pageSize + 1}&ndash;
                {Math.min(currentPage * pageSize, total)}
              </span>{" "}
              /{" "}
              <span className="text-foreground font-medium">{total}</span>
            </>
          )
        ) : null}
      </div>
      <div className={cn("flex", "items-center", "flex-wrap", "gap-2")}>
        <div className={cn("flex", "items-center", "gap-2", compact && "hidden")}>
          <span className={cn("text-sm", "text-muted-foreground")}>
            {pageSizeLabel ?? t("table.pagination.rowsPerPage", "Rows per page")}
          </span>
          <Select
            value={`${pageSize}`}
            onValueChange={(v) => setPageSize(Number(v))}
          >
            {/* Ô rộng theo chữ, không đặt bề rộng cố định để máy dùng cỡ chữ lớn không bị cắt số. */}
            <SelectTrigger size="sm" className={cn("w-auto min-w-[4.5rem] shrink-0 rounded-full",
              "*:data-[slot=select-value]:overflow-visible *:data-[slot=select-value]:text-clip")}>
              <SelectValue placeholder={pageSize} />
            </SelectTrigger>
            <SelectContent side="top">
              {pageSizeOptions.map((size) => (
                <SelectItem key={size} value={`${size}`}>
                  {size}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
        <div className={cn("flex", "items-center", "flex-wrap", "gap-2")}>
          <div
            className={cn(
              "flex",
              "items-center",
              "justify-center",
              "text-sm",
              "font-medium",
              "tabular-nums",
              "whitespace-nowrap"
            )}
          >
            {t("table.pagination.page", { current: currentPage, total: pageCount }, `Page ${currentPage} of ${pageCount}`)}
          </div>
          <div className={cn("flex", "items-center", "gap-2")}>
            <Button
              variant="outline"
              size="icon-sm"
              className={cn("hidden", !compact && "lg:flex")}
              onClick={() => setCurrentPage(1)}
              disabled={currentPage === 1}
              aria-label={t("table.pagination.first", "Go to first page")}
            >
              <ChevronsLeft />
            </Button>
            <Button
              variant="outline"
              size="icon-sm"
              onClick={() => setCurrentPage(currentPage - 1)}
              disabled={currentPage === 1}
              aria-label={t("table.pagination.previous", "Go to previous page")}
            >
              <ChevronLeft />
            </Button>
            <Button
              variant="outline"
              size="icon-sm"
              onClick={() => setCurrentPage(currentPage + 1)}
              disabled={currentPage === pageCount}
              aria-label={t("table.pagination.next", "Go to next page")}
            >
              <ChevronRight />
            </Button>
            <Button
              variant="outline"
              size="icon-sm"
              className={cn("hidden", !compact && "lg:flex")}
              onClick={() => setCurrentPage(pageCount)}
              disabled={currentPage === pageCount}
              aria-label={t("table.pagination.last", "Go to last page")}
            >
              <ChevronsRight />
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
}

DataTablePagination.displayName = "DataTablePagination";
