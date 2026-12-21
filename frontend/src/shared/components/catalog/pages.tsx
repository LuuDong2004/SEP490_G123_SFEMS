import { swallow } from "@/shared/lib/swallow";
import { usePerspective } from "@/shared/hooks/use-perspective";
import { isRecordMissing, RecordNotFound } from "@/shared/components/views/record-not-found";
import { Segmented } from "@/shared/components/segmented";
import { RowActions, ROW_ACTIONS_COLUMN } from "@/shared/components/data-table/row-actions";
import { DEFAULT_PAGE_SIZE, formatEditedAt } from "@/shared/lib/format";
import { useCan, useOne, useShow, type CrudFilter, useTranslate } from "@refinedev/core";
import { Pencil } from "lucide-react";
import { useForm } from "@refinedev/react-hook-form";
import { useTable } from "@refinedev/react-table";
import { createColumnHelper } from "@tanstack/react-table";
import React, { useEffect } from "react";
import { useNavigate, useParams, useSearchParams } from "react-router";

import {
  DataTable,
  RESIZABLE_COLUMN_DEFAULTS,
} from "@/shared/components/data-table/data-table";
import { DataTableQuickFilter } from "@/shared/components/data-table/data-table-quick-filter";
import {
  ListToolbar,
  ListView,
  ListViewHeader,
  ToolbarExtrasProvider,
} from "@/shared/components/views/list-view";
import {
  CreateView,
  CreateViewHeader,
} from "@/shared/components/views/create-view";
import { EditView, EditViewHeader } from "@/shared/components/views/edit-view";
import { ShowView, ShowViewHeader } from "@/shared/components/views/show-view";
import { LoadingOverlay } from "@/shared/components/layout/loading-overlay";
import { LoadingText } from "@/shared/components/spinner";
import { CreateButton } from "@/shared/components/buttons/create";
import { EditButton } from "@/shared/components/buttons/edit";
import { ShowButton } from "@/shared/components/buttons/show";
import { DeleteButton } from "@/shared/components/buttons/delete";
import {
  FormActions,
  FormPanel,
} from "@/shared/components/form/form-panel";
import { Badge } from "@/shared/ui/badge";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog";
import { Skeleton } from "@/shared/ui/skeleton";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/shared/ui/tabs";
import { Button } from "@/shared/ui/button";
import { Form } from "@/shared/ui/form";
import { formatDateTime } from "@/shared/lib/format";
import { usePersistentState } from "@/shared/hooks/use-persistent-state";
import { useFillHeight } from "@/shared/hooks/use-fill-height";
import { useSchoolYear } from "@/shared/hooks/use-school-year";
import { cn } from "@/shared/lib/utils";
import { CatalogEditingContext, CatalogFields, DEFAULT_VALUES, type CatalogFormValues } from "@/shared/components/catalog/fields";
import { SuggestCode, useSuggestedCode } from "@/shared/components/catalog/use-suggested-code";
import { VoucherTwoColumn } from "@/shared/components/voucher/voucher-layout";
import { AssetCode } from "@/shared/components/asset-code";
import { FormDialog, type FormDialogState } from "@/shared/components/catalog/form-dialog";
import {
  ACTIVE_LABELS,
  type CatalogConfig,
  type CatalogShowField,
  type CatalogItem,
} from "@/shared/components/catalog/types";

/**
 * Các màn danh sách, thêm, sửa, xem của một danh mục, dùng chung cho mọi danh mục.
 * Nhãn lấy từ `config`, còn resource thì Refine tự suy ra từ URL.
 */

export function CatalogList({ config }: { config: CatalogConfig }) {
  const ListPage = config.extra?.ListPage;
  if (ListPage) return <ListPage config={config} />;
  return <CatalogTable config={config} />;
}

