import { useInvalidate, useNavigation, useNotification } from "@refinedev/core";
import { useQueryClient } from "@tanstack/react-query";
import { Ban, CheckCircle2, CornerUpLeft, PackageCheck, Send, XCircle } from "lucide-react";
import { useEffect, useRef, useState, type ReactNode } from "react";

import { kyInstance } from "@/shared/api/data";
import { DeleteButton } from "@/shared/components/buttons/delete";
import { EditButton } from "@/shared/components/buttons/edit";
import { AlertDialog } from "@/shared/ui/alert-dialog";
import { ConfirmContent } from "@/shared/components/confirm/confirm-content";
import { Button } from "@/shared/ui/button";
import { cn } from "@/shared/lib/utils";
import { Label } from "@/shared/ui/label";
import { Textarea } from "@/shared/ui/textarea";
import { maxLengthOf, textError } from "@/shared/lib/field-rules";
import { errorMessage } from "@/shared/lib/api-error";
import type { VoucherAction, VoucherBase } from "@/domains/voucher/types";

type WorkflowAction = "submit" | "approve" | "return" | "reject" | "cancel" | "complete";

type ActionText = {
  label: string;
  title: string;
  description: ReactNode;
  confirm: string;
  done: string;
  /** Ô lời nhắn: không khai là không hỏi, "optional" là không bắt buộc, "required" là bắt buộc. */
  note?: "optional" | "required";
  noteLabel?: string;
  /** Lý do chưa làm được việc này. Có thì nút mờ và lý do hiện dưới nút. */
  blocked?: string | null;
};

const DEFAULT_TEXT: Record<WorkflowAction, ActionText> = {
  submit: {
    label: "Trình duyệt",
    title: "Trình phiếu lên duyệt?",
    description: "Phiếu được chuyển tới người duyệt. Trong lúc chờ duyệt thì không sửa được.",
    confirm: "Trình duyệt",
    done: "Đã trình phiếu",
  },
  approve: {
    label: "Duyệt",
    title: "Duyệt phiếu?",
    description: "Phiếu sang bước duyệt tiếp theo, hoặc xong nếu đây là bước cuối.",
    confirm: "Duyệt",
    done: "Đã duyệt phiếu",
    note: "optional",
    noteLabel: "Ý kiến (không bắt buộc)",
  },
  return: {
    label: "Trả lại",
    title: "Trả phiếu về người lập?",
    description: "Người lập sẽ sửa rồi trình lại. Số phiếu giữ nguyên.",
    confirm: "Trả lại",
    done: "Đã trả phiếu về người lập",
    note: "required",
    noteLabel: "Cần sửa gì",
  },
  reject: {
    label: "Từ chối",
    title: "Từ chối phiếu?",
    description: "Phiếu dừng hẳn, không trình lại được. Thiết bị vẫn như trước khi lập phiếu.",
    confirm: "Từ chối",
    done: "Đã từ chối phiếu",
    note: "required",
    noteLabel: "Lý do từ chối",
  },
  cancel: {
    label: "Huỷ phiếu",
    title: "Huỷ phiếu này?",
    description: 'Phiếu không bị xoá, vẫn nằm trong danh sách với trạng thái "Đã huỷ".',
    confirm: "Huỷ phiếu",
    done: "Đã huỷ phiếu",
    note: "optional",
    noteLabel: "Lý do (không bắt buộc)",
  },
  complete: {
    label: "Hoàn tất",
    title: "Hoàn tất phiếu?",
    description: "Hệ thống sẽ cập nhật thiết bị theo phiếu. Sau đó phiếu không sửa được nữa.",
    confirm: "Hoàn tất",
    done: "Đã hoàn tất phiếu",
    note: "optional",
    noteLabel: "Ghi chú (không bắt buộc)",
  },
};

/**
 * Chữ của nút trình khi phiếu không qua cấp duyệt nào (`submit_direct`): bấm là hệ thống ghi nhận và khoá
 * phiếu ngay.
 */
const DIRECT_SUBMIT_TEXT: ActionText = {
  label: "Duyệt",
  title: "Duyệt phiếu?",
  description: "Phiếu này không cần trình lên cấp trên. Duyệt xong hệ thống ghi nhận ngay và phiếu không sửa được nữa.",
  confirm: "Duyệt",
  done: "Đã duyệt, hệ thống đã ghi nhận phiếu",
};

