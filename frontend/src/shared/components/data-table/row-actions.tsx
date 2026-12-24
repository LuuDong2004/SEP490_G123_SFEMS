"use client";

import React from "react";
import { MoreHorizontal, Settings } from "lucide-react";

import { Button } from "@/shared/ui/button";
import { Popover, PopoverContent, PopoverTrigger } from "@/shared/ui/popover";
import { cn } from "@/shared/lib/utils";

/**
 * Menu thao tác của một dòng, mở từ nút "⋯". Các nút bên trong vẫn là `EditButton`, `ShowButton`, `DeleteButton`,
 * chúng đọc `RowActionsContext` để tự vẽ thành dòng menu nên quyền và hộp xác nhận xoá không đổi.
 * Dùng Popover vì DropdownMenu giành focus với hộp xác nhận xoá. Hộp đó đang mở thì không được đóng menu,
 * nếu không `DeleteButton` bị gỡ cùng hộp thoại.
 */
type RowActionsValue = {
  /** Đóng menu, nút Sửa và Xem gọi sau khi bấm. */
  close: () => void;
  /** Giữ menu mở trong lúc hộp thoại con (xác nhận xoá) đang mở. */
  hold: (held: boolean) => void;
};

const RowActionsContext = React.createContext<RowActionsValue | null>(null);

/** Trả `null` khi nằm ngoài menu. Nút dùng giá trị này để biết có phải vẽ thành dòng menu không. */
export function useRowActionsMenu() {
  return React.useContext(RowActionsContext);
}

/** Class chung của một dòng trong menu thao tác. */
export const ROW_ACTION_ITEM = "h-8 w-full justify-start gap-2 px-2 pe-4 font-normal [&_svg]:size-4";

/** Bề rộng cột thao tác khi chỉ còn nút "⋯". */
export const ROW_ACTIONS_COLUMN = { size: 56, minSize: 56, maxSize: 56, enableResizing: false } as const;

export function RowActions({ children, label = "Thao tác", gear }: {
  children: React.ReactNode;
  label?: string;
  /** Dùng nút bánh răng ở đầu màn chi tiết thay cho nút "⋯" của bảng. */
  gear?: boolean;
}) {
  const [spin, setSpin] = React.useState(0);
  const [open, setOpen] = React.useState(false);
  const held = React.useRef(false);
  const value = React.useMemo<RowActionsValue>(
    () => ({
      close: () => setOpen(false),
      hold: (h) => {
        held.current = h;
        if (!h) setOpen(false);
      },
    }),
    [],
  );

  // Cuộn thì đóng menu, vì menu bám theo nút "⋯" nên sẽ trôi ra ngoài bảng. Hộp xác nhận xoá đang mở (`held`) thì
  // giữ nguyên.
  React.useEffect(() => {
    if (!open) return;
    const onScroll = () => {
      if (!held.current) setOpen(false);
    };
    window.addEventListener("scroll", onScroll, { capture: true, passive: true });
    return () => window.removeEventListener("scroll", onScroll, { capture: true });
  }, [open]);

  return (
    <div className="flex justify-center">
      <Popover open={open} onOpenChange={(o) => {
        if (o) setSpin((n) => n + 1);
        if (o || !held.current) setOpen(o);
      }}>
        <PopoverTrigger asChild>
          {gear ? (
            <Button type="button" variant="outline" size="icon" aria-label={label} title={label}>
              <Settings key={spin} className={cn(spin > 0 && "animate-[spin_0.6s_ease-in-out_1]")} />
            </Button>
          ) : (
            <Button
              type="button"
              variant="ghost"
              size="icon-sm"
              aria-label={label}
              className="text-muted-foreground data-[state=open]:bg-accent data-[state=open]:text-foreground"
            >
              <MoreHorizontal className="size-4" />
            </Button>
          )}
        </PopoverTrigger>
        <PopoverContent align="end" sideOffset={4} className={cn("w-auto p-1", gear ? "min-w-44" : "min-w-28")}>
          <RowActionsContext.Provider value={value}>
            <div className="flex flex-col">{children}</div>
          </RowActionsContext.Provider>
        </PopoverContent>
    </Popover>
    </div>
  );
}