function CatalogTable({ config }: { config: CatalogConfig }) {
  const extra = config.extra;
  const [dialog, setDialog] = React.useState<FormDialogState>({ open: false });
  const [viewing, setViewing] = React.useState<number | null>(null);
  // Danh mục chỉ có mã, tên, trạng thái thì bấm dòng mở thẳng form sửa. Không có quyền sửa mới mở hộp xem.
  const thin = isThinCatalog(config);
  const mayEditAny = useCan({ resource: config.resource, action: "edit" }).data?.can ?? false;
  const mayDeleteAny = useCan({ resource: config.resource, action: "delete" }).data?.can ?? false;
  // Không sửa, không xoá được thì menu "⋯" chỉ còn trống hoặc một nút Xem, nên hiện thẳng nút con mắt.
  const readOnly = !mayEditAny && !mayDeleteAny;
  const openRow = (id: number) => (thin && mayEditAny ? setDialog({ open: true, id }) : setViewing(id));
  // Số dòng đứng trước trang đang xem, dùng cho cột STT. Để trong ref vì cột được dựng trước khi có `table`.
  const rowOffset = React.useRef(0);
  const { perspective } = usePerspective();
  const columns = React.useMemo(() => {
    const helper = createColumnHelper<CatalogItem>();
    return [
      // Danh mục có mã là số (môn học) ẩn cột STT bằng `hideIndex` để không có hai cột số cạnh nhau.
      ...(config.hideIndex ? [] : [helper.accessor("sortOrder", {
        id: "sortOrder",
        header: "STT",
        // Không cho sắp xếp vì tiêu đề hẹp, thêm mũi tên sẽ bị cắt chữ.
        enableSorting: false,
        size: 64,
        minSize: 64,
        maxSize: 64,
        enableResizing: false,
        // Không xuất cột STT ra Excel.
        meta: { export: false },
        // Hiện số thứ tự của dòng qua các trang, không hiện `sortOrder` vì nhiều danh mục không đặt giá trị này.
        // Số trang lấy từ Refine vì phân trang ở backend, TanStack không biết trang hiện tại.
        cell: ({ row }) => (
          <span className="text-muted-foreground block text-center text-sm tabular-nums">
            {rowOffset.current + row.index + 1}
          </span>
        ),
      })]),
      helper.accessor("code", {
        id: "code",
        meta: { fill: !extra?.codeSize, fixed: !!extra?.codeFixed },
        ...(extra?.codeSize ? { size: extra.codeSize, minSize: extra.codeSize } : {}),
        header: config.codeLabel ?? "Mã",
        enableSorting: true,
        cell: ({ getValue }) => extra?.assetCode ? <AssetCode code={getValue()} /> : (
          <span className="text-sm font-medium tabular-nums">{getValue()}</span>
        ),
      }),
      helper.accessor("name", {
        id: "name",
        enableResizing: true,
        meta: { fill: true },
        header: extra?.nameColumn?.header ?? config.nameLabel ?? "Tên",
        enableSorting: true,
        cell: ({ row }) => (
          <div className="flex flex-col">
            <span className="font-medium">{row.original.name}</span>
            {extra?.nameColumn?.subline ? (
              extra.nameColumn.subline(row.original)
            ) : row.original.note ? (
              <span className="text-muted-foreground line-clamp-1 text-xs">
                {row.original.note}
              </span>
            ) : null}
          </div>
        ),
      }),
      // Cột riêng của danh mục, đặt sau cột Tên. Phía trường thì bỏ cột "Trường" vì mọi dòng đều cùng một trường.
      ...((extra?.columns ?? []) as ReturnType<typeof helper.display>[])
        .filter((c) => !(perspective === "school" && c.id === "school")),
      ...(extra?.hideActiveColumn || extra?.hideActive ? [] : [helper.accessor("active", {
        id: "active",
        size: 160,
        header: "Trạng thái",
        enableSorting: true,
        // Tệp Excel ghi nhãn trạng thái như trên màn thay vì "Có" hoặc "Không".
        meta: { exportValue: (r: CatalogItem) => ACTIVE_LABELS[r.active ? "true" : "false"] },
        cell: ({ getValue }) => {
          const active = getValue();
          return (
            <Badge variant={active ? "success" : "neutral"}>
              {ACTIVE_LABELS[active ? "true" : "false"]}
            </Badge>
          );
        },
      })]),
      helper.display({
        id: "actions",
        header: () => <span className="sr-only">Thao tác</span>,
        cell: ({ row }) => readOnly ? (
          <div className="flex justify-center">
            <ShowButton
              recordItemId={row.original.id}
              iconOnly
              size="icon-sm"
              onClick={config.pageForm ? undefined : () => setViewing(row.original.id)}
            />
          </div>
        ) : (
          <RowActions>
            <EditButton
              recordItemId={row.original.id}
              iconOnly
              size="icon-sm"
              onClick={config.pageForm && !config.formDialog ? undefined : () => setDialog({ open: true, id: row.original.id })}
            />
            {thin ? null : (
              <ShowButton
                recordItemId={row.original.id}
                iconOnly
                size="icon-sm"
                onClick={config.pageForm ? undefined : () => setViewing(row.original.id)}
              />
            )}
            {/* Bản ghi không xoá được (`extra.canDelete`) thì không hiện nút Xoá. */}
            {config.extra?.canDelete && !config.extra.canDelete(row.original) ? null : (
              <DeleteButton recordItemId={row.original.id} record={row.original} iconOnly size="icon-sm" />
            )}
          </RowActions>
        ),
        enableSorting: false,
        ...ROW_ACTIONS_COLUMN,
      }),
    ];
  }, [extra, config.codeLabel, config.nameLabel, config.pageForm, config.hideIndex, perspective, thin, readOnly]);

  // Bộ lọc của cột trái. Lần báo đầu là trạng thái khôi phục sau khi tải lại trang, nên không đưa về trang 1.
  const [asideFilters, setAsideFilters] = React.useState<CrudFilter[]>([]);
  const asideReported = React.useRef(false);

  // Chế độ xem (tổng hợp hoặc từng bản ghi), lưu lại cho lần sau.
  const views = extra?.ListViews ?? [];
  const [viewKey, setViewKey] = usePersistentState(`list.view.${config.resource}`, views[0]?.key ?? "items", "local");
  const view = views.find((v) => v.key === viewKey);
  // Bấm một dòng tổng hợp thì mở bảng từng bản ghi với bộ lọc thêm, hiện thành một chip gỡ được.
  // Màn khác cũng mở được qua `?drill=<trường>:<giá trị>&drillLabel=<chữ>`. Chỉ đọc một lần lúc mở màn
  // vì `syncWithLocation` viết lại địa chỉ ngay sau đó.
  const [drill, setDrill] = React.useState<{ filters: CrudFilter[]; label: string } | null>(() => {
    const query = new URLSearchParams(window.location.search);
    const [field, value] = (query.get("drill") ?? "").split(":");
    if (!field || !value) return null;
    return { filters: [{ field, operator: "eq", value }], label: query.get("drillLabel") ?? value };
  });
  const drilledFromUrl = React.useRef(drill !== null);
  React.useEffect(() => {
    // Có bộ lọc từ địa chỉ thì phải chuyển sang bảng từng bản ghi mới thấy kết quả.
    if (drilledFromUrl.current && views.length) setViewKey("items");
    // eslint-disable-next-line react-hooks/exhaustive-deps -- chỉ lúc mở màn
  }, []);
  // Có cột trái thì hai cột cao bằng nhau và bảng cuộn bên trong.
  const fillBox = useFillHeight();
  const fill = !!extra?.ListAside;

  // Danh mục gắn với năm học chỉ hiện bản ghi của năm học chọn ở đầu trang.
  const { id: workingYear } = useSchoolYear();
  const yearFilters: CrudFilter[] = extra?.yearField && workingYear != null
    ? [{ field: extra.yearField, operator: "eq", value: workingYear }] : [];

  const table = useTable({
    columns,
    enableColumnResizing: true,
    columnResizeMode: "onChange",
    defaultColumn: RESIZABLE_COLUMN_DEFAULTS,
    initialState: { columnPinning: { right: ["actions"] } },
    refineCoreProps: {
      syncWithLocation: true,
      pagination: { pageSize: DEFAULT_PAGE_SIZE },
      // Không có `defaultSort` thì backend tự xếp theo thứ tự hiển thị rồi theo tên.
      ...(config.defaultSort ? { sorters: { initial: [config.defaultSort] } } : {}),
      filters: { permanent: [...yearFilters, ...asideFilters, ...(drill?.filters ?? [])] },
      // Đang xem dạng tổng hợp hoặc có bảng riêng (`ItemsView`) thì không tải bảng này.
      queryOptions: { enabled: !view && !extra?.ItemsView },
    },
  });
  const onAsideFilters = (filters: CrudFilter[]) => {
    setAsideFilters(filters);
    if (asideReported.current) table.refineCore.setCurrentPage(1);
    asideReported.current = true;
  };
  rowOffset.current = (table.refineCore.currentPage - 1) * table.refineCore.pageSize;

  const viewSwitch = views.length ? (
    <Segmented label="Chế độ xem" value={view?.key ?? "items"}
      options={[...views.map((v) => ({ value: v.key, label: v.label, hint: v.hint })),
        { value: "items", label: extra?.itemsLabel ?? "Danh sách", hint: extra?.itemsHint ?? "Bảng từng bản ghi" }]}
      onChange={(key) => {
        setViewKey(key);
        // Đổi chế độ xem thì bỏ bộ lọc mở từ dòng tổng hợp.
        setDrill(null);
      }} />
  ) : null;

  const itemsTable = extra?.ItemsView ? (
    <extra.ItemsView
      filters={[...yearFilters, ...asideFilters, ...(drill?.filters ?? [])]}
      fill={fill}
      externallyFiltered={asideFilters.length > 0 || !!drill}
    />
  ) : (
    <DataTable
      table={table}
      externallyFiltered={asideFilters.length > 0 || !!drill}
      fill={fill || undefined}
      onRowDoubleClick={config.pageForm ? undefined : (r) => openRow(r.id)}
      toolbar={
        <ListToolbar table={table} search={<DataTableQuickFilter table={table} />}
          filters={extra?.ListFilters ? <extra.ListFilters table={table} /> : undefined} />
      }
    />
  );
  // Các nút của màn. Có chế độ xem thì đứng cùng hàng với nút chọn chế độ.
  const headerActions = (
    <>
      {extra?.ListActions ? <extra.ListActions /> : null}
      {extra?.hideCreate ? null : config.pageForm && !config.formDialog ? <CreateButton /> : <CreateButton onClick={() => setDialog({ open: true })} />}
    </>
  );
  // Đặt nút chọn chế độ xem và các nút của màn vào thanh công cụ của bảng.
  const dataTable = views.length ? (
    <ToolbarExtrasProvider
      lead={viewSwitch}
      trail={headerActions}
      menu={extra?.ListMenu ? <extra.ListMenu /> : undefined}
    >
    <div className="flex h-full min-h-0 min-w-0 flex-col">
      <h1 className="sr-only">{config.label}</h1>
      {view
        ? <div className="flex min-h-0 flex-1 flex-col">{view.render({
            filters: asideFilters,
            drill: (filters, label) => {
              setDrill({ filters, label });
              setViewKey("items");
              table.refineCore.setCurrentPage(1);
            },
          })}</div>
        : itemsTable}
    </div>
    </ToolbarExtrasProvider>
  ) : (
    itemsTable
  );

  return (
    <ListView>
      {views.length ? null : <ListViewHeader canCreate={false} actions={headerActions} />}
      {config.pageForm && config.formDialog ? (
        <CatalogFormDialog config={config} state={dialog} onOpenChange={(open) => setDialog((d) => ({ ...d, open }))} />
      ) : null}
      {extra?.RecordDialog ? (
        <extra.RecordDialog
          state={dialog.open ? { mode: dialog.id ? "edit" : "create", id: dialog.id } : viewing != null ? { mode: "view", id: viewing } : null}
          onClose={() => {
            setDialog({ open: false });
            setViewing(null);
          }}
        />
      ) : config.pageForm ? null : (
        <>
          <CatalogFormDialog config={config} state={dialog} onOpenChange={(open) => setDialog((d) => ({ ...d, open }))} />
          <CatalogShowDialog
            config={config}
            id={viewing}
            onOpenChange={(open) => !open && setViewing(null)}
            onEdit={(id) => {
              setViewing(null);
              setDialog({ open: true, id });
            }}
          />
        </>
      )}
      {extra?.ListAside ? (
        <div
          ref={fillBox.ref}
          style={{ height: fillBox.height }}
          // Cột trái có thể tự ẩn, khi đó bảng chiếm cả bề ngang.
          className="grid gap-4 lg:grid-cols-[15rem_minmax(0,1fr)] lg:grid-rows-[minmax(0,1fr)] lg:[&:not(:has(>aside))]:grid-cols-[minmax(0,1fr)]"
        >
          <extra.ListAside onFiltersChange={onAsideFilters} />
          <div className="flex min-h-0 min-w-0 flex-col">{dataTable}</div>
        </div>
      ) : (
        dataTable
      )}
    </ListView>
  );
}

