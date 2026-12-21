import { useMemo, useState, type ComponentProps, type ReactNode } from "react";

import { LoadingOverlay } from "@/shared/components/layout/loading-overlay";
import { PrintSheet, type PrintTable } from "@/shared/components/print/print-sheet";
import { ShowView, ShowViewHeader } from "@/shared/components/views/show-view";
import { AttachmentsPanel } from "@/shared/components/voucher/attachments-panel";
import { RelatedVouchers } from "@/shared/components/voucher/related-vouchers";
import { RejectedNotice, ReturnedNotice } from "@/shared/components/voucher/returned-notice";
import { VoucherActions, type TuckedAction } from "@/shared/components/voucher/voucher-actions";
import { VoucherMoreMenu } from "@/shared/components/voucher/voucher-more-menu";
import { SideFact, SideSection, StepTitle, VoucherTwoColumn } from "@/shared/components/voucher/voucher-layout";
import { VoucherStatusBadge } from "@/shared/components/voucher/voucher-status";
import {
  DEFAULT_TIMELINE_WORDING,
  useVoucherEventCount,
  VoucherTimelineDialog,
  type TimelineWording,
} from "@/shared/components/voucher/voucher-timeline";
import { detailFacts, VoucherDetailsView } from "@/shared/components/voucher/voucher-details";
import { useVoucherForm } from "@/shared/hooks/use-voucher-form";
import { useVoucherApprovers } from "@/shared/hooks/use-voucher-events";
import { formatDateTime } from "@/shared/lib/format";
import { Card } from "@/shared/ui/card";
import { APPROVAL_STEP_LABELS, type ApprovalStep, type EquipmentLine, type VoucherApprovers, type VoucherBase } from "@/domains/voucher/types";

export type Fact = { label: string; value: ReactNode };

/**
 * Khung màn chi tiết dùng chung cho mọi loại phiếu. Bên trái là nội dung phiếu (thông tin, các dòng, tệp
 * đính kèm), bên phải là thẻ tóm tắt kèm các nút của bước hiện tại. Huỷ phiếu và Xoá nằm trong menu bánh
 * răng (`VoucherMoreMenu`).
 */
