"use client";

import { createContext, useCallback, useContext, useState, useSyncExternalStore, type PropsWithChildren, type ReactNode } from "react";
import { createPortal } from "react-dom";

import type { BaseRecord, HttpError } from "@refinedev/core";
import { useResourceParams, useTranslate, useUserFriendlyName } from "@refinedev/core";
import type { UseTableReturnType } from "@refinedev/react-table";
import { DataTableMoreActions } from "@/shared/components/data-table/data-table-actions";
import { CreateButton } from "@/shared/components/buttons/create";
import { cn } from "@/shared/lib/utils";

type ListViewProps = PropsWithChildren<{
  className?: string;
}>;

/**
 * Chỗ đặt nút của tiêu đề (Thêm mới) trong hàng công cụ của bảng. Màn là tab của phân hệ thì tiêu đề bị ẩn,
 * `ListViewHeader` đưa nút qua portal vào `ListToolbar`. Màn không có `ListToolbar` thì nút vẫn ở hàng tiêu đề.
 */
const ListActionsSlot = createContext<{ slot: HTMLElement | null; setSlot: (el: HTMLElement | null) => void } | null>(null);

/**
 * Phần của màn đặt vào hàng công cụ của bảng: `lead` đứng ngay sau ô tìm, `trail` đứng đầu cụm bên phải.
 * `ListToolbar` tự vẽ cả hai, bảng tự dựng hàng công cụ thì dùng `ToolbarLead` và `ToolbarTrail`.
 */
type ToolbarExtrasValue = {
  lead?: ReactNode;
  trail?: ReactNode;
  /** Các `DropdownMenuItem` của màn, đưa vào menu bánh răng. */
  menu?: ReactNode;
};
const ToolbarExtras = createContext<ToolbarExtrasValue>({});

export function ToolbarExtrasProvider({ lead, trail, menu, children }: PropsWithChildren<ToolbarExtrasValue>) {
  return <ToolbarExtras.Provider value={{ lead, trail, menu }}>{children}</ToolbarExtras.Provider>;
}
export const useToolbarMenu = () => useContext(ToolbarExtras).menu;
/** Cho bảng muốn thêm mục riêng: đọc ra rồi bọc lại bằng `ToolbarExtrasProvider`. */
export const useToolbarExtras = () => useContext(ToolbarExtras);
/**
 * Chỗ trong hàng công cụ để cột lọc bên trái đưa ô lọc của nó lên qua portal. Chỗ này có sau khi bảng vẽ xong
 * và đổi theo chế độ xem, nên các ô tự báo vào một kho nhỏ để `useToolbarFilterSlot` đọc.
 * Có nhiều ô cùng lúc (bảng trong hộp thoại) thì lấy ô gắn trước.
 */
let filterSlots: HTMLElement[] = [];
const filterSlotListeners = new Set<() => void>();
const notifyFilterSlot = () => filterSlotListeners.forEach((l) => l());
const attachFilterSlot = (el: HTMLSpanElement) => {
  filterSlots = [...filterSlots, el];
  notifyFilterSlot();
  return () => {
    filterSlots = filterSlots.filter((x) => x !== el);
    notifyFilterSlot();
  };
};
const subscribeFilterSlot = (listener: () => void) => {
  filterSlotListeners.add(listener);
  return () => void filterSlotListeners.delete(listener);
};
export const useToolbarFilterSlot = () =>
  useSyncExternalStore(subscribeFilterSlot, () => filterSlots[0] ?? null, () => null);
export const ToolbarLead = () => (
  <>
    <span ref={attachFilterSlot} className="contents" />
    {useContext(ToolbarExtras).lead}
  </>
);
export const ToolbarTrail = () => <>{useContext(ToolbarExtras).trail}</>;
/** Dùng thay `ToolbarLead` khi màn muốn bọc riêng các ô lọc: đây là chỗ đặt ô lọc. */
export const ToolbarFilterSlot = () => <span ref={attachFilterSlot} className="contents" />;
/** Phần `lead`, đứng sau ô lọc. */
export const ToolbarLeadExtras = () => <>{useContext(ToolbarExtras).lead}</>;

/** Đang nằm trong `ListView` thì `DataTable` tự cao kín cửa sổ. */
export const useInListView = () => !!useContext(ListActionsSlot);

export function ListView({ children, className }: ListViewProps) {
  const [slot, setSlot] = useState<HTMLElement | null>(null);
  return (
    <ListActionsSlot.Provider value={{ slot, setSlot }}>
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
    </ListActionsSlot.Provider>
  );
}

type ListHeaderProps = PropsWithChildren<{
  resource?: string;
  title?: string;
  canCreate?: boolean;
  /** Các nút thêm cạnh nút Thêm mới. */
  actions?: ReactNode;
  headerClassName?: string;
  wrapperClassName?: string;
}>;