/** Giá trị điền sẵn từ địa chỉ dạng `?school.id=3&room.id=7`. */
function presetsFrom(params: URLSearchParams): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  params.forEach((value, key) => {
    const m = /^(\w+)\.id$/.exec(key);
    const id = Number(value);
    if (m && Number.isInteger(id) && id > 0) out[m[1]] = { id };
  });
  return out;
}

/**
 * Mở `/x/create`, `/x/edit/:id` thì hiện danh sách kèm hộp thoại thêm, sửa.
 * Đóng hộp thì quay lại trang trước, không có trang trước thì về danh sách.
 */
function CatalogRouteDialog({ config, editing }: { config: CatalogConfig; editing?: boolean }) {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const { id } = useParams();
  const [open, setOpen] = React.useState(true);
  const leave = () => {
    setOpen(false);
    if (window.history.length > 1) void navigate(-1);
    else void navigate(config.path);
  };
  const RecordDialog = config.extra?.RecordDialog;
  if (RecordDialog) {
    return (
      <>
        <CatalogList config={config} />
        <RecordDialog state={open ? { mode: editing && id ? "edit" : "create", id: editing && id ? Number(id) : undefined } : null}
          onClose={leave} />
      </>
    );
  }
  return (
    <>
      <CatalogList config={config} />
      <CatalogFormDialog
        config={config}
        state={{ open, id: editing && id ? Number(id) : undefined }}
        presets={editing ? undefined : presetsFrom(params)}
        onOpenChange={(o) => {
          if (!o) leave();
        }}
        onSaved={leave}
      />
    </>
  );
}

