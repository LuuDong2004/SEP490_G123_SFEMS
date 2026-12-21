import { cn } from "@/shared/lib/utils";

/**
 * Kiểu dáng chung của mọi thanh tab (`module-tabs`, `Tabs`, tab trang tính khi nhập dữ liệu). Thanh tab mới
 * dùng các hằng này, không tự đặt cỡ. Riêng `Segmented` trong thanh công cụ thấp hơn (32px) cho bằng ô tìm
 * và nút lọc.
 */

/** Khung chứa các tab. */
export const TAB_STRIP = "bg-muted/60 relative inline-flex w-fit max-w-full items-center gap-1 rounded-full border p-1";

/** Một tab, cao 36px. */
export const TAB_ITEM = cn(
  "relative z-[1] inline-flex h-9 shrink-0 items-center justify-center gap-2 rounded-full px-4 text-sm font-medium whitespace-nowrap select-none outline-none",
  "transition-[color,background-color,scale] duration-300 active:scale-[0.96] active:duration-100",
  "focus-visible:ring-ring/50 focus-visible:ring-[3px]",
  "[&_svg]:pointer-events-none [&_svg]:shrink-0 [&_svg:not([class*='size-'])]:size-4",
);

/** Lời giải thích khi rê chuột lên tab, dùng với `<TooltipContent tone="light">`. */
export const TAB_HINT = "max-w-[min(32rem,90vw)] font-medium text-pretty";

/** Tab chưa chọn. */
export const TAB_IDLE = "text-muted-foreground hover:bg-card/70 hover:text-foreground";

/** Tab đang chọn, chữ đổi màu chậm hơn một chút để khớp với nền trượt. */
export const TAB_ACTIVE = "pill-on-text delay-75";
