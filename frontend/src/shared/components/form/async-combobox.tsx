import type { CrudFilter } from "@refinedev/core";
import { useCan, useInfiniteList, useOne } from "@refinedev/core";
import { Check, ChevronDown } from "lucide-react";
import { useEffect, useMemo, useRef, useState, type ReactNode } from "react";

import { Button } from "@/shared/ui/button";
import {
  Command,
  CommandEmpty,
  CommandInput,
  CommandItem,
  CommandList,
} from "@/shared/ui/command";
import { Popover, PopoverContent, PopoverTrigger } from "@/shared/ui/popover";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import { cn } from "@/shared/lib/utils";
import { Spinner } from "@/shared/components/spinner";
import { useInfiniteScroll } from "@/shared/hooks/use-infinite-scroll";

/**
 * Ô chọn một bản ghi từ một resource, tìm ở backend (tham số `q`) và tải thêm theo trang nên không sót dòng
 * khi danh mục dài. Bản ghi đang chọn được đọc riêng bằng `useOne` để hiện đúng tên dù chưa nằm trong trang đã tải.
 * Tài khoản không có quyền đọc danh sách thì không gọi API, tên lấy từ `fallbackLabel`.
 */

type AsyncComboboxProps<T> = {
  resource: string;
  value: number | null | undefined;
  onChange: (value: number | null) => void;
  labelOf: (item: T) => string;
  /** Nhãn dùng khi chưa đọc được bản ghi đang chọn, ví dụ tên đã có sẵn trên form. */
  fallbackLabel?: string | null;
  placeholder?: string;
  searchPlaceholder?: string;
  /** Trường dùng để sắp xếp, mặc định theo tên. */
  sortField?: string;
  /** Cho phép bỏ chọn. */
  clearable?: boolean;
  clearLabel?: string;
  disabled?: boolean;
  /** Form báo lỗi ở ô này: viền đỏ qua `aria-invalid`. */
  invalid?: boolean;
  /** Số dòng mỗi lần tải. */
  pageSize?: number;
  /** Nhận cả bản ghi vừa chọn, dùng khi ô để thêm vào một danh sách và không giữ giá trị. */
  onPick?: (item: T) => void;
  /** Nút chỉ có biểu tượng: tên đang chọn hiện khi rê chuột, đã chọn thì nút đổi viền và có chấm ở góc. */
  icon?: ReactNode;
  /** Đi cùng `icon`: hiện thêm chữ cạnh biểu tượng, như `IconFilter labeled`. */
  labeled?: boolean;
  /**
   * Mặc định khoá phần bên ngoài khi đang mở, cần khi nằm trong hộp thoại. Hàng công cụ của trang thì để `false`
   * để bấm sang nút khác có tác dụng ngay.
   */
  modal?: boolean;
  /** Lọc sẵn danh sách, ví dụ chỉ mục còn dùng (`active = true`). */
  filters?: CrudFilter[];
  /** Nút mở tự vẽ thay cho ô chọn. Phải là một phần tử nhận ref vì được bọc trong `PopoverTrigger asChild`. */
  trigger?: ReactNode;
  /** Ghim bản ghi đang chọn lên đầu danh sách, các mục còn lại nằm dưới "Đổi sang". */
  pinCurrent?: boolean;
};

/** Từ số mục này trở lên thì danh sách có ô tìm. */
const SEARCH_FROM = 10;