export function VoucherShowShell({
  resource,
  kind,
  record,
  loading,
  facts,
  actions,
  extraActions,
  children,
  attachmentsHint,
  print,
  timeline,
  sideFacts,
}: {
  /** Thông tin riêng của loại phiếu trên thẻ tóm tắt, đứng sau Trường. Mục để trống thì không hiện. */
  sideFacts?: Fact[];
  /** Chữ riêng cho phần quá trình, dùng cho phiếu không qua duyệt. */
  timeline?: TimelineWording;
  resource: string;
  /** Tên loại phiếu, ví dụ "Đề xuất mua sắm". */
  kind: string;
  record: VoucherBase | undefined;
  loading: boolean;
  facts: Fact[];
  /** Câu chữ riêng cho các nút duyệt. */
  actions?: Omit<ComponentProps<typeof VoucherActions>, "resource" | "record">;
  /** Nút riêng của loại phiếu, ví dụ "Lập phiếu ghi tăng". */
  extraActions?: ReactNode;
  children?: ReactNode;
  attachmentsHint?: string;
  /**
   * Bản in: tên chứng từ, bảng dòng, người ký. Mặc định in các thiết bị trên phiếu, ký "Người lập phiếu" và
   * "Thủ trưởng đơn vị".
   */
  print?: { title?: string; table?: PrintTable; signers?: string[] };
}) {
  const lines = (record as { lines?: EquipmentLine[] } | undefined)?.lines;
  const config = useVoucherForm(resource);
  const variant = (record as { kind?: string } | undefined)?.kind ?? null;
  const defaultTable: PrintTable | undefined = lines?.length && lines[0]?.equipment
    ? {
        headers: ["STT", "Mã thiết bị", "Tên thiết bị", "Vị trí", "Ghi chú"],
        rows: lines.map((l) => [l.lineNo, l.equipment.code, l.equipment.name, l.equipment.room?.name ?? "Kho", l.note ?? ""]),
      }
    : undefined;
  const [timelineOpen, setTimelineOpen] = useState(false);
  const wording = { ...DEFAULT_TIMELINE_WORDING, ...timeline };
  const eventCount = useVoucherEventCount(resource, record?.id);
  const { data: approvers } = useVoucherApprovers(resource, record?.id, record?.status);
  const approverText = approversText(approvers);
  // Menu bánh răng báo việc được chọn, `VoucherActions` mở hộp xác nhận.
  const [menuAction, setMenuAction] = useState<TuckedAction | null>(null);
  const tucked = useMemo(() => ({ request: menuAction, clear: () => setMenuAction(null) }), [menuAction]);
  return (
    <ShowView>
      <ShowViewHeader
        more={<VoucherMoreMenu resource={resource} record={record} onTimeline={() => setTimelineOpen(true)} onAction={setMenuAction} timelineLabel={wording.title} />}
        // Nút của phiếu nằm dưới thẻ tóm tắt. Truyền Fragment rỗng để khung không tự vẽ nút Sửa mặc định.
        actions={<></>}
      />
      <VoucherTimelineDialog resource={resource} id={record?.id} open={timelineOpen} onOpenChange={setTimelineOpen} wording={wording} />
      {record ? (
        <PrintSheet
          unit={record.school?.name}
          title={print?.title ?? kind}
          subtitle={record.code ? `Số: ${record.code}` : "Phiếu nháp, chưa cấp số"}
          facts={[
            ...facts.filter((f) => typeof f.value === "string" || typeof f.value === "number"),
            ...(record.note ? [{ label: "Ghi chú", value: record.note }] : []),
            ...detailFacts(config, record.details, variant),
          ]}
          table={print?.table ?? defaultTable}
          signers={print?.signers ?? ["Người lập phiếu", "Thủ trưởng đơn vị"]}
        />
      ) : null}
      <LoadingOverlay loading={loading}>
        <div className="print:hidden">
          <VoucherTwoColumn
            main={
              <>
                {record?.status === "DRAFT" && record.returnNote ? (
                  <ReturnedNotice resource={resource} id={record.id} note={record.returnNote} />
                ) : null}
                {record?.status === "REJECTED" && record.rejectReason ? (
                  <RejectedNotice resource={resource} id={record.id} note={record.rejectReason} />
                ) : null}
                <Card className="@container gap-4 px-4 py-4">
                  <StepTitle title="Thông tin phiếu" />
                  <dl className="grid gap-x-8 gap-y-5 @md:grid-cols-2 @3xl:grid-cols-3">
                    {/* Ô chưa khai thì không hiện. */}
                    {facts.filter((f) => !blankFact(f.value)).map((f) => (
                      <Fact key={f.label} label={f.label} value={f.value} />
                    ))}
                    {record?.note ? <Fact label="Ghi chú" value={record.note} /> : null}
                    {record?.cancelReason ? <Fact label="Lý do huỷ" value={record.cancelReason} /> : null}
                  </dl>
                </Card>

                {children}

                {/* Phiếu gốc và các phiếu được lập từ phiếu này. */}
                <RelatedVouchers resource={resource} id={record?.id} />

                <VoucherDetailsView config={config} details={record?.details} variant={variant}
                  draft={record?.status === "DRAFT"} />

                <AttachmentsPanel
                  resource={resource}
                  recordId={record?.id}
                  // Đã trình duyệt thì khoá tệp, không thêm, không xoá.
                  canWrite={record?._can?.write === true && record?.status === "DRAFT"}
                  description={attachmentsHint}
                />
              </>
            }
            side={
              <>
                <Card className="gap-0 py-0">
                  <SideSection title={kind}>
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="text-lg font-semibold tracking-tight">
                        {record?.code ?? <span className="text-muted-foreground text-sm font-normal">Chưa cấp số</span>}
                      </span>
                      {record ? <VoucherStatusBadge status={record.status} step={record.approvalStep} returned={!!record.returnNote} /> : null}
                    </div>
                    <SideFact label="Trường">{record?.school?.name}</SideFact>
                    {approverText ? <SideFact label="Người duyệt">{approverText}</SideFact> : null}
                    {(sideFacts ?? []).filter((f) => !blankFact(f.value)).map((f) => (
                      <SideFact key={f.label} label={f.label}>{f.value}</SideFact>
                    ))}
                    {record?.createdAt ? <SideFact label="Ngày lập">{formatDateTime(record.createdAt)}</SideFact> : null}
                    {record?.submittedAt ? <SideFact label={wording.submittedAt}>{formatDateTime(record.submittedAt)}</SideFact> : null}
                    {record?.completedAt ? <SideFact label="Hoàn tất lúc">{formatDateTime(record.completedAt)}</SideFact> : null}
                    {/* Quá trình duyệt mở trong hộp thoại. */}
                    <SideFact label={wording.title}>
                      {eventCount ? (
                        <button type="button" className="text-primary font-medium hover:underline" onClick={() => setTimelineOpen(true)}>
                          Xem {eventCount} bước
                        </button>
                      ) : (
                        <span className="text-muted-foreground font-normal">{wording.notSubmitted}</span>
                      )}
                    </SideFact>
                  </SideSection>
                  {/* Các nút của phiếu, nằm ngay dưới thông tin phiếu. */}
                  <VoucherActions resource={resource} record={record} tucked={tucked} layout="side" extra={extraActions} {...actions} />
                </Card>
              </>
            }
          />
        </div>
      </LoadingOverlay>
    </ShowView>
  );
}

/**
 * Dòng "Người duyệt" ghi vai trò, không ghi tên. Đang chờ là bước đang chờ, nháp là bước đầu kèm "(khi trình)",
 * đã quyết là người quyết cuối. Chưa ai có quyền duyệt thì ghi rõ. Phiếu huỷ không có dòng này.
 */
function approversText(a: VoucherApprovers | undefined): ReactNode {
  if (!a) return null;
  if (a.pending || a.upcoming) {
    if (!a.step) return null;
    if (!a.people.length) {
      return <span className="text-warning-text">Chưa có tài khoản {APPROVAL_STEP_LABELS[a.step]}</span>;
    }
    const role = capitalize(APPROVAL_STEP_LABELS[a.step]);
    return a.upcoming ? <>{role} <span className="text-muted-foreground font-normal">(khi trình)</span></> : role;
  }
  // Đã quyết: vai trò của người quyết cuối.
  const last = a.people.map((p) => p.step).filter((s): s is ApprovalStep => s != null).at(-1);
  return last ? capitalize(APPROVAL_STEP_LABELS[last]) : null;
}

const capitalize = (s: string) => s.charAt(0).toUpperCase() + s.slice(1);

/** Ô chưa khai: trống hoặc đã được đổi thành dấu gạch. */
const blankFact = (v: ReactNode) => v === null || v === undefined || v === "" || v === "—" || v === "-";

function Fact({ label, value }: Fact) {
  return (
    <div className="flex flex-col gap-1">
      <dt className="text-muted-foreground text-sm">{label}:</dt>
      <dd className="text-foreground text-sm font-medium">{value ?? "—"}</dd>
    </div>
  );
}
