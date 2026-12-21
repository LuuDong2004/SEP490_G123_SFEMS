import type { ReactNode } from "react";
import { useLocation } from "react-router";

import { useLiquid } from "@/shared/hooks/use-liquid";
import { TAB_ACTIVE, TAB_HINT, TAB_IDLE, TAB_ITEM, TAB_STRIP } from "@/shared/lib/tab-style";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import { cn } from "@/shared/lib/utils";

export type SegmentedOption<V extends string> = {
  value: V;
  label: ReactNode;
  icon?: ReactNode;
  /** Câu giải thích khi rê chuột. */
  hint?: ReactNode;
};

/**
 * Nút chọn một trong vài chế độ, nền của mục đang chọn trượt sang mục mới (`useLiquid`).
 * - `brand`: nền màu chính, dùng cho chế độ xem của danh sách.
 * - `card`: nền trắng, chữ màu chính, dùng cho công tắc nhỏ trên đầu phiếu.
 */
export function Segmented<V extends string>({ options, value, onChange, label, variant = "brand", size = "md", className }: {
  options: SegmentedOption<V>[];
  value: V;
  onChange: (value: V) => void;
  /** Tên của cả nhóm cho trình đọc màn hình, ví dụ "Chế độ xem". */
  label: string;
  variant?: "brand" | "card";
  size?: "sm" | "md";
  className?: string;
}) {
  // Đổi chế độ xem thường dựng lại cả khối chứa nút, nên nhớ vị trí cũ theo màn và nhóm để nền vẫn trượt.
  const { pathname } = useLocation();
  const [boxRef, indRef] = useLiquid<HTMLDivElement>(value, { selector: '[aria-selected="true"]', memory: `seg:${pathname}:${label}` });
  return (
    <div ref={boxRef} role="tablist" aria-label={label}
      className={cn(TAB_STRIP, "shrink-0 gap-0.5 p-0.5", className)}>
      <span ref={indRef} aria-hidden
        className={cn("pointer-events-none absolute rounded-full opacity-0",
          variant === "brand"
            ? "pill-on"
            : "bg-card shadow-e1")} />
      {options.map((o) => {
        const active = o.value === value;
        const button = (
          <button key={o.value} type="button" role="tab" aria-selected={active}
            onClick={() => { if (!active) onChange(o.value); }}
            className={cn(
              TAB_ITEM,
              // `md` cao 36px kể cả khung, bằng ô tìm và nút "Bộ lọc" cùng hàng. `sm` dùng cho ô lọc nhỏ.
              size === "md" ? "h-[1.875rem] gap-1.5 px-3.5" : "h-7 gap-1.5 px-2.5 text-xs [&_svg:not([class*='size-'])]:size-3.5",
              active
                ? (variant === "brand" ? TAB_ACTIVE : "text-primary delay-75")
                : TAB_IDLE,
            )}>
            {o.icon}
            {o.label}
          </button>
        );
        if (!o.hint) return button;
        return (
          <Tooltip key={o.value} delayDuration={300}>
            <TooltipTrigger asChild>{button}</TooltipTrigger>
            <TooltipContent side="bottom" sideOffset={4} tone="light" className={TAB_HINT}>{o.hint}</TooltipContent>
          </Tooltip>
        );
      })}
    </div>
  );
}
