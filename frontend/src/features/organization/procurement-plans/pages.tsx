import { RowActions, ROW_ACTIONS_COLUMN } from "@/shared/components/data-table/row-actions";
import { useInvalidate, useNavigation, useShow } from "@refinedev/core";
import { useTable } from "@refinedev/react-table";
import { createColumnHelper } from "@tanstack/react-table";
import { useQueryClient } from "@tanstack/react-query";
import { History } from "lucide-react";
import { useMemo, useState } from "react";

import { DeleteButton } from "@/shared/components/buttons/delete";
import { EditButton } from "@/shared/components/buttons/edit";
import { ShowButton } from "@/shared/components/buttons/show";
import { DataTable, RESIZABLE_COLUMN_DEFAULTS } from "@/shared/components/data-table/data-table";
import { DataTableQuickFilter } from "@/shared/components/data-table/data-table-quick-filter";
import { OptionFilter, SchoolFilter, SortSelect } from "@/shared/components/data-table/ref-filter";
import { LoadingOverlay } from "@/shared/components/layout/loading-overlay";
import { CreateView, CreateViewHeader } from "@/shared/components/views/create-view";
import { VoucherTimelineDialog } from "@/shared/components/voucher/voucher-timeline";
import { useResetPageOnYear, useYearScope } from "@/shared/hooks/use-year-scope";
import { usePerspective } from "@/shared/hooks/use-perspective";
import { Button } from "@/shared/ui/button";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import { ListToolbar, ListView, ListViewHeader } from "@/shared/components/views/list-view";
import { RefreshItem, ShowView, ShowViewHeader } from "@/shared/components/views/show-view";
import { DEFAULT_PAGE_SIZE } from "@/shared/lib/format";
import { PLAN_STATUS_LABELS, type ProcurementPlan } from "@/domains/procurement/types";
import { voucherStatusText } from "@/domains/voucher/types";
import { ExportButton, PlanEditor, PlanReviewButton, PlanStatusBadge, RESOURCE } from "./plan-editor";
import { StandardTraceBlock } from "../school-year/standard-trace";

/** Chữ hiện với kế hoạch trình trước khi có nhật ký duyệt. */
const EMPTY_LOG = "Các bước trước ngày 30/11/2026 chưa được ghi lại.";

const PLAN_SORTS = [
  { label: "Năm học mới nhất", field: "budgetYear", order: "desc" as const },
  { label: "Lập gần đây nhất", field: "createdAt", order: "desc" as const },
  { label: "Tên kế hoạch A–Z", field: "title", order: "asc" as const },
  { label: "Theo trạng thái", field: "status", order: "asc" as const },
];

/** Màn danh sách kế hoạch mua sắm (`/procurement-plans`). */
export const ProcurementPlanList = () => {
  const columns = useMemo(() => {
    const h = createColumnHelper<ProcurementPlan>();
    return [
      h.accessor("code", { id: "code", header: "Mã", size: 140, cell: ({ getValue }) => <span className="font-mono text-xs">{getValue()}</span> }),
      h.accessor("title", { id: "title", header: "Kế hoạch", enableSorting: true }),
      // Tệp Excel ghi đúng chữ trên màn hình, không để ô trống.
      h.display({ id: "body", header: "Sở", meta: { exportValue: (r: ProcurementPlan) => r.managingBody.name }, cell: ({ row }) => row.original.managingBody.name }),
      h.display({ id: "schoolYear", header: "Năm học", meta: { exportValue: (r: ProcurementPlan) => r.schoolYear?.name.replace(/^Năm học\s*/i, "") ?? r.budgetYear }, cell: ({ row }) => row.original.schoolYear?.name.replace(/^Năm học\s*/i, "") ?? row.original.budgetYear }),
      h.accessor("status", { id: "status", header: "Trạng thái", enableSorting: false,
        meta: { exportValue: (r: ProcurementPlan) => r.status === "DRAFT" && r.approvalNote ? voucherStatusText("DRAFT", null, true) : PLAN_STATUS_LABELS[r.status] }, cell: ({ row }) => <PlanStatusBadge plan={row.original} /> }),
      h.display({
        id: "actions",
        header: () => <span className="sr-only">Thao tác</span>,
        cell: ({ row }) => (
          <RowActions>
            {row.original._can?.write ? <EditButton recordItemId={row.original.id} iconOnly size="icon-sm" /> : null}
            <ShowButton recordItemId={row.original.id} iconOnly size="icon-sm" />
            {row.original._can?.delete ? <DeleteButton recordItemId={row.original.id} record={row.original} iconOnly size="icon-sm" /> : null}
          </RowActions>
        ),
        ...ROW_ACTIONS_COLUMN,
      }),
    ];
  }, []);
  // Danh sách theo năm học trên header.
  const scope = useYearScope("kế hoạch");
  const table = useTable<ProcurementPlan>({
    columns,
    enableColumnResizing: true,
    columnResizeMode: "onChange",
    defaultColumn: RESIZABLE_COLUMN_DEFAULTS,
    refineCoreProps: { syncWithLocation: true, pagination: { pageSize: DEFAULT_PAGE_SIZE }, ...scope.core },
  });
  useResetPageOnYear(scope.yearId, table.refineCore.setCurrentPage);
  return (
    <ListView>
      <ListViewHeader />
      <DataTable
        table={table}
        empty={scope.empty}
        toolbar={
          <ListToolbar
            table={table}
            search={<DataTableQuickFilter table={table} />}
            filters={
              <>
                {/* Chọn trường thì lọc kế hoạch có đề xuất của trường đó (backend lọc). */}
                <SchoolFilter table={table} />
                <OptionFilter table={table} field="status" all="Mọi trạng thái" className="w-40"
                  options={Object.entries(PLAN_STATUS_LABELS).map(([value, label]) => ({ value, label }))} />
                <SortSelect table={table} options={PLAN_SORTS} />
              </>
            }
          />
        }
      />
    </ListView>
  );
};

