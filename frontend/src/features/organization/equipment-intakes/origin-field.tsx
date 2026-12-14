import { useInvalidate, useNotification, useOne } from "@refinedev/core";
import { Lock, X } from "lucide-react";
import { Link, useNavigate, useSearchParams } from "react-router";
import { useEffect, useRef, useState } from "react";
import { useController, useFormContext, useWatch, type Control } from "react-hook-form";

import { kyInstance } from "@/shared/api/data";
import { ConfirmContent } from "@/shared/components/confirm/confirm-content";
import { errorMessage } from "@/shared/lib/api-error";
import { AlertDialog } from "@/shared/ui/alert-dialog";
import { ChoiceWithNote } from "@/shared/components/form/choice-with-note";
import { FormHint } from "@/shared/components/form/help-hint";
import { useOriginRules } from "@/shared/hooks/use-origin-rules";
import { FormField, FormItem, FormLabel, FormMessage } from "@/shared/ui/form";
import { fundingAllowed } from "@/domains/equipment/types";
import { VOUCHER_ROUTES } from "@/domains/equipment/types";
import type { IntakeSource } from "@/domains/equipment-intake/types";
import { IntakeSourceButton, IntakeSourcePicker, isSourceKind } from "./source-picker";
import { maxLengthOf, textRules } from "@/shared/lib/field-rules";
import { headFieldsOf } from "./head-fields";

/* eslint-disable @typescript-eslint/no-explicit-any */

const SOURCE_LABELS: Record<string, string> = {
  purchase_proposals: "đề xuất mua sắm",
  inventory_sessions: "biên bản kiểm kê",
};

/** Tên phiếu nguồn, ví dụ "đề xuất mua sắm DX-2026-00012", kèm liên kết nếu biết đường dẫn của loại phiếu đó. */
export function IntakeSourceLink({ source }: { source: IntakeSource }) {
  // Phiếu nhớ đề xuất của trường nên tên kế hoạch phải đọc qua đề xuất. Chưa đọc được thì hiện số đề xuất.
  const viaProposal = source.resource === "purchase_proposals" && source.id != null;
  const { result: proposal } = useOne<{ plan?: { id: number; title: string } | null }>({
    resource: "purchase_proposals",
    id: source.id ?? "",
    queryOptions: { enabled: viaProposal, retry: false, staleTime: 5 * 60_000 },
    errorNotification: false,
  });
  if (viaProposal && proposal?.plan) {
    return (
      <Link to={`/procurement-plans/show/${proposal.plan.id}`} className="text-primary font-medium hover:underline" title={proposal.plan.title}>
        {proposal.plan.title}
      </Link>
    );
  }
  const route = VOUCHER_ROUTES[source.resource];
  const text = `${SOURCE_LABELS[source.resource] ?? "phiếu"} ${source.code ?? ""}`.trim();
  return route && source.id ? (
    <Link to={`${route}/show/${source.id}`} className="text-primary font-medium hover:underline">
      {text}
    </Link>
  ) : (
    <span className="font-medium">{text}</span>
  );
}

/**
 * Ô nguồn hình thành của phiếu ghi tăng, mỗi phiếu một nguồn.
 * Các ô khác phụ thuộc nó, nên đổi nguồn thì gỡ nguồn kinh phí và hình thức mua sắm không còn hợp.
 * Phiếu lập từ đề xuất mua sắm, biên bản kiểm kê thì ô này bị khoá và nói rõ lý do.
 */
