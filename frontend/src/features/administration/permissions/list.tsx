import { DEFAULT_PAGE_SIZE } from "@/shared/lib/format";
import { useTable } from "@refinedev/react-table";
import { createColumnHelper } from "@tanstack/react-table";
import React from "react";

import {
  actionsColumnWidth,
  DataTable,
  RESIZABLE_COLUMN_DEFAULTS,
} from "@/shared/components/data-table/data-table";
import { DataTableQuickFilter } from "@/shared/components/data-table/data-table-quick-filter";
import {
  ListToolbar,
  ListView,
  ListViewHeader,
} from "@/shared/components/views/list-view";
import { ShowButton } from "@/shared/components/buttons/show";
import { Badge } from "@/shared/ui/badge";
import {
  ACTION_LABELS,
  ACTION_VARIANTS,
  humanizeResource,
  splitPermissionCode,
  type Permission,
} from "@/domains/permission/types";

/** Màn danh sách mã quyền (`/permissions`). */
export const PermissionList = () => {
  const columns = React.useMemo(() => {
    const columnHelper = createColumnHelper<Permission>();

    return [
      columnHelper.accessor("code", {
        id: "code",
        enableResizing: true,
        header: "Mã",
        enableSorting: true,
        // Hiện nguyên mã quyền, đúng chuỗi mà @PreAuthorize và access control dùng.
        cell: ({ getValue }) => (
          <span className="font-mono text-xs">{getValue()}</span>
        ),
      }),
      columnHelper.display({
        id: "resource",
        header: "Tài nguyên",
        // Tệp Excel ghi đúng chữ trên màn hình, không để ô trống.
        meta: {
          exportValue: (r: Permission) => {
            const { resource, action } = splitPermissionCode(r.code);
            return `${humanizeResource(resource)} · ${ACTION_LABELS[action] ?? action}`;
          },
        },
        // Không sắp xếp được vì suy từ mã, API không có cột này.
        enableSorting: false,
        cell: ({ row }) => {
          const { resource, action } = splitPermissionCode(row.original.code);
          return (
            <div className="flex items-center gap-2">
              <span className="text-sm">{humanizeResource(resource)}</span>
              <Badge
                variant={ACTION_VARIANTS[action] ?? "outline"}
                className="text-[0.625rem]"
              >
                {ACTION_LABELS[action] ?? action}
              </Badge>
            </div>
          );
        },
        size: 220,
      }),
      columnHelper.accessor("name", {
        id: "name",
        enableResizing: true,
        header: "Tên",
        enableSorting: true,
        cell: ({ row }) => (
          <div className="flex items-center gap-2">
            <span className="font-medium">{row.original.name}</span>
            {row.original.systemPermission && (
              <Badge variant="secondary" className="text-[0.625rem]">
                Hệ thống
              </Badge>
            )}
          </div>
        ),
      }),
      columnHelper.accessor("description", {
        id: "description",
        enableResizing: true,
        header: "Mô tả",
        enableSorting: false,
        meta: { exportValue: (r: Permission) => r.description ?? "Không có mô tả" },
        cell: ({ getValue }) => (
          <span className="text-muted-foreground text-sm">
            {getValue() ?? "Không có mô tả"}
          </span>
        ),
      }),
      columnHelper.display({
        id: "actions",
        header: "Thao tác",
        // Chỉ xem: API không có sửa, xoá mã quyền.
        cell: ({ row }) => (
          <div className="flex gap-1">
            <ShowButton recordItemId={row.original.id} iconOnly size="icon-sm" />
          </div>
        ),
        enableSorting: false,
        ...actionsColumnWidth(1),
      }),
    ];
  }, []);

  const table = useTable({
    columns,
    // Kéo vạch ở tiêu đề để đổi độ rộng cột, bấm đúp để về mặc định. Cột nào cần thì bật `enableResizing: true`.
    enableColumnResizing: true,
    columnResizeMode: "onChange",
    defaultColumn: RESIZABLE_COLUMN_DEFAULTS,
    // Ghim cột thao tác bên phải để không bị cuộn mất khi bảng rộng.
    initialState: {
      columnPinning: { right: ["actions"] },
    },
    refineCoreProps: {
      syncWithLocation: true,
      pagination: { pageSize: DEFAULT_PAGE_SIZE },
    },
  });

  return (
    <ListView>
      <ListViewHeader />
      <DataTable
        table={table}
        toolbar={
          <>
            <ListToolbar
              table={table}
              search={<DataTableQuickFilter table={table} />}
            />
          </>
        }
      />
    </ListView>
  );
};
