import { PackagePlus, Plus } from "lucide-react";
import type { ReactNode } from "react";

import { Button } from "@/shared/ui/button";

/**
 * Nút thêm dòng của mọi bảng dòng trên form phiếu. Bảng trống thì dùng `AddLinesEmpty` (ô viền đứt, bấm cả ô),
 * đã có dòng thì dùng `AddLinesButton` ở góc thẻ.
 */
export function AddLinesButton({ label, onClick, disabled, title }: {
  label: string;
  onClick: () => void;
  disabled?: boolean;
  title?: string;
}) {
  return (
    <Button type="button" variant="outline" disabled={disabled} title={title} onClick={onClick}>
      <Plus />
      {label}
    </Button>
  );
}

export function AddLinesEmpty({ label, hint, onClick, disabled, disabledLabel, icon }: {
  label: string;
  /** Dòng gợi ý dưới chữ chính. */
  hint?: ReactNode;
  onClick?: () => void;
  disabled?: boolean;
  /** Chữ khi chưa bấm được, ví dụ "Chọn trường trước". */
  disabledLabel?: string;
  icon?: ReactNode;
}) {
  return (
    <div className="border-t p-4">
      <button type="button" disabled={disabled || !onClick} onClick={onClick}
        className="hover:border-primary/50 hover:bg-primary/5 flex w-full flex-col items-center gap-2 rounded-lg border border-dashed px-4 py-8 text-center transition-colors disabled:pointer-events-none disabled:opacity-60">
        <span className="bg-primary/10 text-primary flex size-10 items-center justify-center rounded-full [&_svg]:size-5">
          {icon ?? <PackagePlus />}
        </span>
        <span className="text-sm font-medium">{disabled && disabledLabel ? disabledLabel : label}</span>
        {hint && !(disabled && disabledLabel) ? <span className="text-muted-foreground text-xs">{hint}</span> : null}
      </button>
    </div>
  );
}