/** Form mở bằng hộp thoại, trừ danh mục có `pageForm` mà không có `formDialog`. */
const usesDialog = (config: CatalogConfig) => !config.pageForm || !!config.formDialog;

export function CatalogCreate({ config }: { config: CatalogConfig }) {
  return usesDialog(config) ? <CatalogRouteDialog config={config} /> : <CatalogCreatePage config={config} />;
}

function CatalogCreatePage({ config }: { config: CatalogConfig }) {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const extra = config.extra;
  const {
    refineCore: { onFinish },
    ...form
  } = useForm({
    // Lưu xong thì đi đâu: dữ liệu của trường (`hidden`) quay lại trang trước,
    // danh mục có màn hồ sơ (`extra.Detail`) thì sang hồ sơ vừa lưu.
    refineCoreProps: config.hidden
      ? { redirect: false, onMutationSuccess: () => navigate(-1) }
      : extra?.Detail
        ? { redirect: "show" }
        : {},
    defaultValues: {
      ...DEFAULT_VALUES,
      ...(extra?.defaults ?? {}),
      ...presetsFrom(params),
    } as CatalogFormValues,
  });
  const suggestedCode = useSuggestedCode(config.resource, form, !config.hideCode);

  return (
    <CreateView>
      <CreateViewHeader />
      <Form {...form}>
        <form
          onSubmit={form.handleSubmit((values: CatalogFormValues) => onFinish(values).catch(swallow))}
          className="w-full"
        >
          {extra?.FormBody && extra.FormSide ? (
            <VoucherTwoColumn
              main={<extra.FormBody control={form.control} config={config} suggestedCode={suggestedCode} />}
              side={<extra.FormSide control={form.control} config={config} mode="create"
                submitting={form.formState.isSubmitting} onCancel={() => navigate(-1)} />}
            />
          ) : extra?.FormBody ? (
            <div className="grid gap-4">
              <extra.FormBody control={form.control} config={config} suggestedCode={suggestedCode} />
              <div className="bg-card shadow-e2 sticky bottom-3 z-10 flex flex-row-reverse flex-wrap items-center gap-2 rounded-lg border px-4 py-3">
                <Button type="submit" disabled={form.formState.isSubmitting}>
                  {form.formState.isSubmitting ? "Đang lưu…" : "Lưu"}
                </Button>
                <Button type="button" variant="outline" onClick={() => navigate(-1)}>
                  Huỷ
                </Button>
              </div>
            </div>
          ) : (
          <FormPanel contentClassName="space-y-6">
            <CatalogFields
              control={form.control}
              config={config}
              creating
              suggestedCode={suggestedCode}
              extra={
                extra && {
                  ...extra.section,
                  // eslint-disable-next-line @typescript-eslint/no-explicit-any
                  content: <extra.Fields control={form.control as any} />,
                }
              }
            />
            <FormActions>
              <Button type="submit" disabled={form.formState.isSubmitting}>
                {form.formState.isSubmitting ? "Đang lưu…" : "Lưu"}
              </Button>
              <Button type="button" variant="outline" onClick={() => navigate(-1)}>
                Huỷ
              </Button>
            </FormActions>
          </FormPanel>
          )}
        </form>
      </Form>
    </CreateView>
  );
}

export function CatalogEdit({ config }: { config: CatalogConfig }) {
  return (
    <CatalogEditingContext.Provider value>
      {usesDialog(config) ? <CatalogRouteDialog config={config} editing /> : <CatalogEditPage config={config} />}
    </CatalogEditingContext.Provider>
  );
}

/** Id của form sửa, để nút Lưu ở đầu trang (nằm ngoài `<form>`) gửi được form. */
const EDIT_FORM_ID = "catalog-edit-form";

