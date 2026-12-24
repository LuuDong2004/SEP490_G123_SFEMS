import { Check, CircleAlert, ChevronRight } from "lucide-react";
import { createContext, useContext, type ReactNode } from "react";
import { createPortal } from "react-dom";

import { Card } from "@/shared/ui/card";
import { HelpHint } from "@/shared/components/form/help-hint";
import { cn } from "@/shared/lib/utils";

/**
 * Bố cục hai cột của màn phiếu (lập, sửa, xem): bên trái là bảng dòng và các khối đi kèm,
 * bên phải là thẻ tóm tắt và nút hành động, đứng yên khi cuộn. Màn hẹp thì cột phải xuống dưới.
 */
export function VoucherTwoColumn({ main, side }: { main: ReactNode; side: ReactNode }) {
  return (
    <div className="grid w-full items-start gap-4 lg:grid-cols-[minmax(0,1fr)_20rem] xl:grid-cols-[minmax(0,1fr)_22rem]">
      <div className="grid min-w-0 gap-4">{main}</div>
      {/* Cột phải không in. `content-start` để thẻ tóm tắt cao theo nội dung. */}
      <aside data-print="hide" className="grid content-start gap-4 lg:sticky lg:top-16">{side}</aside>
    </div>
  );
}

/** Tiêu đề một khối của form phiếu, có thể kèm vài chữ trạng thái bên cạnh. */
export function StepTitle({ title, aside, hint, open, onToggle }: {
  title: string;
  /** Có `onToggle` thì khối thu gọn được. */
  open?: boolean;
  onToggle?: () => void;
  /** Trạng thái ngắn của khối, ví dụ "3 thiết bị", "2/7 mục". */
  aside?: ReactNode;
  /** Lời giải thích, hiện thành dấu "?" cạnh tên khối. */
  hint?: ReactNode;
}) {
  if (onToggle) {
    return (
      <h3 className="flex min-w-0 items-center gap-2 text-base leading-6 font-semibold">
        <button type="button" onClick={onToggle} aria-expanded={open}
          className="hover:text-primary -ml-1 flex min-w-0 items-center gap-1.5 rounded-md px-1 text-left transition-colors">
          <ChevronRight className={cn("text-muted-foreground size-4 shrink-0 transition-transform", open && "rotate-90")} />
          {title}
        </button>
        {hint ? <HelpHint>{hint}</HelpHint> : null}
        {aside ? <span className="text-muted-foreground text-xs font-normal">{aside}</span> : null}
      </h3>
    );
  }
  return (
    <h3 className="flex min-w-0 items-center gap-2 text-base leading-6 font-semibold">
      {title}
      {hint ? <HelpHint>{hint}</HelpHint> : null}
      {aside ? <span className="text-muted-foreground text-xs font-normal">{aside}</span> : null}
    </h3>
  );
}

/** Một khối trong thẻ tóm tắt, ngăn nhau bằng đường kẻ. */
export function SideSection({ title, aside, children, className }: {
  title?: ReactNode;
  aside?: ReactNode;
  children: ReactNode;
  className?: string;
}) {
  return (
    <section className={cn("space-y-2.5 border-t px-4 py-3.5 first:border-t-0", className)}>
      {title ? (
        <div className="flex items-center justify-between gap-2">
          <h3 className="text-overline text-muted-foreground">{title}</h3>
          {aside}
        </div>
      ) : null}
      {children}
    </section>
  );
}

/** Một cặp nhãn và giá trị trong thẻ tóm tắt. */
export function SideFact({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex items-baseline justify-between gap-3 text-sm">
      <span className="text-muted-foreground shrink-0">{label}:</span>
      <span className="min-w-0 text-end font-medium break-words">{children ?? <span className="text-muted-foreground font-normal">Chưa khai</span>}</span>
    </div>
  );
}

export type ChecklistItem = { key: string; label: string; ok: boolean; hint?: string; onClick?: () => void };

/**
 * Danh sách "Cần hoàn thiện". Mặc định chỉ hiện mục còn thiếu, `showDone` thì hiện cả mục đã đạt. Bấm mục
 * thiếu để tới ô đó.
 */
export function CompletionList({ items, doneText = "Đủ để trình", showDone = false }: {
  items: ChecklistItem[];
  /** Câu khi đã đủ hết, form không có bước trình thì dùng "Đủ để lưu". */
  doneText?: string;
  showDone?: boolean;
}) {
  const missing = items.filter((i) => !i.ok);
  const doneLine = (
    <p className="text-success-text flex items-center gap-2 text-sm font-medium">
      <span className="bg-success text-success-foreground flex size-4 items-center justify-center rounded-full">
        <Check className="size-3" strokeWidth={3} />
      </span>
      {doneText}
    </p>
  );
  if (!missing.length && !showDone) return doneLine;
  const shown = showDone ? items : missing;
  return (
    <>
      {showDone && !missing.length ? <div className="mb-2">{doneLine}</div> : null}
      <ul className="-mx-2 space-y-0.5">
        {shown.map((i) => {
          const body = (
            <>
              {i.ok ? (
                <span className="bg-success text-success-foreground mt-0.5 flex size-4 shrink-0 items-center justify-center rounded-full">
                  <Check className="size-3" strokeWidth={3} />
                </span>
              ) : (
                <CircleAlert className="text-warning-text mt-0.5 size-4 shrink-0" />
              )}
              <span className="min-w-0 flex-1">
                <span className={cn("block text-sm font-medium", i.ok ? "text-success-text" : "text-warning-text")}>{i.label}</span>
                {i.hint && !i.ok ? <span className="text-muted-foreground block text-xs">{i.hint}</span> : null}
              </span>
              {i.onClick && !i.ok ? <ChevronRight className="text-warning-text mt-0.5 size-4 shrink-0" /> : null}
            </>
          );
          return (
            <li key={i.key}>
              {i.onClick && !i.ok ? (
                <button type="button" onClick={i.onClick} className="hover:bg-muted flex w-full items-start gap-2 rounded-md px-2 py-1.5 text-start">
                  {body}
                </button>
              ) : (
                <div className="flex items-start gap-2 px-2 py-1.5">{body}</div>
              )}
            </li>
          );
        })}
      </ul>
    </>
  );
}

/**
 * Chỗ đặt bảng dòng của phiếu: thẻ riêng ngay dưới thẻ "Thông tin phiếu". `VoucherLinesCard` đưa bảng dòng
 * sang qua portal nên vẫn nằm trong context của form.
 */
export const VoucherLinesSlot = createContext<HTMLElement | null | undefined>(undefined);

/** Bảng dòng của phiếu. Trong trang form dùng chung thì nằm ở thẻ riêng, ở chỗ khác thì vẽ tại chỗ. */
export function VoucherLinesCard({ children }: { children: ReactNode }) {
  const slot = useContext(VoucherLinesSlot);
  if (slot === undefined) return <Card className="gap-0 overflow-hidden py-0">{children}</Card>;
  return slot ? createPortal(children, slot) : null;
}