/** Màn lập kế hoạch mua sắm. */
export const ProcurementPlanCreate = () => (
  <CreateView>
    <CreateViewHeader />
    <PlanEditor />
  </CreateView>
);

/**
 * Màn xem và sửa kế hoạch là một: kế hoạch nháp của Sở mình thì sửa được, còn lại chỉ xem. Đường dẫn `edit` cũng
 * vào màn này.
 */
export const ProcurementPlanShow = () => {
  const { result: plan, query } = useShow<ProcurementPlan>({});
  const invalidate = useInvalidate();
  const { list } = useNavigation();
  const queryClient = useQueryClient();
  const { perspective } = usePerspective();
  const [timelineOpen, setTimelineOpen] = useState(false);
  const refresh = () => {
    if (!plan) return;
    void invalidate({ resource: RESOURCE, invalidates: ["list", "detail"], id: plan.id });
    void invalidate({ resource: "purchase_proposals", invalidates: ["list"] });
    void queryClient.invalidateQueries({ queryKey: ["voucher_events", RESOURCE, plan.id] });
  };
  const actions = new Set(plan?._actions ?? []);
  return (
    <ShowView>
      <ShowViewHeader
        // Các việc phụ (Tải lại, In, Xuất Excel, Xoá) nằm trong menu.
        more={
          <>
          {/* Nhật ký duyệt là việc của Sở, tài khoản trường không xem. */}
          {perspective === "school" ? null : (
            <Tooltip>
              <TooltipTrigger asChild>
                <Button type="button" variant="outline" size="icon" aria-label="Quá trình duyệt" onClick={() => setTimelineOpen(true)}>
                  <History />
                </Button>
              </TooltipTrigger>
              <TooltipContent>Quá trình duyệt</TooltipContent>
            </Tooltip>
          )}
          <RowActions gear label="Thao tác khác">
            <RefreshItem resource={RESOURCE} id={plan?.id} />
            {plan ? <ExportButton plan={plan} /> : null}
            {/* Chỉ xoá được kế hoạch chưa trình lần nào, bị trả về thì huỷ. */}
            {plan && actions.has("delete") ? (
              <DeleteButton recordItemId={plan.id} record={plan} onSuccess={() => list(RESOURCE, "replace")} />
            ) : null}
          </RowActions>
          </>
        }
        actions={
          plan ? (
            <>
              {actions.has("return") ? <PlanReviewButton plan={plan} step="return" onDone={refresh} /> : null}
              {actions.has("approve") ? <PlanReviewButton plan={plan} step="approve" onDone={refresh} /> : null}
            </>
          ) : null
        }
      />
      {perspective === "school" ? null : (
        <VoucherTimelineDialog resource={RESOURCE} id={plan?.id} open={timelineOpen} onOpenChange={setTimelineOpen}
          wording={{ empty: plan?.status === "DRAFT" && !plan.approvalNote ? "Kế hoạch còn là nháp, chưa trình lần nào." : EMPTY_LOG }} />
      )}
      <LoadingOverlay loading={query.isLoading}>
        {/* Đổi `key` theo lần sửa để form dựng lại từ dữ liệu vừa lưu. */}
        {plan ? <PlanEditor key={`${plan.id}-${plan.updatedAt}-${plan.status}`} plan={plan} onChanged={refresh}
          onTimeline={perspective === "school" ? undefined : () => setTimelineOpen(true)} /> : null}
        {/* Căn cứ của từng dòng kế hoạch: điểm trường, chuẩn, điều chỉnh. Có khi đề xuất lập từ chuẩn tối thiểu. */}
        {plan ? <div className="mt-4"><StandardTraceBlock planId={plan.id} /></div> : null}
      </LoadingOverlay>
    </ShowView>
  );
};

/** Màn sửa kế hoạch mua sắm, dùng chung màn chi tiết. */
export const ProcurementPlanEdit = ProcurementPlanShow;
