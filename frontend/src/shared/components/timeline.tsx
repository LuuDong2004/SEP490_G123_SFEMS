import type { ReactNode } from "react";

import { cn } from "@/shared/lib/utils";

/** Màu của chấm biểu tượng. */
const TONES = {
  info: "bg-info-subtle text-info-text",
  success: "bg-success-subtle text-success-text",
  warning: "bg-warning-subtle text-warning-text",
  destructive: "bg-destructive-subtle text-destructive-text",
  neutral: "bg-neutral-subtle text-neutral-text",
} as const;
export type TimelineTone = keyof typeof TONES;

/**
 * Dòng thời gian dùng chung cho quá trình duyệt phiếu và lịch sử thiết bị. Đường nối nằm trong cột trái của
 * từng mục.
 */
export function Timeline({ children, className }: { children: ReactNode; className?: string }) {
  return <ol className={cn("flex flex-col", className)}>{children}</ol>;
}

/** Một mục: việc đã xảy ra và thời điểm, người làm, rồi nội dung riêng (lời nhắn, giá trị đổi). */
export function TimelineItem({ icon, tone = "neutral", title, time, by, children }: {
  icon: ReactNode;
  tone?: TimelineTone;
  title: ReactNode;
  time?: ReactNode;
  /** Người làm. */
  by?: ReactNode;
  children?: ReactNode;
}) {
  return (
    <li className="group/item grid grid-cols-[2rem_minmax(0,1fr)] gap-x-3">
      <div className="flex flex-col items-center">
        <span className={cn("flex size-8 shrink-0 items-center justify-center rounded-full [&_svg]:size-4", TONES[tone])}>{icon}</span>
        <span className="bg-border my-1 w-px flex-1 group-last/item:hidden" />
      </div>
      <div className="min-w-0 pb-5 group-last/item:pb-0">
        <div className="flex min-h-8 flex-wrap items-center gap-x-3 gap-y-0.5">
          <div className="flex min-w-0 flex-1 flex-wrap items-center gap-x-2 gap-y-1 text-sm font-medium">{title}</div>
          {time ? <time className="text-muted-foreground shrink-0 text-xs tabular-nums">{time}</time> : null}
        </div>
        {by ? <p className="text-muted-foreground text-sm">{by}</p> : null}
        {children}
      </div>
    </li>
  );
}
