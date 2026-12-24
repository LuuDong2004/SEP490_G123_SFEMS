import React, { type ComponentProps } from "react";
import { useTable } from "@refinedev/react-table";
import { createColumnHelper } from "@tanstack/react-table";
import { CheckCheckIcon } from "lucide-react";

import {
  DataTable,
  RESIZABLE_COLUMN_DEFAULTS,
} from "@/shared/components/data-table/data-table";
import { DataTableQuickFilter } from "@/shared/components/data-table/data-table-quick-filter";
import {
  ListToolbar,
  ListView,
  ListViewHeader,
} from "@/shared/components/views/list-view";
import { DeleteButton } from "@/shared/components/buttons/delete";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { useNotifications, type Notification } from "@/shared/hooks/use-notifications";
import { cn } from "@/shared/lib/utils";
import { formatDateTime, DEFAULT_PAGE_SIZE } from "@/shared/lib/format";

/** Màu nhãn theo mức thông báo. */
const LEVEL_VARIANT: Record<
  Notification["level"],
  ComponentProps<typeof Badge>["variant"]
> = {
  INFO: "info",
  SUCCESS: "success",
  WARNING: "warning",
  ERROR: "destructive",
};

const LEVEL_LABELS: Record<Notification["level"], string> = {
  INFO: "Thông tin",
  SUCCESS: "Thành công",
  WARNING: "Cảnh báo",
  ERROR: "Lỗi",
};

/**
 * Màn thông báo của người dùng. Chỉ có danh sách và xoá, thông báo do hệ thống tạo. API chỉ trả thông báo của tài
 * khoản đang đăng nhập.
 */
export const NotificationList = () => {
  // Dùng chung hook với chuông thông báo nên đánh dấu đã đọc ở đây thì số trên chuông cũng đổi.
  const { markRead, markAllRead, unreadCount, refresh } = useNotifications();

  const columns = React.useMemo(() => {
    const columnHelper = createColumnHelper<Notification>();

    return [
      columnHelper.accessor("level", {
        id: "level",
        header: "Mức",
        enableSorting: true,
        // Tệp Excel ghi nhãn như trên màn hình.
        meta: { exportValue: (r: Notification) => LEVEL_LABELS[r.level] },
        cell: ({ getValue }) => {
          const level = getValue();
          return (
            <Badge variant={LEVEL_VARIANT[level]} dot>
              {LEVEL_LABELS[level]}
            </Badge>
          );
        },
        size: 120,
      }),
      columnHelper.accessor("title", {
        id: "title",
        enableResizing: true,
        header: "Tiêu đề",
        enableSorting: true,
        cell: ({ row }) => (
          <div className="flex flex-col gap-0.5">
            <span className={cn("text-sm", !row.original.read && "font-semibold")}>
              {row.original.title}
            </span>
            {row.original.body && (
              <span className="line-clamp-1 text-xs text-muted-foreground">
                {row.original.body}
              </span>
            )}
          </div>
        ),
      }),
      columnHelper.accessor("createdAt", {
        id: "createdAt",
        header: "Thời điểm nhận",
        enableSorting: true,
        meta: { exportValue: (r: Notification) => formatDateTime(r.createdAt) },
        cell: ({ getValue }) => (
          <span className="text-sm text-muted-foreground">
            {formatDateTime(getValue())}
          </span>
        ),
        size: 200,
      }),
      columnHelper.display({
        id: "actions",
        header: "Thao tác",
        enableSorting: false,
        // Không dùng `actionsColumnWidth(2)` vì công thức đó dành cho nút chỉ có biểu tượng, còn nút đánh dấu đã đọc có
        // chữ.
        size: 176,
        minSize: 176,
        cell: ({ row }) => (
          <div className="flex items-center gap-1">
            {!row.original.read && (
              <Button
                variant="outline"
                size="sm"
                className="h-8 gap-1.5 text-xs"
                onClick={() => void markRead(row.original.id)}
              >
                <CheckCheckIcon className="size-3.5" />
                Đánh dấu đã đọc
              </Button>
            )}
            <DeleteButton recordItemId={row.original.id} record={row.original} iconOnly size="icon-sm" />
          </div>
        ),
      }),
    ];
  }, [markRead]);

  const table = useTable<Notification>({
    columns,
    // Kéo vạch ở tiêu đề cột để đổi độ rộng, nhấp đúp để về mặc định. Cột nào cho kéo thì đặt `enableResizing: true`.
    enableColumnResizing: true,
    columnResizeMode: "onChange",
    defaultColumn: RESIZABLE_COLUMN_DEFAULTS,
    // Ghim cột thao tác bên phải để không bị cuộn mất khi bảng rộng hơn khung.
    initialState: {
      columnPinning: { right: ["actions"] },
    },
    refineCoreProps: {
      syncWithLocation: true,
      pagination: { pageSize: DEFAULT_PAGE_SIZE },
    },
  });

  // Số chưa đọc trên chuông không theo bảng này. Các dòng thay đổi (xoá, lọc, đổi trang) thì đọc lại số đó.
  const rowsUpdatedAt = table.refineCore.tableQuery.dataUpdatedAt;
  React.useEffect(() => {
    refresh();
  }, [rowsUpdatedAt, refresh]);

  return (
    <ListView>
      <ListViewHeader />
      <DataTable
        table={table}
        empty={{ title: "Chưa có thông báo nào", description: "Phiếu chờ duyệt, kết quả duyệt, đợt kiểm kê mới sẽ báo ở đây." }}
        toolbar={
          <>
            <ListToolbar
              table={table}
              search={<DataTableQuickFilter table={table} />}
              actions={
                unreadCount > 0 && (
                  <Button
                    variant="outline"
                    onClick={() => void markAllRead()}
                    className="gap-1.5"
                  >
                    <CheckCheckIcon className="size-4" />
                    Đánh dấu tất cả đã đọc ({unreadCount})
                  </Button>
                )
              }
            />
          </>
        }
      />
    </ListView>
  );
};
