import { useList, useNavigation, useOne } from "@refinedev/core";
import { useForm } from "@refinedev/react-hook-form";
import { Lock, Save } from "lucide-react";
import { useEffect } from "react";
import { Controller, useWatch, type Control } from "react-hook-form";
import { Navigate, useNavigate, useSearchParams } from "react-router";

import { RefField } from "@/shared/components/catalog/ref-field";
import { StaffListField } from "@/shared/components/catalog/staff-list-field";
import { DateField, TextareaField, TextField } from "@/shared/components/form/simple-fields";
import { CreateView, CreateViewHeader } from "@/shared/components/views/create-view";
import { EditView, EditViewHeader } from "@/shared/components/views/edit-view";
import { detailsError, VoucherDetailsFields } from "@/shared/components/voucher/voucher-details";
import { SideFact, SideSection, StepTitle, VoucherTwoColumn } from "@/shared/components/voucher/voucher-layout";
import { useVoucherForm } from "@/shared/hooks/use-voucher-form";
import { cn } from "@/shared/lib/utils";
import { Alert, AlertDescription, AlertTitle } from "@/shared/ui/alert";
import { Button } from "@/shared/ui/button";
import { Card, CardContent } from "@/shared/ui/card";
import { Form } from "@/shared/ui/form";
import { Skeleton } from "@/shared/ui/skeleton";
import type { InventorySession } from "@/domains/inventory/types";
import { CampaignPickerField } from "@/features/organization/inventory-sessions/campaign-picker";
import { useVoucherSchoolId, VoucherSchoolField } from "@/features/organization/vouchers/voucher-school-field";
import { todayLocal } from "@/shared/lib/format";
import { recentDateIssue } from "@/features/organization/vouchers/voucher-dates";
import { getPinnedCampusId } from "@/shared/api/session";

/* eslint-disable @typescript-eslint/no-explicit-any */

const RESOURCE = "inventory_sessions";

const DEFAULTS = {
  school: { id: null },
  campaign: { id: null },
  title: "",
  // Dùng getter để tính lúc mở form, không phải lúc tải trang.
  get inventoryDate() {
    return todayLocal();
  },
  room: { id: null },
  council: "",
  conclusion: "",
  note: "",
  details: {},
};

/** Cột tổ kiểm kê dài tối đa 1000 ký tự, cùng luật `InventorySessionApi`. Quá thì báo dưới ô và không lưu. */
const COUNCIL_MAX = 1000;
function councilTooLong(form: any, council: unknown): boolean {
  if ([...String(council ?? "")].length <= COUNCIL_MAX) return false;
  form.setError("council", { type: "maxLength", message: `Tổ kiểm kê tối đa ${COUNCIL_MAX} ký tự` });
  return true;
}

/** Ô chỉ xem cùng dạng với ô nhập. */
function ReadOnlyCell({ label, value, placeholder, mono }: { label: string; value?: string | null; placeholder: string; mono?: boolean }) {
  return (
    <div className="flex flex-col gap-2">
      <span className="text-sm leading-none font-medium">{label}</span>
      <div
        className={cn(
          "bg-muted/60 text-muted-foreground flex h-9 items-center truncate rounded-md border px-3 text-sm",
          value ? "text-foreground" : "italic",
          mono && value && "font-mono",
        )}
      >
        {value || placeholder}
      </div>
    </div>
  );
}

/**
 * Thân form lập, sửa phiếu kiểm kê.
 * Phạm vi và đợt chỉ chọn lúc lập, vì lưu phiếu là chụp sổ thiết bị của phạm vi đó thành các dòng kiểm đếm.
 */
