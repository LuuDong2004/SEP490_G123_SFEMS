"use client";

import { cn } from "@/shared/lib/utils";
import {
  useBack,
  useResourceParams,
  useUserFriendlyName,
  useTranslate,
} from "@refinedev/core";
import type { PropsWithChildren } from "react";
import { Button } from "@/shared/ui/button";
import { RefreshButton } from "@/shared/components/buttons/refresh";
import { ArrowLeftIcon } from "lucide-react";

type EditViewProps = PropsWithChildren<{
  className?: string;
}>;

export function EditView({ children, className }: EditViewProps) {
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

type EditViewHeaderProps = PropsWithChildren<{
  /** Hàm của nút quay lại, mặc định lùi lịch sử trình duyệt. */
  onBack?: () => void;
  resource?: string;
  title?: string;
  /** Nội dung nhỏ cạnh tiêu đề: trạng thái, bước của phiếu. */
  meta?: React.ReactNode;
  wrapperClassName?: string;
  headerClassName?: string;
  actionsSlot?: React.ReactNode;
}>;

export const EditViewHeader = ({
  onBack,
  resource: resourceFromProps,
  title: titleFromProps,
  meta,
  actionsSlot,
  wrapperClassName,
  headerClassName,
}: EditViewHeaderProps) => {
  const back = useBack();

  const getUserFriendlyName = useUserFriendlyName();
  const translate = useTranslate();

  const { resource, identifier } = useResourceParams({
    resource: resourceFromProps,
  });
  const { id: recordItemId } = useResourceParams();

  const resourceName = resource?.name ?? identifier;

  // Tên số ít vì màn này làm việc với một bản ghi.
  const title =
    titleFromProps ??
    translate(
      `${identifier ?? resource?.name}.titles.edit`,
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
          // Không đủ chỗ thì nút xuống hàng dưới.
          "flex-wrap",
          "gap-x-1 gap-y-2",
          "items-center",
          "justify-between",
          "-ml-2.5",
          headerClassName
        )}
      >
        <div className="flex max-w-full min-w-0 items-center gap-1">
          <Button type="button" data-print="hide" variant="ghost" size="icon" onClick={onBack ?? back} aria-label="Quay lại">
            <ArrowLeftIcon className="h-4 w-4" />
          </Button>
          <div className="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1">
            <h1 className="min-w-0 text-xl leading-7 font-bold tracking-tight break-words sm:text-2xl sm:leading-8">{title}</h1>
            {meta ? <div className="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1">{meta}</div> : null}
          </div>
        </div>

        <div data-print="hide" className="ms-auto flex max-w-full flex-wrap items-center justify-end gap-2">
          {actionsSlot}
          <RefreshButton
            variant="outline"
            recordItemId={recordItemId}
            resource={resourceName}
          />
        </div>
      </div>
    </div>
  );
};

EditView.displayName = "EditView";
