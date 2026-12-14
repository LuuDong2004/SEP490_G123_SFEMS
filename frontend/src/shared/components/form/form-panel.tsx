"use client";

import type { PropsWithChildren } from "react";

import { Card } from "@/shared/ui/card";
import { cn } from "@/shared/lib/utils";

/** Khung thẻ của form nằm trên trang riêng. Form trong hộp thoại không dùng vì hộp thoại đã là một khung. */
export function FormPanel({
  children,
  className,
  contentClassName,
}: PropsWithChildren<{
  className?: string;
  contentClassName?: string;
}>) {
  return (
    <Card className={cn("gap-0 overflow-hidden py-0", className)}>
      <div className={cn("space-y-8 p-6", contentClassName)}>{children}</div>
    </Card>
  );
}

/**
 * Thanh nút Lưu, Huỷ ở đáy form. `-mx-6 -mb-6` đẩy thanh ra kín bề ngang thẻ.
 * Nút Lưu đứng đầu trong DOM để phím Tab tới nó trước.
 */
export function FormActions({
  children,
  className,
}: PropsWithChildren<{ className?: string }>) {
  return (
    <div
      className={cn(
        // `flex-row-reverse`: nút đầu tiên trong DOM (Lưu) nằm bên phải mà không phải đổi thứ tự Tab.
        "-mx-6 -mb-6 mt-8 flex flex-row-reverse flex-wrap items-center gap-2",
        "border-t border-border bg-surface-subtle px-6 py-4",
        className
      )}
    >
      {children}
    </div>
  );
}

FormPanel.displayName = "FormPanel";
FormActions.displayName = "FormActions";
