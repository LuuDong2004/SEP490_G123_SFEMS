import { useInvalidate } from "@refinedev/core";
import { useQueryClient } from "@tanstack/react-query";
import { Ban, History, Loader2, RefreshCw, Settings, Trash2 } from "lucide-react";
import { useState, type ReactNode } from "react";

import type { TuckedAction } from "@/shared/components/voucher/voucher-actions";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

/**
 * Nút Quá trình duyệt và menu bánh răng của màn chi tiết phiếu (tải lại, Huỷ phiếu, Xoá). Menu báo việc được chọn
 * qua `onAction`, màn truyền lại cho `VoucherActions` bằng prop `tucked` để mở hộp xác nhận.
 * `children` là các mục riêng của loại phiếu, đứng đầu menu.
 */
export function VoucherMoreMenu({ resource, record, onTimeline, onAction, children, timelineLabel = "Quá trình duyệt" }: {
  /** Tên của nút mở quá trình, phiếu không qua duyệt thì đặt tên khác. */
  timelineLabel?: string;
  resource: string;
  record: { id: number | string; _actions?: string[]; returnNote?: string | null } | undefined;
  onTimeline: () => void;
  onAction: (action: TuckedAction) => void;
  children?: ReactNode;
}) {
  // Phiếu bị trả về đã có nút Huỷ phiếu ở ngoài nên menu bỏ mục này.
  const actions = (record?._actions ?? []).filter((a) => !(a === "cancel" && record?.returnNote));
  const invalidate = useInvalidate();
  const queryClient = useQueryClient();
  const [spin, setSpin] = useState(0);
  const [reloading, setReloading] = useState(false);
  const reload = async () => {
    if (!record) return;
    setReloading(true);
    try {
      await Promise.all([
        invalidate({ resource, id: record.id, invalidates: ["detail"] }),
        queryClient.invalidateQueries({ queryKey: ["attachments", resource, record.id] }),
      ]);
    } finally {
      setReloading(false);
    }
  };
  return (
    <>
      <Tooltip>
        <TooltipTrigger asChild>
          <Button type="button" variant="outline" size="icon" aria-label={timelineLabel} onClick={onTimeline}>
            <History />
          </Button>
        </TooltipTrigger>
        <TooltipContent>{timelineLabel}</TooltipContent>
      </Tooltip>
      <DropdownMenu onOpenChange={(o) => o && setSpin((n) => n + 1)}>
        <Tooltip>
          <TooltipTrigger asChild>
            <DropdownMenuTrigger asChild>
              <Button type="button" variant="outline" size="icon" aria-label="Thao tác khác">
                {reloading ? (
                  <Loader2 className="animate-spin" />
                ) : (
                  <Settings key={spin} className={cn(spin > 0 && "animate-[spin_0.6s_ease-in-out_1]")} />
                )}
              </Button>
            </DropdownMenuTrigger>
          </TooltipTrigger>
          <TooltipContent>Thao tác khác</TooltipContent>
        </Tooltip>
        <DropdownMenuContent align="end" className="min-w-56">
          {children}
          <DropdownMenuItem onSelect={() => void reload()}>
            <RefreshCw />
            Tải lại
          </DropdownMenuItem>
          {actions.includes("cancel") || actions.includes("delete") ? <DropdownMenuSeparator /> : null}
          {actions.includes("cancel") ? (
            <DropdownMenuItem onSelect={() => onAction("cancel")}>
              <Ban />
              Huỷ phiếu
            </DropdownMenuItem>
          ) : null}
          {actions.includes("delete") ? (
            <DropdownMenuItem variant="destructive" onSelect={() => onAction("delete")}>
              <Trash2 />
              Xoá phiếu
            </DropdownMenuItem>
          ) : null}
        </DropdownMenuContent>
      </DropdownMenu>
    </>
  );
}