function InventoryFormBody({ control, record, setValue, creating, submitting, campaign }: {
  control: Control<any>;
  /** Đợt chọn sẵn khi mở form từ "Lập phiếu cho đợt này", để hiện tên trước khi danh sách tải xong. */
  campaign?: { id: number; name: string };
  record?: InventorySession;
  setValue: any;
  creating: boolean;
  submitting: boolean;
}) {
  const navigate = useNavigate();
  const config = useVoucherForm(RESOURCE);
  const schoolId = useVoucherSchoolId(control, record);
  const scoped = schoolId ? [{ field: "school.id", operator: "eq" as const, value: schoolId }] : [];
  const title = useWatch({ control, name: "title" });
  // Phiếu theo đợt luôn kiểm cả trường, không chọn phòng (backend cũng từ chối). Trường tự kiểm kê mới chọn được một
  // phòng.
  const campaignId = useWatch({ control, name: "campaign.id" });
  const roomId = useWatch({ control, name: "room.id" }) as number | null | undefined;
  useEffect(() => {
    if (creating && campaignId) setValue("room.id", null);
  }, [creating, campaignId, setValue]);
  // Tài khoản chỉ quản lý một cơ sở không chọn đợt được vì đợt gồm mọi cơ sở, backend cũng từ chối.
  const pinned = getPinnedCampusId() != null;

  const main = (
    <>
      <Card className="py-4">
        <CardContent className="space-y-4 px-4">
          <StepTitle
            title="Thông tin phiếu"
            hint={
              creating
                ? "Lưu phiếu là chốt danh sách thiết bị cần kiểm."
                : "Phạm vi và đợt không đổi được sau khi lập."
            }
          />
          <div className="form-flow">
            {creating ? <VoucherSchoolField control={control} record={record} setValue={setValue} /> : null}
            <DateField control={control} name="inventoryDate" label="Ngày kiểm kê" dateRule="PAST_OR_TODAY"
              rules={{ required: "Vui lòng chọn ngày kiểm kê", validate: { recent: (v: unknown) => (campaignId || record?.campaign?.id ? true : recentDateIssue("Ngày kiểm kê", v, record?.inventoryDate) ?? true) } }} />
            {creating && pinned ? (
              <div className="flex flex-col gap-1.5">
                <ReadOnlyCell label="Đợt của Sở" value={null} placeholder="Trường tự kiểm kê" />
                <p className="text-muted-foreground text-xs">
                  Phiếu theo đợt của Sở kiểm kê toàn trường nên do tài khoản quản lý cả trường lập.
                </p>
              </div>
            ) : creating ? (
              <CampaignPickerField control={control} name="campaign" label="Đợt của Sở"
                hint="Chọn khi kiểm kê theo đợt cấp trên phát động." current={campaign}
                // Chọn đợt thì lấy tên đợt làm tên phiếu nếu chưa gõ tên.
                onPicked={(c) => { if (!title && c?.name) setValue("title", c.name, { shouldDirty: true }); }} />
            ) : null}
            {/* Phạm vi chỉ chọn được khi lập và không theo đợt. Trường hợp khác chỉ ghi ở thẻ bên phải. */}
            {creating && !campaignId ? (
              <RefField control={control} name="room" resource="rooms" label="Phạm vi kiểm kê" placeholder="Cả trường"
                hint="Chọn một phòng nếu chỉ kiểm kê phòng đó."
                filters={scoped} disabledHint={schoolId ? undefined : "Chọn trường trước"} />
            ) : null}
            <TextField control={control} name="title" label="Tên phiếu" rule="NAME" rules={{ required: "Vui lòng nhập tên phiếu kiểm kê" }}
              placeholder="VD: Kiểm kê cuối năm" className="col-span-2" />
            {/* Tổ kiểm kê chọn từ nhân sự của trường. */}
            <StaffListField control={control} name="council" label="Tổ kiểm kê" schoolId={schoolId} required
              mustFill="Vui lòng chọn người trong tổ kiểm kê" max={COUNCIL_MAX} className="col-span-2" />
            <TextareaField control={control} name="note" label="Ghi chú" rule="NOTE" inGrid />
          </div>
        </CardContent>
      </Card>

      <Card className="py-4">
        <CardContent className="px-4">
          <Controller
            control={control}
            name="details"
            // Ô của khối Hội đồng sai thì chặn lưu như form phiếu chung.
            rules={{ validate: (v) => detailsError(config, v) ?? true }}
            render={({ field }) => (
              <VoucherDetailsFields config={config} value={field.value} onChange={field.onChange} schoolId={schoolId} />
            )}
          />
        </CardContent>
      </Card>
    </>
  );

  const side = (
    <Card className="gap-0 py-0">
      <SideSection title="Phiếu kiểm kê">
        <SideFact label="Số phiếu">
          {record?.code ? <span className="font-mono">{record.code}</span> : <span className="text-muted-foreground font-normal">Cấp khi trình</span>}
        </SideFact>
        {record?.school?.name ? <SideFact label="Trường">{record.school.name}</SideFact> : null}
        <SideFact label="Tên phiếu">{title || <span className="text-warning-text font-normal">Chưa nhập</span>}</SideFact>
        <SideFact label="Đợt">
          {(creating ? campaignId : record?.campaign) ? (record?.campaign?.name ?? "Theo đợt của Sở") : <span className="text-muted-foreground font-normal">Trường tự kiểm kê</span>}
        </SideFact>
        <SideFact label="Phạm vi">{creating ? (campaignId || !roomId ? "Cả trường" : "Một phòng (chọn ở ô Phạm vi)") : (record?.room?.name ?? "Cả trường")}</SideFact>
        <p className="bg-neutral-subtle text-neutral-text rounded-md px-2.5 py-2 text-xs">
          {creating
            ? campaignId
              ? "Kiểm kê toàn bộ theo đợt của cấp trên. Lập phiếu là chụp danh sách thiết bị của cả trường thành danh sách kiểm đếm."
              : "Trường tự kiểm kê. Lập phiếu là chụp danh sách thiết bị trong phạm vi đã chọn thành danh sách kiểm đếm."
            : "Phạm vi và đợt kiểm kê đã chốt lúc lập phiếu. Kết quả kiểm đếm ghi ở màn biên bản."}
        </p>
      </SideSection>
      <SideSection>
        <div className="grid gap-2">
          <Button type="submit" disabled={submitting}>
            <Save />
            {submitting ? "Đang lưu…" : creating ? "Lập phiếu" : "Lưu thay đổi"}
          </Button>
          <Button type="button" variant="outline" onClick={() => navigate(-1)}>
            Huỷ
          </Button>
        </div>
      </SideSection>
    </Card>
  );

  return <VoucherTwoColumn main={main} side={side} />;
}