const ICONS: Record<WorkflowAction, ReactNode> = {
  submit: <Send />,
  approve: <CheckCircle2 />,
  return: <CornerUpLeft />,
  reject: <XCircle />,
  cancel: <Ban />,
  complete: <PackageCheck />,
};

/** Các thao tác được đưa vào menu bánh răng thay vì thành nút. */
export type TuckedAction = "cancel" | "delete" | "reject";

/**
 * Cụm nút duyệt dùng chung cho mọi loại phiếu. Nút nào hiện là theo `_actions` của backend, không suy ra từ trạng
 * thái, vì chỉ backend biết người đang xem có thuộc cấp đang chờ duyệt không.
 * @param text thay câu chữ cho loại phiếu cụ thể, ví dụ "Duyệt và ghi tăng"
 * @param invalidates các resource khác cần tải lại sau khi phiếu đổi trạng thái
 * @param layout "side" là cụm nút trong thẻ tóm tắt bên phải, mặc định "bar" là hàng nút ở đầu trang
 * @param extra nút riêng của loại phiếu, đứng cùng nhóm việc chính
 * @param tucked đưa Huỷ phiếu và Xoá vào menu bánh răng. Menu báo việc được chọn qua `request`, cụm này mở hộp xác
 * nhận
 */

export function VoucherActions({
  resource,
  record,
  text,
  invalidates = [],
  hide = [],
  tucked,
  layout = "bar",
  extra,
}: {
  resource: string;
  record: VoucherBase | undefined;
  text?: Partial<Record<WorkflowAction, Partial<ActionText>>>;
  invalidates?: string[];
  hide?: VoucherAction[];
  tucked?: { request: TuckedAction | null; clear: () => void };
  layout?: "bar" | "side";
  extra?: ReactNode;
}) {
  const { open } = useNotification();
  const invalidate = useInvalidate();
  const { list } = useNavigation();
  const queryClient = useQueryClient();
  const [pending, setPending] = useState<WorkflowAction | null>(null);
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const deleteButton = useRef<HTMLButtonElement>(null);
  const request = tucked?.request ?? null;
  const clearRequest = tucked?.clear;
  useEffect(() => {
    if (!request) return;
    if (request === "cancel" || request === "reject") {
      setNote("");
      setPending(request);
    } else {
      // Bấm `DeleteButton` đang ẩn để dùng lại quyền, hộp xác nhận và điều hướng của nó.
      deleteButton.current?.click();
    }
    clearRequest?.();
  }, [request, clearRequest]);

  if (!record) return null;
  const allowed = new Set((record._actions ?? []).filter((a) => !hide.includes(a)));
  const direct = allowed.has("submit_direct");
  const texts = (action: WorkflowAction): ActionText => ({
    ...(action === "submit" && direct ? DIRECT_SUBMIT_TEXT : DEFAULT_TEXT[action]),
    ...text?.[action],
  });
  const current = pending ? texts(pending) : null;

  async function run(action: WorkflowAction) {
    if (!record) return;
    const t = texts(action);
    if (t.note === "required" && !note.trim()) {
      open?.({ type: "error", message: `Hãy ghi ${t.noteLabel?.toLowerCase() ?? "lời nhắn"}` });
      return;
    }
    // Cùng luật với `VoucherController.NoteRequest` (tối đa 500 ký tự) và `VoucherWorkflow.requireNote` (lý do tối
    // thiểu 5 ký tự).
    const noteProblem = t.note === "required"
      ? textError("REASON", t.noteLabel ?? "Lý do", note, 500, 5)
      : textError("NOTE", t.noteLabel ?? "Ghi chú", note);
    if (noteProblem) {
      open?.({ type: "error", message: noteProblem });
      return;
    }
    setBusy(true);
    try {
      await kyInstance.post(`${resource}/${record.id}/${action}`, { json: { note: note.trim() || null } });
      open?.({ type: "success", message: t.done });
      setPending(null);
      setNote("");
      void invalidate({ resource, invalidates: ["list", "detail"], id: record.id });
      for (const other of invalidates) void invalidate({ resource: other, invalidates: ["list"] });
      void queryClient.invalidateQueries({ queryKey: ["voucher_events", resource, record.id] });
    } catch (error) {
      open?.({ type: "error", message: await errorMessage(error), description: "Không thực hiện được" });
    } finally {
      setBusy(false);
    }
  }

  const side = layout === "side";
  const button = (action: WorkflowAction, variant: "default" | "outline" | "destructive" = "outline", className?: string) => {
    if (!allowed.has(action)) return null;
    const why = texts(action).blocked;
    const el = (
      <Button
        key={action}
        type="button"
        variant={variant}
        size={side && variant === "default" ? "lg" : undefined}
        className={cn(side && "w-full", className)}
        disabled={busy || !!why}
        title={why ?? undefined}
        onClick={() => {
          setNote("");
          setPending(action);
        }}
      >
        {ICONS[action]}
        {texts(action).label}
      </Button>
    );
    return why ? (
      <div key={action} className={cn("space-y-1", side && "w-full")}>
        {el}
        <p className="text-muted-foreground text-center text-xs">{why}</p>
      </div>
    ) : el;
  };

  // Huỷ phiếu thường nằm trong menu bánh răng. Phiếu bị trả về thì đưa ra ngoài cạnh nút Sửa.
  const cancelOut = !tucked || !!record.returnNote;
  const cancelTone = "text-destructive hover:bg-destructive/10 hover:text-destructive";
  // Có menu bánh răng thì nút Xoá chỉ ẩn đi, vẫn giữ để menu gọi tới.
  const deleteEl = allowed.has("delete") ? (
    <DeleteButton
      ref={deleteButton}
      variant="outline"
      className={tucked ? "hidden" : cn(side && "w-full", "text-destructive hover:bg-destructive hover:text-destructive-foreground")}
      recordItemId={record.id}
      record={record}
      noun="phiếu"
      // Xoá xong thì về danh sách vì phiếu đang xem không còn.
      onSuccess={() => list(resource, "replace")}
    />
  ) : null;

  const dialog = (
    <AlertDialog open={pending !== null} onOpenChange={(o) => !o && setPending(null)}>
      <ConfirmContent
        tone={pending === "reject" || pending === "cancel" ? "danger" : pending === "return" ? "warning" : "neutral"}
        icon={pending ? ICONS[pending] : undefined}
        title={current?.title}
        description={current?.description}
        cancelLabel={pending === "cancel" ? "Giữ phiếu" : "Chưa, để sau"}
        confirmLabel={current?.confirm}
        busy={busy}
        keepOpen
        onConfirm={() => {
          if (pending) void run(pending);
        }}
      >
        {current?.note ? (
          <div className="space-y-2">
            <Label htmlFor="voucher-note">
              {current.noteLabel}
              {current.note === "required" ? <span className="text-destructive"> *</span> : null}
            </Label>
            <Textarea id="voucher-note" rows={2} value={note} onChange={(e) => setNote(e.target.value)} maxLength={maxLengthOf("NOTE")} />
            {textError("NOTE", current.noteLabel ?? "Ghi chú", note) ? (
              <p className="text-destructive text-sm">{textError("NOTE", current.noteLabel ?? "Ghi chú", note)}</p>
            ) : null}
          </div>
        ) : null}
      </ConfirmContent>
    </AlertDialog>
  );

  if (side) {
    const primary = [button("submit", "default"), button("approve", "default"), button("complete", "default")].filter(Boolean);
    const secondary = [
      allowed.has("edit") ? <EditButton key="edit" variant="outline" className="w-full" recordItemId={record.id} /> : null,
      button("return"),
      button("reject", "outline", cancelTone),
      cancelOut ? button("cancel", "outline", cancelTone) : null,
      tucked ? null : deleteEl,
    ].filter(Boolean);
    const shown = primary.length + secondary.length + (extra ? 1 : 0) > 0;
    return (
      <>
        {shown ? (
          <section className="bg-muted/30 grid gap-2 border-t px-4 py-3.5 last:rounded-b-[inherit]">
            {primary}
            {extra}
            {secondary.length ? (
              // Một nút phụ thì đủ bề rộng, từ hai nút thì mỗi hàng hai, nút lẻ cuối chiếm cả hàng.
              <div className={cn("grid gap-2", secondary.length > 1 && "grid-cols-2 [&>*:last-child:nth-child(odd)]:col-span-2")}>
                {secondary}
              </div>
            ) : null}
          </section>
        ) : null}
        {tucked ? deleteEl : null}
        {dialog}
      </>
    );
  }

  return (
    <>
      {cancelOut ? button("cancel") : null}
      {allowed.has("edit") ? <EditButton variant="outline" recordItemId={record.id} /> : null}
      {deleteEl}
      {button("submit", "default")}
      {button("reject", "outline", cancelTone)}
      {button("return")}
      {button("approve", "default")}
      {button("complete", "default")}
      {extra}
      {dialog}
    </>
  );
}
