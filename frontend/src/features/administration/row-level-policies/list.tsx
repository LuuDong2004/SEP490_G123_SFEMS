import { DEFAULT_PAGE_SIZE } from "@/shared/lib/format";
import { RowActions, ROW_ACTIONS_COLUMN } from "@/shared/components/data-table/row-actions";
import { useTable } from "@refinedev/react-table";
import { createColumnHelper } from "@tanstack/react-table";
import { TriangleAlert } from "lucide-react";
import React from "react";

import {
  DataTable,
  RESIZABLE_COLUMN_DEFAULTS,
} from "@/shared/components/data-table/data-table";
import { DataTableQuickFilter } from "@/shared/components/data-table/data-table-quick-filter";
import { DeleteButton } from "@/shared/components/buttons/delete";
import { EditButton } from "@/shared/components/buttons/edit";
import { ShowButton } from "@/shared/components/buttons/show";
import {
  ListToolbar,
  ListView,
  ListViewHeader,
} from "@/shared/components/views/list-view";
import { Badge } from "@/shared/ui/badge";
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@/shared/ui/tooltip";
import { CoverageMatrix } from "@/features/administration/row-level-policies/coverage-matrix";
import { actionLabel, kindLabel, type RowLevelPolicy } from "@/domains/row-level-policy/types";
import { humanizeResource } from "@/domains/permission/types";

/** Màn danh sách chính sách phạm vi dữ liệu. */
export const RowLevelPolicyList = () => {
  const columns = React.useMemo(() => {
    const columnHelper = createColumnHelper<RowLevelPolicy>();

    return [
      columnHelper.accessor("name", {
        id: "name",
        enableResizing: true,
        header: "Chính sách",
        enableSorting: true,
        cell: ({ row }) => (
          <div className="flex flex-col gap-1">
            <div className="flex items-center gap-2">
              <span className="font-medium">{row.original.name}</span>
              {!row.original.enabled && (
                <Badge variant="outline" className="text-[0.625rem]">
                  Tắt
                </Badge>
              )}
            </div>
            {row.original.policyGroup && (
              <span className="text-muted-foreground text-xs">
                {row.original.policyGroup}
              </span>
            )}
          </div>
        ),
      }),
      columnHelper.accessor("kind", {
        id: "kind",
        header: "Loại",
        enableSorting: true,
        cell: ({ row }) => (
          <Tooltip>
            <TooltipTrigger asChild>
              <Badge
                variant={row.original.kind === "FILTER" ? "default" : "secondary"}
              >
                {kindLabel(row.original.kind)}
              </Badge>
            </TooltipTrigger>
            <TooltipContent>
              {row.original.kind === "FILTER"
                ? "Áp dụng cho mọi người, giữ vai trò nào cũng vậy."
                : "Gắn với một vai trò. Phạm vi của các vai trò cộng lại với nhau."}
            </TooltipContent>
          </Tooltip>
        ),
        size: 120,
      }),
      columnHelper.display({
        id: "role",
        header: "Vai trò",
        enableSorting: false,
        cell: ({ row }) =>
          row.original.role ? (
            <span className="font-mono text-xs">{row.original.role.code}</span>
          ) : (
            // Loại `FILTER` không gắn vai nào.
            <span className="text-muted-foreground text-sm">mọi người</span>
          ),
        size: 140,
      }),
      columnHelper.accessor("resource", {
        id: "resource",
        header: "Tài nguyên",
        enableSorting: true,
        cell: ({ getValue }) => (
          <span title={getValue()}>{humanizeResource(getValue())}</span>
        ),
        size: 160,
      }),
      columnHelper.accessor("action", {
        id: "action",
        header: "Hành động",
        enableSorting: true,
        cell: ({ getValue }) => <Badge variant="outline">{actionLabel(getValue())}</Badge>,
        size: 110,
      }),
      columnHelper.display({
        id: "health",
        header: "",
        enableSorting: false,
        // Lý do chính sách bị vô hiệu.
        cell: ({ row }) =>
          row.original.invalidReason ? (
            <Tooltip>
              <TooltipTrigger asChild>
                <TriangleAlert className="text-destructive h-4 w-4" />
              </TooltipTrigger>
              <TooltipContent className="max-w-sm">
                Đã bị tắt vì điều kiện không còn hợp lệ:{" "}
                {row.original.invalidReason}
              </TooltipContent>
            </Tooltip>
          ) : null,
        size: 48,
        // `RESIZABLE_COLUMN_DEFAULTS` đặt tối thiểu 80px, cột biểu tượng phải khai riêng để hẹp hơn.
        minSize: 48,
      }),
      columnHelper.display({
        id: "actions",
        header: () => <span className="sr-only">Thao tác</span>,
        enableSorting: false,
        cell: ({ row }) => (
          <RowActions>
            <EditButton recordItemId={row.original.id} iconOnly size="icon-sm" />
            <ShowButton recordItemId={row.original.id} iconOnly size="icon-sm" />
            <DeleteButton recordItemId={row.original.id} record={row.original} iconOnly size="icon-sm" />
          </RowActions>
        ),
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
      {/* Bảng phủ nằm ngay dưới danh sách để thấy vai nào chưa có phạm vi. */}
      <CoverageMatrix />
    </ListView>
  );
};