/** Màn lập phiếu kiểm kê. */
export const InventorySessionCreate = () => {
  const {
    refineCore: { onFinish },
    ...form
  } = useForm({ refineCoreProps: { redirect: "show" }, defaultValues: DEFAULTS as any });

  // Mở từ "Lập phiếu cho đợt này" (?campaign=<id>) thì chọn sẵn đợt và lấy tên đợt làm tên phiếu.
  const [params] = useSearchParams();
  // Tài khoản một cơ sở không lập phiếu theo đợt.
  const pinned = getPinnedCampusId() != null;
  const campaignId = pinned ? null : Number(params.get("campaign")) || null;
  const { result: picked } = useOne<any>({ resource: "inventory_campaigns", id: campaignId ?? "", queryOptions: { enabled: campaignId != null } });
  useEffect(() => {
    if (!picked?.id) return;
    form.setValue("campaign.id" as any, picked.id);
    if (!form.getValues("title" as any)) form.setValue("title" as any, picked.title ?? picked.name ?? "");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [picked?.id]);

  // Sở đang mở đúng một đợt thì chọn sẵn đợt đó, người lập vẫn đổi được.
  const { result: openCampaigns } = useList<any>({
    resource: "inventory_campaigns",
    pagination: { currentPage: 1, pageSize: 50 },
    // Chỉ lấy đợt đã duyệt và lọc ở backend. Lọc ở trình duyệt sẽ mất đợt mới khi có nhiều đợt cũ.
    filters: [{ field: "status", operator: "eq", value: "APPROVED" }],
    queryOptions: { enabled: campaignId == null && !pinned },
  });
  const onlyOpen = pinned ? [] : (openCampaigns?.data ?? []);
  const soleOpen = onlyOpen.length === 1 ? onlyOpen[0] : null;
  useEffect(() => {
    if (!soleOpen?.id || form.getValues("campaign.id" as any)) return;
    form.setValue("campaign.id" as any, soleOpen.id);
    if (!form.getValues("title" as any)) form.setValue("title" as any, soleOpen.title ?? soleOpen.name ?? "");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [soleOpen?.id]);

  return (
    <CreateView>
      <CreateViewHeader />
      <Form {...form}>
        <form
          onSubmit={form.handleSubmit((v: any) => {
            if (councilTooLong(form, v.council)) return;
            return onFinish({
              school: v.school?.id ? { id: v.school.id } : null,
              campaign: v.campaign?.id ? { id: v.campaign.id } : null,
              title: v.title,
              inventoryDate: v.inventoryDate,
              room: v.room?.id ? { id: v.room.id } : null,
              council: v.council,
              note: v.note,
              details: v.details ?? {},
            });
          })}
          className="w-full"
        >
          <InventoryFormBody control={form.control as any} setValue={form.setValue} creating submitting={form.formState.isSubmitting}
            campaign={picked?.id ? { id: picked.id, name: picked.name ?? picked.title } : undefined} />
        </form>
      </Form>
    </CreateView>
  );
};

/** Màn sửa phiếu kiểm kê. */
export const InventorySessionEdit = () => {
  const navigate = useNavigate();
  const { showUrl } = useNavigation();
  const {
    refineCore: { onFinish, query },
    ...form
  } = useForm({ refineCoreProps: { redirect: "show" }, defaultValues: DEFAULTS as any });
  const record = query?.data?.data as InventorySession | undefined;

  useEffect(() => {
    if (!record) return;
    form.reset({
      title: record.title,
      inventoryDate: record.inventoryDate,
      council: record.council ?? "",
      conclusion: record.conclusion ?? "",
      note: record.note ?? "",
      details: record.details ?? {},
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [record?.id, record?.updatedAt]);

  if (query?.isLoading) {
    return (
      <EditView>
        <EditViewHeader />
        <Skeleton className="h-96 w-full" />
      </EditView>
    );
  }
  if (record && record.status !== "DRAFT") {
    return (
      <EditView>
        <EditViewHeader />
        <Alert>
          <Lock className="text-warning-text" />
          <AlertTitle>Biên bản không còn sửa được</AlertTitle>
          <AlertDescription>
            <p>Chỉ sửa được phiếu nháp. Biên bản đã trình thì chờ lãnh đạo trả lại mới sửa được, đã duyệt thì không sửa nữa.</p>
            <Button type="button" variant="outline" size="sm" onClick={() => navigate(-1)}>
              Quay lại biên bản
            </Button>
          </AlertDescription>
        </Alert>
      </EditView>
    );
  }

  // Không có quyền sửa thì chuyển sang trang chi tiết.
  if (record?._actions && !record._actions.includes("edit")) {
    return <Navigate to={showUrl("inventory_sessions", record.id)} replace />;
  }

  return (
    <EditView>
      <EditViewHeader />
      <Form {...form}>
        <form
          onSubmit={form.handleSubmit((v: any) => {
            if (councilTooLong(form, v.council)) return;
            return onFinish({
              title: v.title,
              inventoryDate: v.inventoryDate,
              council: v.council,
              note: v.note,
              details: v.details ?? {},
            });
          })}
          className="w-full"
        >
          <InventoryFormBody control={form.control as any} record={record} setValue={form.setValue}
            creating={false} submitting={form.formState.isSubmitting} />
        </form>
      </Form>
    </EditView>
  );
};