function CatalogEditPage({ config }: { config: CatalogConfig }) {
  const navigate = useNavigate();
  const extra = config.extra;
  const {
    refineCore: { onFinish, query },
    ...form
  } = useForm({
    // Lưu xong thì chuyển trang giống `CatalogCreatePage`.
    refineCoreProps: config.hidden
      ? { redirect: false, onMutationSuccess: () => navigate(-1) }
      : extra?.Detail
        ? { redirect: "show" }
        : {},
    defaultValues: { ...DEFAULT_VALUES, ...(extra?.defaults ?? {}) } as CatalogFormValues,
  });
  const record = query?.data?.data;

  /**
   * Nạp form bằng `reset` để cả những ô mount muộn cũng nhận được giá trị.
   * `keepDirtyValues` giữ lại ô người dùng đã sửa khi dữ liệu tải lại.
   */
  const { reset } = form;
  useEffect(() => {
    if (!record) return;
    reset(record as unknown as CatalogFormValues, { keepDirtyValues: true });
  }, [record, reset]);

  if (isRecordMissing(query)) {
    return (
      <EditView>
        <EditViewHeader />
        <RecordNotFound what="dữ liệu" />
      </EditView>
    );
  }

  // Danh mục có màn hồ sơ (`extra.Detail`) thì nút Huỷ và Lưu đặt ở đầu trang, cùng chỗ với nút Sửa của màn xem.
  const saveInHeader = !!(extra?.FormBody && !extra.FormSide && (extra.Detail || extra.saveInHeader));
  const saveButtons = (
    <>
      <Button type="button" variant="outline" onClick={() => navigate(-1)}>
        Huỷ
      </Button>
      <Button type="submit" form={EDIT_FORM_ID} disabled={form.formState.isSubmitting}>
        {form.formState.isSubmitting ? "Đang lưu…" : "Lưu thay đổi"}
      </Button>
    </>
  );

  return (
    <EditView>
      <EditViewHeader actionsSlot={saveInHeader ? saveButtons : undefined} />
      <Form {...form}>
        <form
          id={EDIT_FORM_ID}
          onSubmit={form.handleSubmit((values: CatalogFormValues) => onFinish(values).catch(swallow))}
          className="w-full"
        >
          {extra?.FormBody && extra.FormSide ? (
            <VoucherTwoColumn
              main={<extra.FormBody control={form.control} config={config} record={record} />}
              side={<extra.FormSide control={form.control} config={config} record={record} mode="edit"
                submitting={form.formState.isSubmitting} onCancel={() => navigate(-1)} />}
            />
          ) : extra?.FormBody ? (
            <div className="grid gap-4">
              <extra.FormBody control={form.control} config={config} record={record} />
              {saveInHeader ? null : (
                <div className="bg-card shadow-e2 sticky bottom-3 z-10 flex flex-row-reverse flex-wrap items-center gap-2 rounded-lg border px-4 py-3">
                  <Button type="submit" disabled={form.formState.isSubmitting}>
                    {form.formState.isSubmitting ? "Đang lưu…" : "Lưu thay đổi"}
                  </Button>
                  <Button type="button" variant="outline" onClick={() => navigate(-1)}>
                    Huỷ
                  </Button>
                </div>
              )}
            </div>
          ) : (
          <FormPanel contentClassName="space-y-6">
            <CatalogFields
              control={form.control}
              config={config}
              extra={
                extra && {
                  ...extra.section,
                  // eslint-disable-next-line @typescript-eslint/no-explicit-any
                  content: <extra.Fields control={form.control as any} record={record} />,
                }
              }
            />
            <FormActions>
              <Button type="submit" disabled={form.formState.isSubmitting}>
                {form.formState.isSubmitting ? "Đang lưu…" : "Lưu thay đổi"}
              </Button>
              <Button type="button" variant="outline" onClick={() => navigate(-1)}>
                Huỷ
              </Button>
            </FormActions>
          </FormPanel>
          )}
        </form>
      </Form>
      {/* Đặt ngoài `<form>` để nút trong khối này không gửi form sửa. */}
      {extra?.EditBelow && record ? <extra.EditBelow record={record} /> : null}
    </EditView>
  );
}

export function CatalogShow({ config }: { config: CatalogConfig }) {
  const { result: record, query } = useShow<CatalogItem>({});
  return (
    <ShowView>
      <ShowViewHeader
        more={config.extra?.ShowMore && record ? <config.extra.ShowMore record={record} /> : undefined}
        canDelete={record && config.extra?.canDelete ? config.extra.canDelete(record) : true}
        canEdit={record && config.extra?.canEdit ? config.extra.canEdit(record) : true}
      />
      <LoadingOverlay loading={query.isLoading}>
        <CatalogDetail config={config} record={record} />
      </LoadingOverlay>
    </ShowView>
  );
}

/**
 * Nội dung trang chi tiết của một mục danh mục, giống hộp thoại xem.
 * Danh mục có `extra.Detail` thì dùng màn hồ sơ riêng đó.
 */
export function CatalogDetail({
  config,
  record,
}: {
  config: CatalogConfig;
  record: CatalogItem | undefined;
}) {
  if (config.extra?.Detail) {
    return record ? <config.extra.Detail record={record} /> : null;
  }
  return (
    <div className="grid w-full gap-4">
      <FormPanel contentClassName="space-y-5">
        <CatalogDetailHeading config={config} record={record} />
        <div className="border-t pt-5">
          <CatalogDetailSections config={config} record={record} />
        </div>
      </FormPanel>
      {config.extra?.ShowBelow && record ? <config.extra.ShowBelow record={record} /> : null}
    </div>
  );
}

/** Ô chưa khai: trống, hoặc đã được hàm `show` đổi thành dấu gạch. */
const blank = (v: React.ReactNode) => v === null || v === undefined || v === "" || v === "—" || v === "-";

