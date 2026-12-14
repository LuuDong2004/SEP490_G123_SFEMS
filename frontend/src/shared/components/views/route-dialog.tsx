"use client";

import type { ComponentProps, PropsWithChildren, ReactNode } from "react";
import { useGo, useListButton } from "@refinedev/core";

import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog";
import { useConfirmDiscard } from "@/shared/components/form/unsaved-changes-guard";
import { cn } from "@/shared/lib/utils";

type RouteDialogProps = PropsWithChildren<{
  /** Tiêu đề hộp thoại. */
  title: ReactNode;
  /** Dòng phụ dưới tiêu đề. Luôn phải có vì Radix dùng để mô tả hộp thoại cho trình đọc màn hình. */
  description: ReactNode;
  /** Hàng nút dưới phần nội dung cuộn. */
  footer?: ReactNode;
  /** Class thêm cho hộp thoại. */
  className?: string;
  /** Cỡ hộp thoại (`DialogContent`). Form nhiều cột dùng `wideFit` hoặc `wide`, không tự đặt `max-w-*`. */
  size?: ComponentProps<typeof DialogContent>["size"];
  /** Class thêm cho phần nội dung cuộn. */
  bodyClassName?: string;
}>;

/**
 * Hộp thoại là một route con của danh sách (xem `routes.tsx`), nên bảng phía sau giữ nguyên bộ lọc và trang.
 * Đóng bằng cách nào cũng là quay về danh sách bằng `replace`, để nút Back của trình duyệt không mở lại hộp thoại.
 * `UnsavedChangesGuard` không chặn `replace` nên ở đây phải tự hỏi qua `useConfirmDiscard`.
 */
export function RouteDialog({
  title,
  description,
  footer,
  className,
  size,
  bodyClassName,
  children,
}: RouteDialogProps) {
  const go = useGo();
  const { to: listUrl } = useListButton({});
  const confirmDiscard = useConfirmDiscard();

  return (
    <Dialog
      open
      onOpenChange={(open) => {
        if (!open) {
          confirmDiscard(() => go({ to: listUrl, type: "replace" }));
        }
      }}
    >
      <DialogContent
        size={size}
        className={cn(
          "gap-0 overflow-hidden p-0",
          className
        )}
      >
        <DialogHeader className="border-b px-6 py-4 pr-12">
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>{description}</DialogDescription>
        </DialogHeader>

        <div className={cn("flex-1 overflow-y-auto px-6 py-5", bodyClassName)}>
          {children}
        </div>

        {footer ? (
          <DialogFooter className="border-t px-6 py-4">{footer}</DialogFooter>
        ) : null}
      </DialogContent>
    </Dialog>
  );
}

RouteDialog.displayName = "RouteDialog";
