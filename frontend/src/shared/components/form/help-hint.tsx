import { useCallback, useState, type ReactNode } from "react";
import { createPortal } from "react-dom";
import { CircleHelp } from "lucide-react";

import { cn } from "@/shared/lib/utils";
import { useFormField } from "@/shared/ui/form";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

/**
 * Dấu "?" cạnh một nhãn, rê chuột hoặc bấm thì hiện lời giải thích. Dùng cho thông tin chỉ cần đọc một lần.
 * Trạng thái của ô ("Đã chọn 3 môn", "Mã tự động") thì hiện thẳng, không đặt ở đây.
 */
export function HelpHint({ children, className, label = "Giải thích" }: {
  children: ReactNode;
  className?: string;
  /** Tên của nút cho trình đọc màn hình. */
  label?: string;
}) {
  // Mở được cả khi bấm vì màn cảm ứng không rê chuột được.
  const [open, setOpen] = useState(false);
  return (
    <Tooltip open={open} onOpenChange={setOpen}>
      <TooltipTrigger asChild>
        <button
          type="button"
          aria-label={label}
          // Để ngoài thứ tự Tab: hộp thoại tự focus phần tử đầu tiên, nếu là dấu "?" thì chú thích sẽ che tiêu đề.
          tabIndex={-1}
          data-print="hide"
          onClick={(e) => {
            // Bấm dấu "?" trong <label> hoặc trong tiêu đề cột không được kích ô nhập hay sắp xếp.
            e.preventDefault();
            e.stopPropagation();
            setOpen((o) => !o);
          }}
          className={cn(
            "text-muted-foreground hover:text-primary -mx-1 -my-1.5 inline-flex size-6 shrink-0 cursor-help items-center justify-center rounded-full align-middle transition-colors",
            "focus-visible:ring-ring/50 focus-visible:ring-2 focus-visible:outline-none",
            className,
          )}
        >
          <CircleHelp className="size-3.5" />
        </button>
      </TooltipTrigger>
      <TooltipContent className="max-w-xs text-start text-xs leading-relaxed font-normal tracking-normal normal-case text-pretty whitespace-normal">
        {children}
      </TooltipContent>
    </Tooltip>
  );
}

/**
 * Lời giải thích của một ô nhập, đặt trong `FormItem` như `FormDescription` nhưng hiện thành dấu "?" cạnh nhãn.
 * Nhãn được tìm theo `for` rồi đưa dấu "?" vào qua portal, ô không có nhãn thì dấu "?" nằm tại chỗ.
 * Chữ vẫn nằm trong DOM dưới id mà `aria-describedby` trỏ tới để trình đọc màn hình đọc được.
 */
export function FormHint({ children }: { children: ReactNode; className?: string }) {
  const { formItemId, formDescriptionId } = useFormField();
  const [target, setTarget] = useState<{ label: Element | null } | null>(null);
  const anchor = useCallback(
    (el: HTMLElement | null) =>
      setTarget(el ? { label: document.querySelector(`label[for="${CSS.escape(formItemId)}"]`) } : null),
    [formItemId],
  );
  const hint = <HelpHint>{children}</HelpHint>;
  return (
    <>
      <p ref={anchor} id={formDescriptionId} className="sr-only">
        {children}
      </p>
      {target ? (target.label ? createPortal(hint, target.label) : hint) : null}
    </>
  );
}