/** Tên và trạng thái của mục, dùng ở tiêu đề hộp xem và đầu trang chi tiết. */
function CatalogDetailHeading({ config, record }: { config: CatalogConfig; record: CatalogItem | undefined }) {
  // Danh mục không có ô Tên (lớp học) thì dùng mã làm tên.
  const title = config.hideName ? record?.code : record?.name;
  return (
    <div className="min-w-0 space-y-2 text-start">
      <div className="text-xl leading-snug font-semibold tracking-tight break-words">{title ?? "…"}</div>
      {config.extra?.hideActive || !record ? null : (
        <Badge variant={record.active ? "success" : "neutral"}>{ACTIVE_LABELS[record.active ? "true" : "false"]}</Badge>
      )}
    </div>
  );
}

/**
 * Phần thân của màn xem: các ô riêng của danh mục (`extra.show`), ghi chú, lúc tạo và lần sửa cuối.
 * Ô chưa khai thì ẩn.
 */
function CatalogDetailSections({ config, record }: { config: CatalogConfig; record: CatalogItem | undefined }) {
  const all = config.extra?.show(record) ?? [];
  // Form chia nhóm thì trang chi tiết cũng chia theo các nhóm đó.
  if (all.some((f) => f.group)) return <GroupedInfo config={config} record={record} fields={all} />;
  const shown = all.filter((f) => !blank(f.value));
  return (
    <div className="@container space-y-5">
      {shown.length ? (
        <dl className="grid gap-x-6 gap-y-4 @md:grid-cols-2 @3xl:grid-cols-4">
          {shown.map((f) => (
            <div key={f.label} className={cn("min-w-0", f.span && f.span >= 3 ? "@md:col-span-2 @3xl:col-span-4" : f.span === 2 ? "@md:col-span-2" : undefined)}>
              <dt className="text-muted-foreground text-xs">{f.label}</dt>
              <dd className="mt-0.5 text-sm font-medium break-words">{f.value}</dd>
            </div>
          ))}
        </dl>
      ) : null}
      {record?.note ? (
        <div className={shown.length ? "border-t pt-4" : undefined}>
          <div className="text-muted-foreground text-xs">Ghi chú</div>
          <p className="mt-0.5 text-sm break-words whitespace-pre-line">{record.note}</p>
        </div>
      ) : null}
      <p className={cn("text-muted-foreground flex flex-wrap gap-x-6 text-xs", shown.length || record?.note ? "border-t pt-3" : undefined)}>
        <span>Tạo lúc <span className="text-foreground">{record?.createdAt ? formatDateTime(record.createdAt) : "không rõ"}</span></span>
        <span>Sửa lần cuối <span className="text-foreground">{formatEditedAt(record)}</span></span>
      </p>
    </div>
  );
}

/** Một ô của hộp xem. Chưa khai thì hiện chữ mờ "Chưa khai". */
function InfoCell({ f }: { f: CatalogShowField }) {
  return (
    <div className={cn("min-w-0", f.span && f.span >= 3 ? "sm:col-span-3" : f.span === 2 ? "sm:col-span-2" : undefined, f.newRow && "sm:col-start-1")}>
      <dt className="text-muted-foreground text-xs">{f.label}</dt>
      <dd className={cn("mt-0.5 text-sm break-words", blank(f.value) ? "text-muted-foreground/70 italic" : "font-medium")}>
        {blank(f.value) ? "Chưa khai" : f.value}
      </dd>
    </div>
  );
}

/** Hộp xem chia nhóm, cùng tiêu đề, thứ tự và lưới ba cột với form sửa. */
function GroupedInfo({ config, record, fields }: { config: CatalogConfig; record: CatalogItem | undefined; fields: CatalogShowField[] }) {
  const groups: { title: string; icon?: CatalogShowField["groupIcon"]; items: CatalogShowField[] }[] = [];
  for (const f of fields) {
    const title = f.group ?? groups[groups.length - 1]?.title ?? "Thông tin";
    const last = groups[groups.length - 1];
    if (last?.title === title) last.items.push(f);
    else groups.push({ title, icon: f.groupIcon, items: [f] });
  }
  const head: CatalogShowField[] = [
    ...(config.hideCode ? [] : [{ label: config.codeLabel ?? "Mã", value: record?.code ?? "—" }]),
    ...(config.hideName ? [] : [{ label: config.nameLabel ?? "Tên", value: record?.name ?? "—", span: 2 as const }]),
  ];
  if (groups.length) groups[0].items = [...head, ...groups[0].items];
  return (
    <div className="space-y-4">
      {groups.map((g, i) => (
        <section key={g.title} className="space-y-3 border-b pb-4">
          <h3 className="text-muted-foreground flex items-center gap-2 text-xs font-semibold tracking-wide uppercase">
            {g.icon ? <g.icon className="text-primary size-3.5 shrink-0" /> : null}
            {g.title}
          </h3>
          <dl className="grid items-start gap-x-4 gap-y-5 sm:grid-cols-3">
            {g.items.map((f) => <InfoCell key={f.label} f={f} />)}
            {i === groups.length - 1 ? (
              <InfoCell f={{ label: "Ghi chú", value: record?.note || null, span: 3 }} />
            ) : null}
          </dl>
        </section>
      ))}
      <p className="text-muted-foreground flex flex-wrap gap-x-6 text-xs">
        <span>Tạo lúc <span className="text-foreground">{record?.createdAt ? formatDateTime(record.createdAt) : "không rõ"}</span></span>
        <span>Sửa lần cuối <span className="text-foreground">{formatEditedAt(record)}</span></span>
      </p>
    </div>
  );
}

