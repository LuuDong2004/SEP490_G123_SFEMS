import type { ReactNode } from "react";
import { CircleHelp, Loader2, Trash2, TriangleAlert } from "lucide-react";

import {
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/shared/ui/alert-dialog";
import { Button, buttonVariants } from "@/shared/ui/button";
import { cn } from "@/shared/lib/utils";

export type ConfirmTone = "danger" | "warning" | "neutral";

const TONE: Record<ConfirmTone, { chip: string; icon: ReactNode }> = {
  danger: { chip: "bg-destructive-subtle text-destructive-text", icon: <Trash2 /> },
  warning: { chip: "bg-warning-subtle text-warning-text", icon: <TriangleAlert /> },
  neutral: { chip: "bg-info-subtle text-info-text", icon: <CircleHelp /> },
};

/**
 * Nội dung chung của mọi hộp xác nhận: biểu tượng, câu hỏi nêu đúng việc, câu nói rõ hệ quả và hai nút.
 * Nút còn lại không ghi "Huỷ" để khỏi nhầm với "Huỷ phiếu". Đặt bên trong `<AlertDialog>`.
 */
export function ConfirmContent({
  tone = "neutral",
  icon,
  title,
  description,
  children,
  cancelLabel,
  confirmLabel,
  destructive,
  onConfirm,
  busy,
  confirmDisabled,
  keepOpen,
  secondary,
}: {
  tone?: ConfirmTone;
  /** Thay biểu tượng mặc định. */
  icon?: ReactNode;
  title: ReactNode;
  description?: ReactNode;
  /** Ô nhập thêm, nằm giữa phần chữ và hàng nút. */
  children?: ReactNode;
  cancelLabel: ReactNode;
  confirmLabel: ReactNode;
  /** Nút xác nhận màu đỏ dù `tone` không phải "danger", dùng khi thao tác làm mất dữ liệu. */
  destructive?: boolean;
  onConfirm: () => void;
  busy?: boolean;
  confirmDisabled?: boolean;
  /** Thao tác bất đồng bộ: giữ hộp mở tới khi nơi gọi tự đóng. */
  keepOpen?: boolean;
  /** Lựa chọn thứ ba, đứng giữa hai nút, ví dụ "Thoát, không lưu". */
  secondary?: { label: ReactNode; onClick: () => void; destructive?: boolean };
}) {
  return (
    <AlertDialogContent className="sm:max-w-md">
      <AlertDialogHeader className="flex-row items-start gap-4 space-y-0 text-left sm:text-left">
        <span aria-hidden className={cn("flex size-10 shrink-0 items-center justify-center rounded-full [&_svg]:size-5", TONE[tone].chip)}>
          {icon ?? TONE[tone].icon}
        </span>
        <div className="flex min-w-0 flex-col gap-1.5">
          <AlertDialogTitle className="leading-snug">{title}</AlertDialogTitle>
          {description ? (
            <AlertDialogDescription asChild>
              <div>{description}</div>
            </AlertDialogDescription>
          ) : null}
        </div>
      </AlertDialogHeader>
      {children}
      <AlertDialogFooter>
        <AlertDialogCancel disabled={busy}>{cancelLabel}</AlertDialogCancel>
        {secondary ? (
          <Button type="button" variant="outline" disabled={busy} onClick={secondary.onClick}
            className={secondary.destructive ? "text-destructive-text hover:text-destructive-text" : undefined}>
            {secondary.label}
          </Button>
        ) : null}
        <AlertDialogAction
          disabled={busy || confirmDisabled}
          className={tone === "danger" || destructive ? cn(buttonVariants({ variant: "destructive" })) : undefined}
          onClick={(e) => {
            if (keepOpen) e.preventDefault();
            onConfirm();
          }}
        >
          {busy ? <Loader2 className="animate-spin" /> : null}
          {confirmLabel}
        </AlertDialogAction>
      </AlertDialogFooter>
    </AlertDialogContent>
  );
}
