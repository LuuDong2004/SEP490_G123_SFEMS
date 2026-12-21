import { Suspense } from "react";
import { RowActions, ROW_ACTIONS_COLUMN } from "@/shared/components/data-table/row-actions";
import { useTable } from "@refinedev/react-table";
import { createColumnHelper } from "@tanstack/react-table";
import React from "react";
import { Outlet } from "react-router";

import {
  DataTable,
  RESIZABLE_COLUMN_DEFAULTS,
} from "@/shared/components/data-table/data-table";
import { DataTableQuickFilter } from "@/shared/components/data-table/data-table-quick-filter";
import { FilterField, FilterPopover, OptionChoices } from "@/shared/components/data-table/filter-popover";
import { RefFilter, SchoolFilter } from "@/shared/components/data-table/ref-filter";
import { CircleDot, ShieldCheck } from "lucide-react";
import {
  ListToolbar,
  ListView,
  ListViewHeader,
} from "@/shared/components/views/list-view";
import { EditButton } from "@/shared/components/buttons/edit";
import { ShowButton } from "@/shared/components/buttons/show";
import { Badge } from "@/shared/ui/badge";
import type { User } from "@/domains/user/types";
import { STATUS_LABELS } from "@/domains/user/types";
import { USER_STATUS_VARIANTS as STATUS_VARIANTS } from "@/shared/lib/status-variants";
import { formatDate, DEFAULT_PAGE_SIZE } from "@/shared/lib/format";

/** Màn danh sách tài khoản người dùng (`/users`). */
export const UserList = () => {
  const columns = React.useMemo(() => {
    const columnHelper = createColumnHelper<User>();

    return [
      columnHelper.accessor("username", {
        id: "username",
        size: 150,
        enableResizing: true,
        header: "Tên đăng nhập",
        enableSorting: true,
        // Chỉ hiện một dòng, email xem ở trang chi tiết.
        cell: ({ row }) => <span className="font-medium">{row.original.username}</span>,
      }),
      columnHelper.accessor("fullName", {
        id: "fullName",
        size: 220,
        meta: { fill: true },
        enableResizing: true,
        header: "Họ tên",
        enableSorting: true,
      }),
      columnHelper.accessor((row) => row.school?.name ?? null, {
        // Trường nằm ở bảng con user_schools nên không sắp theo cột này.
        id: "school.name",
        size: 220,
        enableResizing: true,
        header: "Trường công tác",
        enableSorting: false,
        // Tệp Excel (BC-06) ghi đúng chữ trên màn: nhãn thay cho mã enum, không để ô trống.
        meta: { exportValue: (r: User) => r.school?.name ?? "Không thuộc trường nào" },
        cell: ({ row }) => {
          const school = row.original.school;
          if (!school) {
            return (
              <span className="text-muted-foreground text-sm">
                Không thuộc trường nào
              </span>
            );
          }
          // Chỉ hiện tên trường, không hiện mã.
          return <span className="text-sm">{school.name}</span>;
        },
      }),
      columnHelper.accessor("status", {
        id: "status",
        size: 130,
        header: "Trạng thái",
        enableSorting: true,
        meta: { exportValue: (r: User) => STATUS_LABELS[r.status] ?? r.status },
        cell: ({ getValue }) => {
          const status = getValue();
          return (
            <Badge variant={STATUS_VARIANTS[status] ?? "secondary"}>
              {STATUS_LABELS[status] ?? status}
            </Badge>
          );
        },
      }),
      columnHelper.display({
        id: "roles",
        size: 200,
        header: "Vai trò",
        // Không sắp theo vai vì một tài khoản có nhiều vai.
        enableSorting: false,
        meta: { exportValue: (r: User) => r.roles.map((role) => role.name).join(", ") },
        cell: ({ row }) => (
          <div className="flex flex-wrap gap-1">
            {row.original.roles.map((role) => (
              <Badge key={role.id} variant="outline">
                {role.name}
              </Badge>
            ))}
          </div>
        ),
      }),
      columnHelper.accessor("lastLoginAt", {
        id: "lastLoginAt",
        size: 140,
        header: "Đăng nhập lần cuối",
        enableSorting: true,
        meta: { exportValue: (r: User) => formatDate(r.lastLoginAt) },
        cell: ({ getValue }) => (
          <span className="text-muted-foreground text-sm">
            {formatDate(getValue())}
          </span>
        ),
      }),
      columnHelper.display({
        id: "actions",
        header: () => <span className="sr-only">Thao tác</span>,
        cell: ({ row }) => (
          <RowActions>
            {/* Nút "Sửa" */}
            <EditButton recordItemId={row.original.id} iconOnly size="icon-sm" />
            {/* Nút "Xem chi tiết" */}
            <ShowButton recordItemId={row.original.id} iconOnly size="icon-sm" />
          </RowActions>
        ),
        enableSorting: false,
        ...ROW_ACTIONS_COLUMN,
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

  // Ô nào trong hộp "Bộ lọc" đang lọc — để tô viền.
  const filterOn = (field: string) => (table.reactTable.getState().columnFilters as unknown as { id: string; value: unknown }[])
    .some((e) => e.id === field && e.value != null && e.value !== "");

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
              filters={
                <>
                  <SchoolFilter table={table} />
                  <FilterPopover table={table} fields={["roles.id", "status"]}>
                    <FilterField label="Vai trò" icon={ShieldCheck} active={filterOn("roles.id")}>
                      <RefFilter table={table} field="roles.id" resource="roles" all="Mọi vai trò" searchPlaceholder="Tìm vai trò…" className="w-full" />
                    </FilterField>
                    <FilterField label="Trạng thái" icon={CircleDot} active={filterOn("status")}>
                      <OptionChoices table={table} field="status"
                        options={Object.entries(STATUS_LABELS).map(([value, label]) => ({ value, label }))} />
                    </FilterField>
                  </FilterPopover>
                </>
              }
            />
          </>
        }
      />
      {/* Hộp thoại Thêm người dùng (`/users/create`) mở trên danh sách. */}
      <Suspense fallback={null}>
        <Outlet />
      </Suspense>
    </ListView>
  );
};