/** Tab "Thông tin" của hộp xem, cùng thứ tự ô và lưới ba cột với form sửa. */
function CatalogInfoTab({ config, record }: { config: CatalogConfig; record: CatalogItem | undefined }) {
  const fields = config.extra?.show(record) ?? [];
  if (fields.some((f) => f.group)) return <GroupedInfo config={config} record={record} fields={fields} />;
  return (
    <div className="@container space-y-5">
      <section className="space-y-3">
        <h3 className="text-overline text-muted-foreground">Thông tin cơ bản</h3>
        <dl className="grid gap-x-6 gap-y-4 @sm:grid-cols-2">
          {config.hideCode ? null : (
            <div className="min-w-0">
              <dt className="text-muted-foreground text-xs">Mã</dt>
              <dd className="mt-0.5 text-sm font-medium break-words">{record?.code ?? <span className="text-muted-foreground/70 font-normal italic">Chưa có mã</span>}</dd>
            </div>
          )}
          {config.hideName ? null : (
            <div className="min-w-0">
              <dt className="text-muted-foreground text-xs">Tên</dt>
              <dd className="mt-0.5 text-sm font-medium break-words">{record?.name ?? <span className="text-muted-foreground/70 font-normal italic">Chưa khai</span>}</dd>
            </div>
          )}
        </dl>
      </section>
      <section className="space-y-3 border-t pt-4">
        <h3 className="text-overline text-muted-foreground">{config.extra?.section.title ?? "Thông tin"}</h3>
        <dl className="grid gap-x-6 gap-y-4 @sm:grid-cols-2 @lg:grid-cols-3">
          {fields.map((f) => (
            <div key={f.label} className={cn("min-w-0", f.span && f.span >= 2 ? "@sm:col-span-2" : undefined, f.newRow && "@sm:col-start-1")}>
              <dt className="text-muted-foreground text-xs">{f.label}</dt>
              <dd className={cn("mt-0.5 text-sm break-words", blank(f.value) ? "text-muted-foreground/70 italic" : "font-medium")}>
                {blank(f.value) ? "Chưa khai" : f.value}
              </dd>
            </div>
          ))}
        </dl>
      </section>
      <section className="space-y-1.5 border-t pt-4">
        <h3 className="text-overline text-muted-foreground">Ghi chú</h3>
        <p className={cn("text-sm break-words whitespace-pre-line", !record?.note && "text-muted-foreground/70 italic")}>
          {record?.note || "Không có ghi chú"}
        </p>
      </section>
      <p className="text-muted-foreground flex flex-wrap gap-x-6 border-t pt-3 text-xs">
        <span>Tạo lúc <span className="text-foreground">{record?.createdAt ? formatDateTime(record.createdAt) : "không rõ"}</span></span>
        <span>Sửa lần cuối <span className="text-foreground">{formatEditedAt(record)}</span></span>
      </p>
    </div>
  );
}

/** Danh mục chỉ có mã, tên, trạng thái, ví dụ Phường/xã. */
function isThinCatalog(config: CatalogConfig): boolean {
  const extra = config.extra;
  if (!extra) return true;
  if (extra.ShowTabs?.length || extra.ShowBelow) return false;
  try {
    return (extra.show?.({}) ?? []).length === 0;
  } catch {
    return false;
  }
}