export function IntakeOriginFields({ control, record }: { control: Control<any>; record?: any }) {
  const { origins, ruleOf } = useOriginRules();
  const { getValues, setValue } = useFormContext();
  const originId = useWatch({ control, name: "originSource.id" });
  const rule = ruleOf(originId);
  // Nguồn "Khác" bắt buộc ghi rõ ngay trong ô.
  const otherOrigin = origins.find((o) => ruleOf(o.id)?.noteRequired);
  const { field: noteField, fieldState: noteState } = useController({
    control, name: "originNote", rules: rule?.noteRequired ? textRules("SHORT_TEXT", "Ghi rõ nguồn hình thành", { max: 200, min: 5 }) : undefined,
  });
  const source: IntakeSource | null = record?.source ?? null;
  // Đã có thiết bị thì khoá nguồn hình thành, muốn đổi phải xoá hết thiết bị. Nếu không phiếu sẽ lệch với phiếu nguồn
  // và nguồn kinh phí.
  const lineCount = ((useWatch({ control, name: "lines" }) as unknown[] | undefined) ?? []).length;
  const lockedByLines = !source && lineCount > 0;
  // Lập tay với nguồn mua sắm theo kế hoạch hoặc kiểm kê thừa thì hỏi ngay phiếu nguồn, chỉ lúc lập mới.
  const schoolId = useWatch({ control, name: "school.id" }) as number | null | undefined;
  const originCode = origins.find((o) => String(o.id) === String(originId ?? ""))?.systemKey;
  const sourceKind = !record && isSourceKind(originCode) ? originCode : null;
  const [picking, setPicking] = useState(false);

  // Chọn lại kế hoạch của một phiếu nháp lập từ đề xuất mua sắm: xoá phiếu nháp này rồi chọn lại, đề xuất tự trở lại
  // "chờ nhập hàng".
  // Phiếu nháp từ biên bản kiểm kê không chọn lại được vì hệ thống chỉ lập nó lúc duyệt biên bản.
  const navigate = useNavigate();
  const invalidate = useInvalidate();
  const { open: notify } = useNotification();
  const mayRepick = !!record && source?.resource === "purchase_proposals" && record.status === "DRAFT" && (record._actions ?? []).includes("delete");
  const [repick, setRepick] = useState(false);
  const [repicking, setRepicking] = useState(false);
  async function dropAndRepick() {
    setRepicking(true);
    try {
      await kyInstance.delete(`equipment_intakes/${record.id}`);
      void invalidate({ resource: "equipment_intakes", invalidates: ["list"] });
      void invalidate({ resource: "purchase_proposals", invalidates: ["list", "detail"] });
      void navigate("/equipment-intakes/create?pick=MUA_SAM", { replace: true });
    } catch (error) {
      notify?.({ type: "error", message: await errorMessage(error) });
      setRepicking(false);
      setRepick(false);
    }
  }
  // Vừa bỏ phiếu nháp để chọn lại (`?pick=<mã nguồn>`): chọn sẵn nguồn hình thành đó và mở hộp chọn phiếu.
  const [params] = useSearchParams();
  const pickCode = record ? null : params.get("pick");
  useEffect(() => {
    if (!pickCode || getValues("originSource.id")) return;
    const origin = origins.find((o) => o.systemKey === pickCode);
    if (!origin) return;
    setValue("originSource", { id: origin.id, name: origin.name }, { shouldValidate: true });
    setPicking(isSourceKind(origin.systemKey));
  }, [pickCode, origins, getValues, setValue]);
  // Nguồn trước khi đổi, để trả về nếu đóng hộp chọn mà không chọn phiếu.
  const before = useRef<{ id: number | null; name?: string } | null>(null);
  const change = (id: string) => {
    before.current = (getValues("originSource") as { id: number | null; name?: string } | null) ?? null;
    // Radix `Select` gửi `""` khi danh sách chưa tải xong. Phải bỏ qua, nếu không nguồn hình thành bị ghi đè thành 0.
    if (!id) return;
    setValue("originSource", { id: Number(id), name: origins.find((o) => String(o.id) === id)?.name }, { shouldDirty: true, shouldValidate: true });
    if (!record && isSourceKind(origins.find((o) => String(o.id) === id)?.systemKey)) setPicking(true);
    const next = ruleOf(id);
    if (!next) return;
    // Gỡ giá trị của các ô chứng từ mà nguồn mới không có.
    const shown = headFieldsOf(origins.find((o) => String(o.id) === id)?.systemKey);
    if (!shown.supplier) setValue("supplier", "", { shouldDirty: true });
    if (!shown.documentNo) setValue("documentNo", "", { shouldDirty: true });
    if (!shown.documentDate) setValue("documentDate", null, { shouldDirty: true });
    if (!next.noteRequired) setValue("originNote", "", { shouldDirty: true });
    if (!fundingAllowed(next, getValues("fundingSource"))) setValue("fundingSource", null, { shouldDirty: true });
    if (!next.acquisitionMethod) {
      setValue("acquisitionMethod", { id: null }, { shouldDirty: true });
      setValue("acquisitionNoteHead", "", { shouldDirty: true });
    }
    ((getValues("lines") ?? []) as any[]).forEach((line, i) => {
      if (!fundingAllowed(next, line?.fundingSource)) setValue(`lines.${i}.fundingSource`, null, { shouldDirty: true });
      if (!next.acquisitionMethod && line?.acquisitionMethod?.id) setValue(`lines.${i}.acquisitionMethod`, { id: null }, { shouldDirty: true });
    });
  };

  // Nguồn mua sắm theo kế hoạch và kiểm kê thừa phải có phiếu nguồn. Đóng hộp mà không chọn thì trả về nguồn trước đó.
  const cancelPick = () => {
    const prev = before.current;
    setValue("originSource", prev?.id ? prev : { id: null }, { shouldDirty: true, shouldValidate: true });
    notify?.(sourceKind === "KIEM_KE_THUA"
      ? { type: "error", message: "Chưa chọn biên bản kiểm kê", description: "Nguồn hình thành \"Kiểm kê thừa\" phải theo một biên bản kiểm kê đã duyệt." }
      : { type: "error", message: "Chưa chọn kế hoạch mua sắm", description: "Nguồn hình thành \"Kế hoạch mua sắm\" phải theo một kế hoạch đã duyệt của Sở." });
  };

  return (
    <>
      <FormField
        control={control}
        name="originSource.id"
        // Bắt buộc cả khi lưu nháp, backend cũng chặn.
        rules={{ validate: (v) => (v != null && v !== "" ? true : "Vui lòng chọn nguồn hình thành") }}
        render={({ field, fieldState }) => (
          // Cột co theo khung để dòng "Lập từ …" dài không đè ô bên cạnh.
          <FormItem className="grid-cols-[minmax(0,1fr)]">
            <FormLabel required>Nguồn hình thành</FormLabel>
            <FormHint>
              {source
                ? "Phiếu lập từ phiếu nghiệp vụ khác nên nguồn hình thành theo phiếu đó, không đổi được."
                : originCode === "PHAN_BO"
                  ? "Cấp trên giao về theo quyết định: Sở, Phòng, UBND mua sắm tập trung rồi bàn giao; dự án giao về; đơn vị không dùng hệ thống chuyển sang."
                  : "Thiết bị trên phiếu này từ đâu ra. Một phiếu một nguồn; hàng từ nguồn khác thì lập phiếu khác."}
            </FormHint>
            {/* "Khác" ghi rõ ngay trong ô. Danh mục chưa tải xong vẫn phải có mục cho giá trị đang chọn, nếu không
                Radix hiện ô trống. */}
            <div className="relative">
            <ChoiceWithNote value={field.value == null ? "" : String(field.value)} onChange={change} disabled={!!source || lockedByLines}
              invalid={!!fieldState.error || !!noteState.error}
              options={[
                ...(field.value != null && !origins.some((o) => String(o.id) === String(field.value)) && record?.originSource?.name
                  ? [{ value: String(field.value), label: record.originSource.name as string }] : []),
                ...origins.map((o) => ({ value: String(o.id), label: o.name })),
              ]}
              otherValue={otherOrigin ? String(otherOrigin.id) : "__"}
              placeholder="Vui lòng chọn nguồn hình thành" notePlaceholder="Nguồn khác: ghi rõ" noteMax={maxLengthOf("SHORT_TEXT", 200)}
              note={noteField.value} onNoteChange={noteField.onChange} onNoteBlur={noteField.onBlur} />
            {source || lockedByLines ? (
              <span className="bg-muted pointer-events-none absolute top-[1.125rem] right-2 flex size-6 -translate-y-1/2 items-center justify-center rounded">
                <Lock className="text-muted-foreground size-3.5" />
              </span>
            ) : null}
            </div>
            {lockedByLines ? (
              <p className="text-muted-foreground text-xs" title="Xoá hết thiết bị trong danh sách để đổi nguồn hình thành">
                Đã có danh sách thiết bị ghi tăng
              </p>
            ) : null}
            {source ? (
              <p className="text-muted-foreground flex items-center gap-1.5 text-xs">
                <span className="min-w-0 truncate">Lập từ <IntakeSourceLink source={source} /></span>
                {mayRepick ? (
                  <button type="button" aria-label="Bỏ phiếu nguồn để chọn lại" title="Bỏ phiếu nguồn để chọn lại"
                    className="hover:bg-muted hover:text-destructive-text ms-auto shrink-0 rounded-sm p-0.5" onClick={() => setRepick(true)}>
                    <X className="size-3.5" />
                  </button>
                ) : null}
              </p>
            ) : null}
            {sourceKind ? <IntakeSourceButton kind={sourceKind} onClick={() => setPicking(true)} /> : null}
            <FormMessage>{noteState.error?.message}</FormMessage>
          </FormItem>
        )}
      />
      <AlertDialog open={repick} onOpenChange={(o) => !repicking && setRepick(o)}>
        <ConfirmContent
          tone="warning"
          title="Bỏ phiếu nháp này để chọn kế hoạch khác?"
          description={`Phiếu ghi tăng nháp này bị xoá cùng những gì đã sửa trên nó, và đề xuất ${source?.code ?? ""} trở lại chờ nhập hàng. Sau đó chọn lại kế hoạch mua sắm, hoặc lập tay không theo kế hoạch nào.`}
          cancelLabel="Giữ phiếu này"
          confirmLabel="Bỏ phiếu, chọn lại"
          destructive
          busy={repicking}
          keepOpen
          onConfirm={() => void dropAndRepick()}
        />
      </AlertDialog>
      {sourceKind ? <IntakeSourcePicker kind={sourceKind} schoolId={schoolId} open={picking} onOpenChange={setPicking}
        onCancel={cancelPick} /> : null}
    </>
  );
}