export function AsyncCombobox<T extends { id: number }>({
  resource,
  value,
  onChange,
  labelOf,
  fallbackLabel,
  placeholder = "Chọn...",
  searchPlaceholder = "Gõ để tìm...",
  sortField = "name",
  clearable = true,
  clearLabel = "— Không chọn —",
  disabled,
  invalid,
  pageSize = 25,
  onPick,
  icon,
  labeled,
  modal = true,
  filters: baseFilters,
  trigger,
  pinCurrent,
}: AsyncComboboxProps<T>) {
  const [open, setOpen] = useState(false);
  const [term, setTerm] = useState("");
  const [search, setSearch] = useState("");

  // Chờ 300ms sau khi gõ để không gọi API theo từng phím.
  useEffect(() => {
    const id = setTimeout(() => setSearch(term.trim()), 300);
    return () => clearTimeout(id);
  }, [term]);

  const access = useCan({ resource, action: "list" });
  const mayRead = access.data?.can ?? false;

  // Bản Refine này trả về { query, result }: dữ liệu và `hasNextPage` ở `result`, thao tác của react-query ở
  // `query`.
  const { query, result } = useInfiniteList<T>({
      resource,
      pagination: { pageSize },
      sorters: [{ field: sortField, order: "asc" }],
      filters: [...(baseFilters ?? []), ...(search ? [{ field: "q", operator: "eq" as const, value: search }] : [])],
      // Chỉ gọi khi ô đang mở, để form có nhiều ô chọn không gọi API cho mọi ô lúc mở.
      queryOptions: { enabled: mayRead && open },
    });

  const { fetchNextPage, isFetchingNextPage, isLoading } = query;
  const hasNextPage = result.hasNextPage ?? false;

  const items = useMemo(
    () =>
      (result.data?.pages ?? []).flatMap((page) => (page.data ?? []) as T[]),
    [result.data]
  );

  // Dưới 10 mục thì không cần ô tìm. Đang gõ thì vẫn giữ ô.
  const fewItems = !term && !search && !hasNextPage && items.length < SEARCH_FROM;
  const rootRef = useRef<HTMLDivElement>(null);

  // Đọc riêng bản ghi đang chọn, chỉ khi chưa có trong danh sách đã tải.
  const inList = items.some((item: T) => item.id === value);
  const { result: currentRecord } = useOne<T>({
    resource,
    id: value ?? undefined,
    queryOptions: { enabled: mayRead && value != null && !inList },
  });

  const loadMoreRef = useInfiniteScroll({
    hasMore: hasNextPage,
    isFetching: isFetchingNextPage,
    onLoadMore: () => void fetchNextPage(),
  });

  const label = useMemo(() => {
    if (value == null) return null;
    const fromList = items.find((item: T) => item.id === value);
    if (fromList) return labelOf(fromList);
    return currentRecord ? labelOf(currentRecord as T) : fallbackLabel;
  }, [value, items, currentRecord, labelOf, fallbackLabel]);

  // Không có quyền đọc danh sách thì không vẽ nút lọc, vì menu sẽ trống.
  if (icon && access.data?.can === false) return null;

  return (
    // Nằm trong hộp thoại thì cần `modal`, nếu không hộp thoại chặn cuộn chuột trong danh sách.
    <Popover open={open} onOpenChange={setOpen} modal={modal}>
      {trigger ? (
        <PopoverTrigger asChild>{trigger}</PopoverTrigger>
      ) : icon ? (
        <Tooltip delayDuration={200}>
          <TooltipTrigger asChild>
            <PopoverTrigger asChild>
              {labeled ? (
                <Button type="button" variant="outline" role="combobox" aria-expanded={open} aria-label={placeholder} disabled={disabled}
                  className={cn("max-w-56 min-w-0 shrink-0 justify-start font-normal", value != null && "border-primary/50 text-primary bg-primary/5")}>
                  {icon}
                  <span className="min-w-0 truncate">{label ?? placeholder}</span>
                  <ChevronDown className="ms-auto size-4 opacity-60" />
                </Button>
              ) : (
                <Button type="button" variant="outline" size="icon" role="combobox" aria-expanded={open} disabled={disabled}
                  aria-label={label ?? placeholder}
                  className={cn("relative shrink-0", value != null && "border-primary/50 text-primary bg-primary/5")}>
                  {icon}
                  {value != null ? <span aria-hidden className="bg-primary ring-background absolute -top-0.5 -right-0.5 size-2.5 rounded-full ring-2" /> : null}
                </Button>
              )}
            </PopoverTrigger>
          </TooltipTrigger>
          {open ? null : (
            <TooltipContent side="bottom" sideOffset={4} tone="light" className="font-medium">
              {label ?? placeholder}
            </TooltipContent>
          )}
        </Tooltip>
      ) : (
      <PopoverTrigger asChild>
          {/* Cùng dáng với `SelectTrigger` của form. */}
          <button
            type="button"
            role="combobox"
            aria-expanded={open}
            aria-invalid={invalid || undefined}
            disabled={disabled}
            className={cn(
              "border-input bg-field hover:bg-accent/60 shadow-e1 flex h-9 w-full min-w-0 items-center justify-between gap-2 rounded-full border px-3.5 py-2 text-sm whitespace-nowrap transition-[color,box-shadow] outline-none",
              "focus-visible:border-ring disabled:cursor-not-allowed disabled:opacity-50",
              "aria-invalid:border-destructive aria-invalid:ring-destructive/20 dark:aria-invalid:ring-destructive/40",
              !label && "text-muted-foreground"
            )}
          >
            <span className="min-w-0 truncate">{label ?? placeholder}</span>
            <ChevronDown className="text-muted-foreground size-4 shrink-0 opacity-50" />
          </button>
      </PopoverTrigger>
      )}
      <PopoverContent
        // Có ô tìm thì rộng đủ cho tên trường. Danh sách ngắn thì vừa theo nội dung hoặc theo nút.
        className={cn(
          "max-w-[calc(100vw-2rem)] p-0",
          // Nút mở tự vẽ thường nhỏ nên hộp có bề rộng riêng.
          trigger ? "w-[28rem]"
            : !fewItems ? "w-(--radix-popover-trigger-width) min-w-96" : icon ? "w-max min-w-44" : "w-(--radix-popover-trigger-width)"
        )}
        align="start"
        // Có ô tìm thì đặt con trỏ vào đó, không có thì vào danh sách để dùng được phím mũi tên và Enter.
        onOpenAutoFocus={(e) => {
          e.preventDefault();
          const root = rootRef.current;
          (root?.querySelector<HTMLElement>("[cmdk-input]") ?? root)?.focus();
        }}
      >
        {/* Backend đã lọc. Để Command lọc lại thì các dòng khớp theo mã hoặc không dấu sẽ bị loại. */}
        <Command ref={rootRef} tabIndex={-1} shouldFilter={false} className="outline-none">
          {fewItems ? null : (
            <CommandInput
              autoFocus
              placeholder={searchPlaceholder}
              value={term}
              onValueChange={setTerm}
            />
          )}
          <CommandList className="max-h-96">
            {isLoading ? (
              <div className="text-muted-foreground flex items-center justify-center gap-2 py-6 text-sm">
                <Spinner size="sm" />
                Đang tải...
              </div>
            ) : items.length === 0 ? (
              <CommandEmpty>Không tìm thấy.</CommandEmpty>
            ) : null}

            {clearable && value != null ? (
              <CommandItem
                value="__clear__"
                onSelect={() => {
                  onChange(null);
                  setOpen(false);
                }}
              >
                <span className="text-muted-foreground">{clearLabel}</span>
              </CommandItem>
            ) : null}

            {pinCurrent && value != null && !search && label ? (
              <>
                <div className="text-muted-foreground px-2 pt-2 pb-1 text-[0.6875rem] font-semibold tracking-wide uppercase">Đang chọn</div>
                <CommandItem value="__current__" className="bg-accent/60 font-medium" onSelect={() => setOpen(false)}>
                  <Check className="size-4" />
                  <span className="truncate">{label}</span>
                </CommandItem>
                <div className="text-muted-foreground px-2 pt-2 pb-1 text-[0.6875rem] font-semibold tracking-wide uppercase">Đổi sang</div>
              </>
            ) : null}

            {(pinCurrent && !search ? items.filter((item: T) => item.id !== value) : items).map((item: T) => (
              <CommandItem
                key={item.id}
                value={String(item.id)}
                onSelect={() => {
                  onChange(item.id);
                  onPick?.(item);
                  setOpen(false);
                }}
              >
                {/* Nút lọc biểu tượng không có dấu tích, mục đang chọn đổi màu chữ như `IconFilter`. */}
                {icon ? null : (
                  <Check
                    className={cn(
                      "size-4",
                      value === item.id ? "opacity-100" : "opacity-0"
                    )}
                  />
                )}
                <span className={cn("truncate", icon && value === item.id && "text-primary font-medium")}>{labelOf(item)}</span>
              </CommandItem>
            ))}

            {/* Cuộn tới đáy thì tải trang sau. Không dùng nút "Tải thêm" vì Command coi bấm nút là chọn một
                mục và đóng hộp. */}
            {hasNextPage ? (
              <div
                ref={loadMoreRef}
                className="text-muted-foreground flex items-center justify-center gap-2 py-3 text-xs"
              >
                {isFetchingNextPage ? (
                  <>
                    <Spinner size="sm" />
                    Đang tải...
                  </>
                ) : (
                  "Cuộn để tải thêm"
                )}
              </div>
            ) : null}
          </CommandList>
        </Command>
      </PopoverContent>
    </Popover>
  );
}