export function CatalogShowDialog({
  config,
  id,
  onOpenChange,
  onEdit,
}: {
  config: CatalogConfig;
  id: number | null;
  onOpenChange: (open: boolean) => void;
  onEdit?: (id: number) => void;
}) {
  const { result: record, query } = useOne<CatalogItem>({
    resource: config.resource,
    id: id ?? "",
    queryOptions: { enabled: id != null },
  });
  const mayEdit = useCan({ resource: config.resource, action: "edit" }).data?.can ?? false;
  const tabs = config.extra?.ShowTabs;
  const Summary = config.extra?.ShowSummary;
  // Tab đang mở của hộp xem. Mở bản ghi khác thì về tab Thông tin, nút Sửa chỉ hiện ở tab này.
  const [tab, setTab] = React.useState("info");
  React.useEffect(() => setTab("info"), [id]);
  const onInfo = Summary || !tabs?.length || tab === "info";
  return (
    <Dialog open={id != null} onOpenChange={onOpenChange}>
      {/* Cùng cỡ với hộp sửa. Danh mục mỏng thì hộp nhỏ. Có tab thì cỡ cố định để đổi tab hộp không co giãn,
          không có tab thì cao vừa nội dung. */}
      <DialogContent size={config.extra?.ShowBody ? config.extra.dialogSize ?? "formFit" : isThinCatalog(config) ? "sm" : config.extra?.ShowInfo ? "formWideFixed" : Summary ? "formWide" : tabs?.length ? undefined : "formFit"} className="gap-0 p-0">
        <DialogHeader className="border-b px-6 pt-6 pb-4 pr-12">
          <DialogTitle asChild>
            <div>
              {config.extra?.ShowHeading ? (
                <config.extra.ShowHeading record={query.isLoading ? undefined : record} />
              ) : (
                <CatalogDetailHeading config={config} record={query.isLoading ? undefined : record} />
              )}
            </div>
          </DialogTitle>
          <DialogDescription className="sr-only">Chi tiết {config.label.toLowerCase()}</DialogDescription>
        </DialogHeader>
        <div className="min-h-0 flex-1 overflow-y-auto px-6 py-5">
          {query.isLoading ? (
            <Skeleton className="h-32 w-full" />
          ) : config.extra?.ShowBody && record ? (
            <config.extra.ShowBody record={record} onTab={setTab} />
          ) : Summary && record ? (
            // Thẻ tóm tắt ở trên, các tab ở dưới.
            <div className="space-y-5">
              <Summary record={record} />
              {tabs?.length ? (
                <Tabs defaultValue={tabs[0].key} className="gap-4">
                  <TabsList>
                    {tabs.map((t) => <TabsTrigger key={t.key} value={t.key}>{t.label}</TabsTrigger>)}
                  </TabsList>
                  {tabs.map((t) => <TabsContent key={t.key} value={t.key}><t.Content record={record} /></TabsContent>)}
                </Tabs>
              ) : null}
            </div>
          ) : tabs?.length && record ? (
            <Tabs value={tab} onValueChange={setTab} className="gap-4">
              <TabsList>
                <TabsTrigger value="info">Thông tin</TabsTrigger>
                {tabs.map((t) => <TabsTrigger key={t.key} value={t.key}>{t.label}</TabsTrigger>)}
              </TabsList>
              <TabsContent value="info">
                {config.extra?.ShowInfo ? <config.extra.ShowInfo record={record} /> : <CatalogInfoTab config={config} record={record} />}
              </TabsContent>
              {tabs.map((t) => <TabsContent key={t.key} value={t.key}><t.Content record={record} /></TabsContent>)}
            </Tabs>
          ) : (
            <div className="space-y-6">
              <CatalogDetailSections config={config} record={record} />
              {/* Phòng, khối nhà, cơ sở chỉ xem qua hộp thoại nên khối bổ sung (tệp đính kèm) phải có ở đây. */}
              {config.extra?.ShowBelow && record ? <config.extra.ShowBelow record={record} /> : null}
            </div>
          )}
        </div>
        <DialogFooter className="border-t px-6 py-3">
          {config.extra?.ShowFooterNote && record && !query.isLoading ? (
            <div className="me-auto flex min-w-0 items-center"><config.extra.ShowFooterNote record={record} /></div>
          ) : null}
          <DialogClose asChild>
            <Button type="button" variant="outline">
              Đóng
            </Button>
          </DialogClose>
          {onEdit && mayEdit && id != null && onInfo ? (
            <Button type="button" onClick={() => onEdit(id)}>
              <Pencil />
              Sửa
            </Button>
          ) : null}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

/** Hộp thoại thêm, sửa của một danh mục, mở từ màn danh sách và từ màn của trường. */
export function CatalogFormDialog({
  config,
  state,
  onOpenChange,
  presets,
  onSaved,
}: {
  config: CatalogConfig;
  state: FormDialogState;
  onOpenChange: (open: boolean) => void;
  /** Giá trị điền sẵn khi thêm, ví dụ `{ school: { id: 3 } }`. */
  presets?: Record<string, unknown>;
  /** Gọi sau khi lưu, kèm bản ghi vừa lưu. */
  onSaved?: (record?: { id?: number }) => void;
}) {
  const extra = config.extra;
  // Lấy tiêu đề từ `<resource>.titles.create|edit` trong vi.json nếu có.
  const translate = useTranslate();
  const titleKey = `${config.resource}.titles.${state.id ? "edit" : "create"}`;
  const translated = translate(titleKey, "");
  // Danh mục có hộp xem riêng (`ShowInfo`) thì hộp sửa giữ cùng cỡ chữ tiêu đề.
  const sameHeading = !!extra?.ShowInfo;
  const { result: editing } = useOne<CatalogItem>({
    resource: config.resource,
    id: state.id ?? "",
    queryOptions: { enabled: (sameHeading || !!extra?.FormHeading) && !!state.id },
  });
  const heading = extra?.FormHeading ? (
    <extra.FormHeading record={state.id ? editing : undefined} creating={!state.id} />
  ) : sameHeading ? (
    <div className="min-w-0 text-start">
      <div className="truncate text-xl leading-snug font-semibold tracking-tight">
        {state.id ? "Sửa" : "Thêm"} {config.label.toLowerCase()}
      </div>
      {state.id ? (
        <div className="text-muted-foreground truncate text-sm font-normal">
          {[editing?.code, editing?.name].filter(Boolean).join(" · ") || "…"}
        </div>
      ) : null}
    </div>
  ) : undefined;
  return (
    <FormDialog
      resource={config.resource}
      heading={heading}
      footerNote={extra?.FormFooterNote ? (control) => extra.FormFooterNote ? <extra.FormFooterNote control={control} /> : null : undefined}
      fullTitle={translated && translated !== titleKey ? translated : undefined}
      // Cao vừa nội dung (`formFit`), form dài thì cuộn bên trong. Form có `FormBody` thì theo `dialogSize`.
      size={extra?.FormBody ? extra.dialogSize ?? "wide" : "formFit"}
      icon={extra?.dialogHeader ? config.icon : undefined}
      description={extra?.dialogHeader ? config.description : undefined}
      title={config.label.toLowerCase()}
      state={state}
      onOpenChange={onOpenChange}
      defaultValues={{ ...DEFAULT_VALUES, ...(extra?.defaults ?? {}), ...(presets ?? {}) }}
      onSaved={onSaved}
    >
      {(control, record) => (
        <CatalogEditingContext.Provider value={!!state.id}>
          {state.id || config.hideCode ? null : <SuggestCode target={config.resource} />}
          {/* Đang sửa mà bản ghi chưa tải xong thì chưa vẽ form. Vẽ sớm thì `useSchoolNextCode` ghi mã mới vào ô Mã
              và `keepDirtyValues` sẽ giữ mã đó, làm sai mã của bản ghi. */}
          {extra?.FormBody && state.id && !record ? (
            <LoadingText className="py-10" />
          ) : extra?.FormBody ? (
            <extra.FormBody control={control} config={config} record={record} inDialog />
          ) : (
          <CatalogFields
            control={control}
            config={config}
            creating={!state.id}
            compact
            extra={
              extra && {
                ...extra.section,
                content: <extra.Fields control={control} record={record} />,
              }
            }
          />
          )}
        </CatalogEditingContext.Provider>
      )}
    </FormDialog>
  );
}
