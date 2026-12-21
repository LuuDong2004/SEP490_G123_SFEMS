"use client";

import { useEffect, useRef, useState } from "react";
import type { BaseRecord, CrudOperators, HttpError } from "@refinedev/core";
import { useTranslate } from "@refinedev/core";
import type { UseTableReturnType } from "@refinedev/react-table";
import type { ColumnFiltersState } from "@tanstack/react-table";
import { Search, X } from "lucide-react";

import { Input } from "@/shared/ui/input";
import { cn } from "@/shared/lib/utils";

type FilterEntry = { id: string; value: unknown; operator?: CrudOperators };

export type DataTableQuickFilterProps<TData extends BaseRecord> = {
  table: UseTableReturnType<TData, HttpError>;
  placeholder?: string;
  /**
   * Tên tham số gửi lên API. `q` là tìm toàn văn trên nhiều cột trong một lần gọi.
   * @default "q"
   */
  searchField?: string;
  /**
   * Thời gian chờ sau khi gõ rồi mới lọc, để không gọi API theo từng phím.
   * @default 400
   */
  debounceMs?: number;
  className?: string;
  /** Bấm Enter trong ô, ví dụ màn Thiết bị mở thẳng hồ sơ khi gõ đúng một mã thiết bị. */
  onEnter?: (value: string) => void;
};

export function DataTableQuickFilter<TData extends BaseRecord>({
  table,
  placeholder,
  searchField = "q",
  debounceMs = 400,
  className,
  onEnter,
}: DataTableQuickFilterProps<TData>) {
  const t = useTranslate();
  const { setColumnFilters, getState } = table.reactTable;

  // Ghi qua `columnFilters` của TanStack, không dùng `refineCore.setFilters`. `useTable` dựng lại bộ lọc từ
  // `columnFilters` mỗi lần đổi nên bộ lọc đặt thẳng vào core sẽ bị xoá.
  const entries = getState().columnFilters as unknown as FilterEntry[];
  const activeValue = entries.find((entry) => entry.id === searchField)?.value;

  // Lấy giá trị đầu từ bộ lọc hiện tại, để tải lại trang hoặc mở liên kết chia sẻ vẫn còn chữ trong ô.
  const [value, setValue] = useState(() =>
    activeValue != null ? String(activeValue) : ""
  );

  const isFirstRun = useRef(true);

  // Bộ lọc bị gỡ ở nơi khác (chip lọc, nút xoá lọc) thì ô cũng đổi theo.
  useEffect(() => {
    const next = activeValue != null ? String(activeValue) : "";
    setValue((prev) => (prev === next ? prev : next));
  }, [activeValue]);

  useEffect(() => {
    // Bỏ qua lần chạy đầu vì đặt lại bộ lọc giống cũ sẽ đưa trang về 1.
    if (isFirstRun.current) {
      isFirstRun.current = false;
      return;
    }

    const timeoutId = setTimeout(() => {
      const search = value.trim();
      const current = activeValue != null ? String(activeValue) : "";
      if (search === current) return;

      setColumnFilters((prev) => {
        const others = (prev as unknown as FilterEntry[]).filter(
          (entry) => entry.id !== searchField
        );
        return (
          search
            ? [...others, { id: searchField, operator: "contains", value: search }]
            : others
        ) as ColumnFiltersState;
      });
    }, debounceMs);

    return () => clearTimeout(timeoutId);
    // eslint-disable-next-line react-hooks/exhaustive-deps -- setters are stable
  }, [value, searchField, debounceMs]);

  return (
    // Không đặt bề rộng ở đây, hàng công cụ chứa ô quyết định.
    <div className={cn("relative", "w-full", className)}>
      <Search
        className={cn(
          "absolute",
          "left-2.5",
          "top-1/2",
          "-translate-y-1/2",
          "h-4",
          "w-4",
          "text-muted-foreground",
          "pointer-events-none"
        )}
      />
      <Input
        type="text"
        className={cn("pl-8", value && "pr-8")}
        placeholder={placeholder ?? t("table.search.placeholder", "Search by ID or title...")}
        value={value}
        onChange={(event) => setValue(event.target.value)}
        onKeyDown={onEnter ? (event) => {
          if (event.key === "Enter" && value.trim()) onEnter(value.trim());
        } : undefined}
      />
      {value && (
        <button
          type="button"
          aria-label={t("table.search.clear", "Clear search")}
          onClick={() => setValue("")}
          className={cn(
            "absolute",
            "right-2",
            "top-1/2",
            "-translate-y-1/2",
            "text-muted-foreground",
            "hover:text-foreground",
            "transition-colors",
            "cursor-pointer"
          )}
        >
          <X className={cn("h-4", "w-4")} />
        </button>
      )}
    </div>
  );
}

DataTableQuickFilter.displayName = "DataTableQuickFilter";