export const ListViewHeader = ({
  canCreate,
  resource: resourceFromProps,
  title: titleFromProps,
  actions,
  wrapperClassName,
  headerClassName,
}: ListHeaderProps) => {
  const getUserFriendlyName = useUserFriendlyName();
  const translate = useTranslate();

  const { resource, identifier, resources } = useResourceParams({
    resource: resourceFromProps,
  });
  const resourceName = identifier ?? resource?.name;

  const isCreateButtonVisible = canCreate ?? !!resource?.create;

  const title =
    titleFromProps ??
    translate(
      `${identifier ?? resource?.name}.titles.list`,
      getUserFriendlyName(
        resource?.meta?.label ?? identifier ?? resource?.name,
        "plural"
      )
    );

  const hasActions = isCreateButtonVisible || actions;
  const slotCtx = useContext(ListActionsSlot);
  // Màn là một tab của phân hệ (cha có `meta.module`) thì thanh tab đã có tên màn, tiêu đề chỉ giữ cho trình đọc
  // màn hình. Trang Quy trình (`meta.process`) vẫn hiện tiêu đề.
  const parentName = resource?.meta?.parent as string | undefined;
  const inModule = !!resources.find((r) => r.name === parentName)?.meta?.module;
  const hideTitle = !resource?.meta?.process && (inModule || (!titleFromProps && !!resource?.meta?.tabLabel));

  const actionNodes = hasActions ? (
    <>
      {actions}
      {isCreateButtonVisible && <CreateButton resource={resourceName} />}
    </>
  ) : null;

  // Tiêu đề ẩn thì nút đi vào hàng công cụ. Không có nút nào thì không vẽ hàng, vì hàng rỗng vẫn chiếm khoảng cách.
  if (hideTitle && (slotCtx?.slot || !actionNodes)) {
    return (
      <>
        <h1 className="sr-only">{title}</h1>
        {actionNodes && slotCtx?.slot ? createPortal(actionNodes, slotCtx.slot) : null}
      </>
    );
  }

  return (
    <div className={cn("flex flex-col", "gap-3", wrapperClassName)}>
      <div
        className={cn(
          "flex",
          "flex-wrap",
          "items-start",
          "justify-between",
          "gap-x-4 gap-y-3",
          headerClassName
        )}
      >
        <div className={cn("max-w-full min-w-0 flex-auto", hideTitle && "sr-only")}>
          <h1 className="text-2xl leading-8 font-bold tracking-tight break-words sm:text-3xl sm:leading-9">
            {title}
          </h1>
        </div>
        {hasActions && (
          <div data-print="hide" className={cn("flex max-w-full flex-wrap items-center gap-2", hideTitle && "ms-auto")}>
            {actionNodes}
          </div>
        )}
      </div>
    </div>
  );
};

/**
 * Hàng công cụ giữa tiêu đề và bảng: ô tìm, bộ lọc ngay bên cạnh, cụm nút bên phải.
 * Nút của màn (Thêm mới, Lập phiếu) đứng đầu cụm bên phải. Truyền `table` thì có sẵn nút bánh răng.
 */
export function ListToolbar<TData extends BaseRecord>({
  table,
  search,
  filters,
  actions,
  className,
  searchClassName,
}: {
  /** Truyền vào thì có nút bánh răng của bảng. */
  table?: UseTableReturnType<TData, HttpError>;
  search?: ReactNode;
  filters?: ReactNode;
  actions?: ReactNode;
  className?: string;
  /** Bề rộng ô tìm của riêng màn, ví dụ `sm:max-w-sm`. */
  searchClassName?: string;
}) {
  const extras = useContext(ToolbarExtras);
  const hasActions = Boolean(actions) || Boolean(table) || Boolean(extras.trail);
  const slotCtx = useContext(ListActionsSlot);
  const setSlot = slotCtx?.setSlot;
  // Ô nhận nút của tiêu đề (xem `ListActionsSlot`).
  const slotRef = useCallback((el: HTMLElement | null) => setSlot?.(el), [setSlot]);
  if (!search && !filters && !hasActions && !slotCtx) return null;

  return (
    <div
      data-print="hide"
      className={cn("flex flex-wrap items-center gap-2 [&_[data-slot=input]]:rounded-full [&_[data-slot=select-trigger]]:rounded-full", className)}
    >
      {search && (
        <div className={cn("min-w-0 flex-1 sm:max-w-xl", extras.lead ? "basis-40" : "basis-72", searchClassName)}>{search}</div>
      )}
      <ToolbarLead />
      {filters}
      {hasActions || slotCtx ? (
        // Chỉ dồn phải từ `sm`, màn hẹp hơn thì nút xuống hàng và đứng bên trái.
        <div className="flex flex-wrap items-center gap-2 sm:ms-auto">
          {/* Nút chính của màn, đứng đầu cụm. */}
          {slotCtx ? <span ref={slotRef} className="contents" /> : null}
          {extras.trail}
          {actions}
          {/* Nút bánh răng: làm mới, cột, nhập, xuất và các mục riêng của màn. */}
          {table && <DataTableMoreActions table={table} extraItems={extras.menu} />}
        </div>
      ) : null}
    </div>
  );
}

ListToolbar.displayName = "ListToolbar";

ListView.displayName = "ListView";
