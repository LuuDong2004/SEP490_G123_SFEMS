import { useInfiniteList, type CrudFilter } from "@refinedev/core";
import { ChevronDown, Search, X } from "lucide-react";
import { useEffect, useState } from "react";

import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { Input } from "@/shared/ui/input";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/shared/ui/table";
import { LIFT_ROW } from "@/shared/lib/row-lift";
import { TableEmpty } from "@/shared/components/data-table/table-empty";
import { LoadMore } from "@/shared/components/data-table/load-more";
import { useInfiniteScroll } from "@/shared/hooks/use-infinite-scroll";

/* eslint-disable @typescript-eslint/no-explicit-any */

export type CatalogRow = {
  id: number;
  code?: string | null;
  name: string;
  unit?: { name: string } | null;
  equipmentType?: { name: string } | null;
  subject?: { name: string } | null;
};

const PAGE_SIZE = 30;

/**
 * Hộp thoại chọn một thiết bị trong Danh mục thiết bị. Danh mục dài nên tìm ở backend và tải dần khi cuộn.
 * `filters` thu hẹp danh sách, ví dụ chỉ vật tư tiêu hao.
 */
export function EquipmentCatalogPicker({
  value,
  onChange,
  filters,
  label = "thiết bị",
  disabledHint,
  invalid,
  required,
}: {
  /** Thiết bị đang chọn. Có sẵn `name`, `code` thì hiện ngay, không cần tải danh sách. */
  value: { id: number; name?: string; code?: string | null } | null;
  onChange: (row: CatalogRow | null) => void;
  filters?: CrudFilter[];
  /** Tên ô, viết thường, dùng trong câu nhắc và tiêu đề hộp thoại. */
  label?: string;
  /** Có giá trị thì khoá ô và hiện câu này. */
  disabledHint?: string;
  invalid?: boolean;
  /** Ô bắt buộc thì không có nút "Bỏ chọn". */
  required?: boolean;
}) {
  const [open, setOpen] = useState(false);
  const [term, setTerm] = useState("");
  const [applied, setApplied] = useState("");
  // Giữ lại dòng vừa chọn để hiện tên và mã mà không phải đọc lại danh mục.
  const [picked, setPicked] = useState<CatalogRow | null>(null);

  // Chờ ngừng gõ 300ms rồi mới tìm.
  useEffect(() => {
    const t = setTimeout(() => {
      setApplied(term.trim());
    }, 300);
    return () => clearTimeout(t);
  }, [term]);

  const { result, query } = useInfiniteList<CatalogRow>({
    resource: "equipment_catalogs",
    filters: [
      ...(filters ?? []),
      { field: "active", operator: "eq", value: true },
      ...(applied ? [{ field: "q", operator: "eq" as const, value: applied }] : []),
    ],
    pagination: { pageSize: PAGE_SIZE },
    sorters: [{ field: "code", order: "asc" }],
    queryOptions: { enabled: open, placeholderData: (prev: any) => prev },
  });
  const rows = (result.data?.pages ?? []).flatMap((p) => (p.data ?? []) as CatalogRow[]);
  const total = result.data?.pages?.[0]?.total ?? 0;
  const loadMore = useInfiniteScroll({
    hasMore: result.hasNextPage ?? false,
    isFetching: query.isFetchingNextPage,
    onLoadMore: () => void query.fetchNextPage(),
  });

  const selected = value ? (picked?.id === value.id ? picked : { id: value.id, name: value.name ?? `#${value.id}`, code: value.code }) : null;

  const pick = (row: CatalogRow | null) => {
    setPicked(row);
    onChange(row);
    setOpen(false);
  };

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        disabled={!!disabledHint}
        aria-invalid={invalid || undefined}
        className="bg-field hover:border-primary/40 aria-invalid:border-destructive flex h-9 w-full min-w-0 items-center gap-2 overflow-hidden rounded-full border px-3.5 text-left text-sm transition-colors disabled:opacity-60"
      >
        {selected ? (
          // Ô hẹp nên chỉ hiện tên, mã xem ở tooltip.
          <span className="min-w-0 flex-1 truncate" title={selected.code ? `${selected.name} · ${selected.code}` : selected.name}>{selected.name}</span>
        ) : (
          <span className="text-muted-foreground min-w-0 flex-1 truncate">{disabledHint ?? `Vui lòng chọn ${label}`}</span>
        )}
        <ChevronDown className="text-muted-foreground size-4 shrink-0 opacity-60" />
      </button>

      <Dialog
        open={open}
        onOpenChange={(o) => {
          if (!o) {
            setTerm("");
          }
          setOpen(o);
        }}
      >
        <DialogContent size="picker">
          <DialogHeader>
            <DialogTitle>Chọn {label}</DialogTitle>
            <DialogDescription className="sr-only">Tìm theo mã hoặc tên rồi bấm một dòng để chọn.</DialogDescription>
          </DialogHeader>

          <div className="relative w-80 max-w-full">
            <Search className="text-muted-foreground pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2" />
            <Input
              autoFocus
              value={term}
              onChange={(e) => setTerm(e.target.value)}
              // Hộp này mở bên trong form của màn, nên phải chặn Enter để không gửi form ngoài.
              onKeyDown={(e) => e.key === "Enter" && e.preventDefault()}
              placeholder="Tìm theo tên hoặc mã DM thiết bị…"
              className="rounded-full pl-8"
              aria-label={`Tìm ${label}`}
            />
          </div>

          <div className="min-h-0 flex-1 overflow-auto rounded-md border [&>[data-slot=table-container]]:overflow-visible [&_tbody_tr:last-child]:border-b">
            <Table className="table-fixed">
              <colgroup>
                <col className="w-40" />
                <col />
                <col className="w-28" />
                <col className="w-44" />
                <col className="w-40" />
              </colgroup>
              <TableHeader sticky>
                <TableRow>
                  <TableHead className="px-4">Mã DM thiết bị</TableHead>
                  <TableHead className="px-4">Tên</TableHead>
                  <TableHead className="px-4">Đơn vị tính</TableHead>
                  <TableHead className="px-4">Loại thiết bị</TableHead>
                  <TableHead className="px-4">Môn học</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {query.isLoading || rows.length === 0 ? (
                  <TableEmpty colSpan={5} loading={query.isLoading} title={applied ? "Không có mục nào khớp." : "Danh mục chưa có mục nào."} />
                ) : (
                  rows.map((r) => {
                    const active = r.id === value?.id;
                    return (
                      <TableRow key={r.id} className={cn("group/row", LIFT_ROW, "h-12 cursor-pointer", active && "bg-primary/10 hover:bg-primary/10")} onClick={() => pick(r)}>
                        <TableCell className="text-muted-foreground truncate px-4 font-mono text-xs">{r.code ?? "Chưa có mã"}</TableCell>
                        <TableCell className={cn("truncate px-4 font-medium", active && "text-primary")} title={r.name}>{r.name}</TableCell>
                        <TableCell className="truncate px-4">{r.unit?.name ?? <span className="text-muted-foreground">Chưa khai</span>}</TableCell>
                        <TableCell className="text-muted-foreground truncate px-4" title={r.equipmentType?.name}>{r.equipmentType?.name ?? "Chưa phân loại"}</TableCell>
                        <TableCell className="text-muted-foreground truncate px-4" title={r.subject?.name}>{r.subject?.name ?? "Chưa gắn môn"}</TableCell>
                      </TableRow>
                    );
                  })
                )}
              </TableBody>
            </Table>
            <LoadMore attach={loadMore} hasMore={result.hasNextPage ?? false} loading={query.isFetchingNextPage} />
          </div>

          <div className="flex flex-wrap items-center gap-3 border-t pt-4">
            <span className="text-muted-foreground me-auto text-sm tabular-nums">
              {result.hasNextPage ? `${rows.length} / ` : ""}
              <span className="text-foreground font-medium">{total}</span> mục
            </span>
            <div className="flex items-center gap-3">
              {value && !required ? (
                <Button type="button" variant="ghost" onClick={() => pick(null)}>
                  <X />
                  Bỏ chọn
                </Button>
              ) : null}
              <Button type="button" variant="outline" onClick={() => setOpen(false)}>
                Đóng
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>
    </>
  );
}
