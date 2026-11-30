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
        // Screen entrance. Lives here rather than on a route wrapper so
        // it fires when a screen actually mounts — opening a route dialog
        // over a list leaves the list, and its animation, alone.
        "screen-enter screen-enter-stagger",
        className
      )}
    >
      {children}
    </div>
  );
}

type EditViewHeaderProps = PropsWithChildren<{
  /** Nút quay lại đi tới đâu — mặc định lùi lịch sử trình duyệt; form phiếu ghi tăng về danh sách. */
  onBack?: () => void;
  resource?: string;
  title?: string;
  /** Cạnh tiêu đề: trạng thái, bước của phiếu… — nhỏ, cùng hàng. */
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

  // Singular, like `ShowViewHeader` and unlike `ListViewHeader`: this screen is
  // about the one record being edited, not about the collection. The plural it
  // used to ask for went unnoticed only because no page rendered this header.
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
          // Không đủ chỗ cho cả tiêu đề lẫn nút thì nút xuống hàng dưới, không bóp tiêu đề.
          "flex-wrap",
          "gap-x-1 gap-y-2",
          "items-center",
          "justify-between",
          "-ml-2.5",
          headerClassName
        )}
      >
        <div className="flex max-w-full min-w-0 items-center gap-1">
          {/* Nút "Quay lại" */}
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
          {/* Nút "Tải lại" */}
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
