import { FormHint } from "@/shared/components/form/help-hint";
import { useCan, useList, type CrudFilter } from "@refinedev/core";
import type { Control } from "react-hook-form";

import { Checkbox } from "@/shared/ui/checkbox";
import { Skeleton } from "@/shared/ui/skeleton";
import {
  FormDescription,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/shared/ui/form";

/* eslint-disable @typescript-eslint/no-explicit-any */

type Ref = { id: number; code?: string; name?: string };

/**
 * Gộp danh sách tải về với các mục đang chọn. Danh sách có thể chưa về hoặc người dùng không có quyền đọc,
 * thiếu bước này thì mục đang chọn biến mất và bị bỏ khi lưu.
 */
export function union(fetched: Ref[], selected: Ref[]): Ref[] {
  const seen = new Set(fetched.map((r) => r.id));
  return [...fetched, ...selected.filter((r) => r?.id != null && !seen.has(r.id))];
}

/** Chọn nhiều mục của một danh mục bằng danh sách ô tích. Giá trị form là mảng `{ id, ... }`. */
export function MultiRefPickerField({
  control,
  name,
  resource,
  label,
  hint,
  unitLabel,
  emptyHint,
  filters,
}: {
  control: Control<any>;
  name: string;
  resource: string;
  label: string;
  /** Lời giải thích hiện ở dấu "?" cạnh nhãn. */
  hint?: string;
  /** Đơn vị đếm trong dòng "Đã chọn N …". */
  unitLabel: string;
  /** Dòng gợi ý khi chưa chọn gì. */
  emptyHint?: string;
  /** Lọc danh sách. Mục đã chọn vẫn luôn hiện, xem `union`. */
  filters?: CrudFilter[];
}) {
  const mayRead = useCan({ resource, action: "list" }).data?.can ?? false;
  const { result, query } = useList<Ref>({
    resource,
    // Lấy một trang lớn để không thiếu mục.
    pagination: { pageSize: 200 },
    sorters: [{ field: "sortOrder", order: "asc" }],
    filters,
    queryOptions: { enabled: mayRead },
  });

  return (
    <FormField
      control={control}
      name={name}
      render={({ field }) => {
        const value: Ref[] = Array.isArray(field.value) ? field.value : [];
        const selected = new Set(value.map((v) => Number(v.id)));
        const items = union((result?.data ?? []) as Ref[], value);
        const toggle = (item: Ref, checked: boolean) =>
          field.onChange(
            checked ? [...value, item] : value.filter((v) => Number(v.id) !== item.id),
          );

        return (
          <FormItem>
            <FormLabel>{label}</FormLabel>
            {hint ? <FormHint>{hint}</FormHint> : null}
            {query.isLoading && mayRead ? (
              <Skeleton className="h-32 w-full" />
            ) : (
              <div className="grid max-h-72 gap-2 overflow-y-auto rounded-md border p-3 sm:grid-cols-2 lg:grid-cols-3">
                {items.map((item) => (
                  <label key={item.id} className="flex cursor-pointer items-center gap-2 text-sm">
                    <Checkbox
                      checked={selected.has(item.id)}
                      onCheckedChange={(c) => toggle(item, c === true)}
                    />
                    {item.name}
                  </label>
                ))}
              </div>
            )}
            <FormDescription>
              {selected.size === 0 && emptyHint ? emptyHint : `Đã chọn ${selected.size} ${unitLabel}.`}
            </FormDescription>
            <FormMessage />
          </FormItem>
        );
      }}
    />
  );
}
