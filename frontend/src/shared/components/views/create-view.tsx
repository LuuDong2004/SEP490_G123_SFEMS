"use client";

import { cn } from "@/shared/lib/utils";
import {
  useBack,
  useResourceParams,
  useUserFriendlyName,
  useTranslate,
} from "@refinedev/core";
import type { PropsWithChildren, ReactNode } from "react";
import { Button } from "@/shared/ui/button";
import { ArrowLeftIcon } from "lucide-react";

type CreateViewProps = PropsWithChildren<{
  className?: string;
}>;

export function CreateView({ children, className }: CreateViewProps) {
  return (
    <div
      className={cn(
        "flex flex-col",
        "gap-4",
        // Hiệu ứng vào màn đặt ở đây để chỉ chạy khi màn được mount, mở hộp thoại trên danh sách thì danh sách
        // không chạy lại.
        "screen-enter screen-enter-stagger",
        className
      )}
    >
      {children}
    </div>
  );
}

type CreateHeaderProps = PropsWithChildren<{
  /** Hàm của nút quay lại, mặc định lùi lịch sử trình duyệt. */
  onBack?: () => void;
  resource?: string;
  title?: string;
  /** Nội dung nhỏ cạnh tiêu đề: trạng thái, bước của phiếu. */
  meta?: ReactNode;
  /** Các nút của trang (Lưu nháp, Trình), nằm bên phải hàng tiêu đề. */
  actionsSlot?: ReactNode;
  wrapperClassName?: string;
  headerClassName?: string;
}>;

export const CreateViewHeader = ({
  onBack,
  resource: resourceFromProps,
  title: titleFromProps,
  meta,
  actionsSlot,
  wrapperClassName,
  headerClassName,
}: CreateHeaderProps) => {
  const back = useBack();

  const getUserFriendlyName = useUserFriendlyName();
  const translate = useTranslate();

  const { resource, identifier } = useResourceParams({
    resource: resourceFromProps,
  });

  // Tên số ít vì màn này làm việc với một bản ghi.
  const title =
    titleFromProps ??
    translate(
      `${identifier ?? resource?.name}.titles.create`,
      getUserFriendlyName(
        resource?.meta?.label ?? identifier ?? resource?.name,
        "singular"
      )
    );

  return (
    <div className={cn("flex flex-col", "gap-4", wrapperClassName)}>
      <div
        className={cn(
          "flex",
          "gap-1",
          "items-center",
          "-ml-2.5",
          headerClassName
        )}
      >
        <Button type="button" data-print="hide" variant="ghost" size="icon" onClick={onBack ?? back} aria-label="Quay lại">
          <ArrowLeftIcon className="h-4 w-4" />
        </Button>
        <div className="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1">
          <h1 className="min-w-0 text-xl leading-7 font-bold tracking-tight break-words sm:text-2xl sm:leading-8">{title}</h1>
          {meta ? <div className="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1">{meta}</div> : null}
        </div>
        {actionsSlot ? (
          <div data-print="hide" className="ms-auto flex max-w-full flex-wrap items-center justify-end gap-2">{actionsSlot}</div>
        ) : null}
      </div>
    </div>
  );
};

CreateView.displayName = "CreateView";
