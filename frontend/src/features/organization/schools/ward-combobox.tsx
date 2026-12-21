import { useCan, useList } from "@refinedev/core";
import { Check, ChevronDown } from "lucide-react";
import { useState } from "react";

import { Button } from "@/shared/ui/button";
import {
  Command,
  CommandEmpty,
  CommandInput,
  CommandItem,
  CommandList,
} from "@/shared/ui/command";
import { Popover, PopoverContent, PopoverTrigger } from "@/shared/ui/popover";
import { cn } from "@/shared/lib/utils";

/**
 * Ô chọn phường, xã từ danh mục, có ô gõ để lọc. Giá trị lưu là id để tổng hợp theo địa bàn và phân quyền so được.
 * `fallbackLabel` là tên gõ tay từ trước khi có danh mục (`wardText`), hiện khi bản ghi chưa ghép được với phường,
 * xã nào.
 */
export function WardCombobox({
  value,
  onChange,
  fallbackLabel,
}: {
  value: number | null | undefined;
  onChange: (value: number | null) => void;
  fallbackLabel?: string | null;
}) {
  const [open, setOpen] = useState(false);
  const mayRead = useCan({ resource: "wards", action: "list" }).data?.can ?? false;
  const { result } = useList<{ id: number; code: string; name: string }>({
    resource: "wards",
    pagination: { pageSize: 500 },
    sorters: [{ field: "name", order: "asc" }],
    queryOptions: { enabled: mayRead },
  });
  const wards = result?.data ?? [];
  const selected = wards.find((w) => w.id === value);
  // Lấy tên trong danh mục, không có thì lấy tên gõ tay cũ. Danh mục tải sau nên lúc chờ vẫn phải có chữ để hiện.
  const label = selected?.name ?? (value == null ? fallbackLabel : null);

  return (
    // Cần `modal` vì trong hộp thoại, lớp khoá cuộn của hộp chặn bánh xe chuột trên danh sách.
    <Popover open={open} onOpenChange={setOpen} modal>
      <PopoverTrigger asChild>
        <Button
          type="button"
          variant="outline"
          role="combobox"
          aria-expanded={open}
          className={cn("bg-field w-full justify-between rounded-md px-3 font-normal", !label && "text-muted-foreground")}
        >
          <span className="truncate">
            {label ?? "Chọn phường/xã"}
            {value == null && fallbackLabel ? (
              <span className="text-warning-text ms-1 text-xs">(chưa chuẩn hoá)</span>
            ) : null}
          </span>
          <ChevronDown className="size-4 shrink-0 opacity-50" />
        </Button>
      </PopoverTrigger>
      <PopoverContent className="w-(--radix-popover-trigger-width) min-w-64 p-0" align="start">
        <Command>
          <CommandInput placeholder="Gõ tên phường/xã..." />
          <CommandList className="max-h-72">
            <CommandEmpty>Không tìm thấy phường/xã.</CommandEmpty>
            {wards.map((w) => (
              <CommandItem
                key={w.id}
                value={w.name}
                onSelect={() => {
                  onChange(w.id);
                  setOpen(false);
                }}
              >
                <Check className={cn("size-4", value === w.id ? "opacity-100" : "opacity-0")} />
                {w.name}
              </CommandItem>
            ))}
          </CommandList>
        </Command>
      </PopoverContent>
    </Popover>
  );
}
