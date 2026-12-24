"use client";

import { useState, type PropsWithChildren, type ReactNode } from "react";

import { ArrowLeftIcon, RefreshCw } from "lucide-react";
import {
  useBack,
  useInvalidate,
  useNavigation,
  useResourceParams,
  useUserFriendlyName,
  useTranslate,
} from "@refinedev/core";
import { Button } from "@/shared/ui/button";
import { RowActions, ROW_ACTION_ITEM, useRowActionsMenu } from "@/shared/components/data-table/row-actions";
import { cn } from "@/shared/lib/utils";
import { DeleteButton } from "@/shared/components/buttons/delete";
import { EditButton } from "@/shared/components/buttons/edit";

type ShowViewProps = PropsWithChildren<{
  className?: string;
}>;

export function ShowView({ children, className }: ShowViewProps) {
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

type ShowViewHeaderProps = PropsWithChildren<{
  resource?: string;
  title?: string;
  /** Nội dung nhỏ cạnh tiêu đề: trạng thái, bước của phiếu. */
  meta?: ReactNode;
  /**
   * Cụm nút riêng của màn, thay cho nút Sửa, Xoá mặc định. Dùng cho bản ghi có trạng thái nghiệp vụ,
   * ví dụ phiếu ghi tăng đã hoàn tất thì không ai sửa được dù có quyền.
   */
  actions?: ReactNode;
  /** Menu thao tác riêng của màn, thay cho menu bánh răng mặc định. Màn tự đưa mục Tải lại vào. */
  more?: ReactNode;
  /** `false` ẩn nút Xoá mặc định của bản ghi này theo trạng thái. Quyền vẫn xét ở `hideIfUnauthorized`. */
  canDelete?: boolean;
  /** `false` ẩn nút Sửa của bản ghi này, ví dụ thiết bị đã ra khỏi sổ. */
  canEdit?: boolean;
  wrapperClassName?: string;
  headerClassName?: string;
}>;

export const ShowViewHeader = ({
  resource: resourceFromProps,
  title: titleFromProps,
  meta,
  actions,
  more,
  canDelete = true,
  canEdit = true,
  wrapperClassName,
  headerClassName,
}: ShowViewHeaderProps) => {
  const back = useBack();
  const { list } = useNavigation();

  const getUserFriendlyName = useUserFriendlyName();
  const translate = useTranslate();

  const { resource, identifier } = useResourceParams({
    resource: resourceFromProps,
  });
  const { id: recordItemId } = useResourceParams();

  const resourceName = resource?.name ?? identifier;

  const title =
    titleFromProps ??
    translate(
      `${identifier ?? resource?.name}.titles.show`,
      getUserFriendlyName(
        resource?.meta?.label ?? identifier ?? resource?.name,
        "singular"
      )
    );

  return (
    <div className={cn("flex flex-col", "gap-4", wrapperClassName)}>
      <div
        data-slot="show-header"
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
          <Button data-print="hide" variant="ghost" size="icon" onClick={back} aria-label="Quay lại">
            <ArrowLeftIcon className="h-4 w-4" />
          </Button>
          <div className="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1">
            <h1 className="min-w-0 text-xl leading-7 font-bold tracking-tight break-words sm:text-2xl sm:leading-8">{title}</h1>
            {meta ? <div className="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1">{meta}</div> : null}
          </div>
        </div>

        {/* Các nút tự ẩn khi tài khoản không có quyền (`options.buttons.hideIfUnauthorized`).
            `meta.canDelete` trong `routes.tsx` không được dùng. */}
        <div data-print="hide" className="ms-auto flex max-w-full flex-wrap items-center justify-end gap-2">
          {actions ?? (
            <>
              {canEdit ? <EditButton recordItemId={recordItemId} resource={resourceName} /> : null}
            </>
          )}
          {/* Hàng nút chỉ giữ việc chính, Tải lại và Xoá nằm trong menu bánh răng. Xoá xong thì về danh sách. */}
          {more ?? (
            <RowActions gear label="Thao tác khác">
              <RefreshItem resource={resourceName} id={recordItemId} />
              {canDelete && !actions ? (
                <DeleteButton
                  recordItemId={recordItemId}
                  resource={resourceName}
                  onSuccess={() => {
                    if (resourceName) list(resourceName);
                  }}
                />
              ) : null}
            </RowActions>
          )}
        </div>
      </div>
    </div>
  );
};

/** Mục "Tải lại" trong menu: đọc lại bản ghi đang xem rồi đóng menu. */
export function RefreshItem({ resource, id }: { resource?: string; id?: string | number }) {
  const invalidate = useInvalidate();
  const menu = useRowActionsMenu();
  const [busy, setBusy] = useState(false);
  return (
    <Button type="button" variant="ghost" size="sm" className={ROW_ACTION_ITEM} disabled={busy || !resource}
      onClick={async () => {
        setBusy(true);
        try {
          await invalidate({ resource, id, invalidates: ["detail"] });
        } finally {
          setBusy(false);
          menu?.close();
        }
      }}>
      <RefreshCw className={cn(busy && "animate-spin")} />
      Tải lại
    </Button>
  );
}

ShowView.displayName = "ShowView";
