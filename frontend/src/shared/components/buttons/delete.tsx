"use client";

import React from "react";
import {
  type BaseKey,
  type DeleteOneResponse,
  useDeleteButton,
} from "@refinedev/core";
import { Loader2, Trash } from "lucide-react";
import { Button } from "@/shared/ui/button";
import { cn } from "@/shared/lib/utils";
import { ROW_ACTION_ITEM, useRowActionsMenu } from "@/shared/components/data-table/row-actions";
import { AlertDialog, AlertDialogTrigger } from "@/shared/ui/alert-dialog";
import { ConfirmContent } from "@/shared/components/confirm/confirm-content";
import { useScreenName } from "@/shared/hooks/use-screen-name";
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@/shared/ui/tooltip";

type DeleteButtonProps = {
  /** Tên resource, mặc định lấy theo route. */
  resource?: string;
  /** Id bản ghi, mặc định lấy `:id` trên URL. */
  recordItemId?: BaseKey;
  /** Cấu hình kiểm tra quyền của nút. */
  accessControl?: {
    enabled?: boolean;
    hideIfUnauthorized?: boolean;
  };
  /** Tham số thêm gửi kèm lệnh xoá. */
  meta?: Record<string, unknown>;
  /** Nút vuông chỉ có biểu tượng, chữ chuyển sang tooltip và `aria-label`. */
  iconOnly?: boolean;
  /** Gọi sau khi xoá xong. Trang chi tiết dùng để chuyển đi nơi khác, danh sách thì Refine tự tải lại. */
  onSuccess?: (value: DeleteOneResponse) => void;
  /** Bản ghi sắp xoá, để hộp xác nhận gọi đúng tên. Không truyền thì hỏi chung, ví dụ "Xoá phòng này?". */
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  record?: any;
  /** Tên gọi loại bản ghi trong câu hỏi, ví dụ "phiếu". Dùng khi nhãn của resource không phải danh từ. */
  noun?: string;
} & Omit<React.ComponentProps<typeof Button>, "onSuccess">;

export const DeleteButton = React.forwardRef<
  React.ComponentRef<typeof Button>,
  DeleteButtonProps
>(({ resource, recordItemId, accessControl, meta, children, iconOnly, onSuccess, record, noun: nounOverride, ...rest }, ref) => {
  const {
    hidden,
    disabled,
    loading,
    onConfirm,
    label,
    confirmOkLabel: defaultConfirmOkLabel,
  } = useDeleteButton({
    resource,
    id: recordItemId,
    accessControl,
    meta,
    onSuccess,
  });
  const menu = useRowActionsMenu();
  const [open, setOpenState] = React.useState(false);
  // Nằm trong menu "⋯" thì giữ menu mở khi hộp xác nhận đang mở, vì đóng menu là gỡ luôn nút và hộp thoại.
  const setOpen = (o: boolean) => {
    setOpenState(o);
    menu?.hold(o);
  };
  const screen = useScreenName(resource);
  const noun = nounOverride ?? screen.noun;
  const named: string | undefined = record?.name ?? record?.fullName ?? record?.title ?? record?.code ?? record?.username ?? undefined;

  const isDisabled = disabled || rest.disabled || loading;
  const isHidden = hidden || rest.hidden;

  if (isHidden) return null;

  const confirmOkText = defaultConfirmOkLabel;

  const trigger = menu ? (
    <AlertDialogTrigger asChild>
      <Button
        {...rest}
        ref={ref}
        disabled={isDisabled}
        variant="ghost"
        size="sm"
        className={cn(ROW_ACTION_ITEM, "text-destructive hover:bg-destructive-subtle hover:text-destructive", rest.className)}
      >
        {loading ? <Loader2 className="animate-spin" /> : <Trash />}
        {label}
      </Button>
    </AlertDialogTrigger>
  ) : (
    <AlertDialogTrigger asChild>
      {/* Bọc span để vẫn bấm được khi nút bị khoá. */}
      <span>
        <Button
          {...rest}
          ref={ref}
          disabled={isDisabled}
          // Nút chỉ có biểu tượng nằm trên từng dòng của bảng nên chỉ chuyển đỏ khi rê chuột hoặc focus.
          variant={rest.variant ?? (iconOnly ? "ghost" : "destructive")}
          className={cn(
            iconOnly &&
              !rest.variant && [
                "text-muted-foreground",
                "hover:bg-destructive hover:text-destructive-foreground",
                "focus-visible:bg-destructive focus-visible:text-destructive-foreground",
              ],
            rest.className
          )}
          size={rest.size ?? (iconOnly ? "icon" : undefined)}
          aria-label={rest["aria-label"] ?? (iconOnly ? label : undefined)}
        >
          {loading && (
            <Loader2
              className={cn("h-4 w-4 animate-spin", !iconOnly && "mr-2")}
            />
          )}
          {children ??
            (iconOnly ? (
              !loading && <Trash className="size-4" />
            ) : (
              <div className="flex items-center gap-2 font-semibold">
                <Trash className="h-4 w-4" />
                <span>{label}</span>
              </div>
            ))}
        </Button>
      </span>
    </AlertDialogTrigger>
  );

  return (
    <AlertDialog open={open} onOpenChange={setOpen}>
      {iconOnly && !menu ? (
        <Tooltip>
          <TooltipTrigger asChild>{trigger}</TooltipTrigger>
          <TooltipContent>{label}</TooltipContent>
        </Tooltip>
      ) : (
        trigger
      )}
      <ConfirmContent
        tone="danger"
        title={named ? <>Xoá {noun || "mục"} <span className="break-words">“{named}”</span>?</> : `Xoá ${noun || "mục"} này?`}
        description="Xoá rồi không khôi phục được."
        cancelLabel="Không xoá"
        confirmLabel={confirmOkText}
        busy={loading}
        onConfirm={() => {
          if (typeof onConfirm === "function") onConfirm();
          setOpen(false);
        }}
      />
    </AlertDialog>
  );
});

DeleteButton.displayName = "DeleteButton";
