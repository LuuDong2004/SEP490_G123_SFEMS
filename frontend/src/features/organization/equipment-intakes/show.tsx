import { RejectedNotice, ReturnedNotice } from "@/shared/components/voucher/returned-notice";
import { useOne, useShow } from "@refinedev/core";
import {
  Ban,
  CheckCircle2,
  CircleAlert,
  Clock,
  FilePen,
  History,
  PackageCheck,
  XCircle,
} from "lucide-react";
import { useMemo, useState, type ReactNode, Fragment } from "react";
import { Link, useNavigate } from "react-router";

import { LoadingOverlay } from "@/shared/components/layout/loading-overlay";
import { DocumentSheet } from "@/shared/components/print/document-sheet";
import { useVoucherView } from "@/shared/hooks/use-voucher-view";
import { useVoucherEvents } from "@/shared/hooks/use-voucher-events";
import { ShowView, ShowViewHeader } from "@/shared/components/views/show-view";
import { AttachmentsPanel } from "@/shared/components/voucher/attachments-panel";
import { RelatedVouchers } from "@/shared/components/voucher/related-vouchers";
import { VoucherActions, type TuckedAction } from "@/shared/components/voucher/voucher-actions";
import { VoucherMoreMenu } from "@/shared/components/voucher/voucher-more-menu";
import { VoucherViewSwitch } from "@/shared/components/voucher/voucher-view-switch";
import { detailFacts, lineDetailsText } from "@/shared/components/voucher/voucher-details";
import type { Details } from "@/domains/voucher/form-types";
import { CompletionList, SideFact, SideSection, VoucherTwoColumn } from "@/shared/components/voucher/voucher-layout";
import { VoucherStatusBadge } from "@/shared/components/voucher/voucher-status";
import { VoucherTimelineDialog, useVoucherEventCount } from "@/shared/components/voucher/voucher-timeline";
import { useVoucherForm } from "@/shared/hooks/use-voucher-form";
import { formatDateTime, formatPlainDate } from "@/shared/lib/format";
import { HelpHint } from "@/shared/components/form/help-hint";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Card } from "@/shared/ui/card";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { DropdownMenuItem } from "@/shared/ui/dropdown-menu";
import { Popover, PopoverContent, PopoverTrigger } from "@/shared/ui/popover";
import { FUNDING_LABELS } from "@/domains/equipment/types";
import { TRACKING_TYPE_LABELS } from "@/domains/equipment-catalog/types";
import type { EquipmentIntake, IntakeLine } from "@/domains/equipment-intake/types";
import type { VoucherFormConfig } from "@/domains/voucher/form-types";
import type { VoucherStatus } from "@/domains/voucher/types";
import { documentNoun, LineStatus } from "./lines-editor";
import { AssetCodeList, AssetCodesCell } from "./asset-codes";
import { useIntakeAssets, type IntakeAsset } from "./use-intake-assets";

/** Lưới cột của bảng dòng ở màn xem, cùng thứ tự với form lập phiếu. Phiếu đã ghi tăng có thêm cột "Mã thiết bị". */
const SHOW_GRID =
  "grid grid-cols-[1.75rem_8.5rem_minmax(12rem,1fr)_5.5rem_5rem_7.5rem_8rem_3.25rem] items-center gap-x-3 [&>*]:min-w-0";
const COMPLETED_GRID =
  "grid grid-cols-[1.75rem_minmax(10rem,13rem)_8.5rem_minmax(12rem,1fr)_5.5rem_5rem_7.5rem_8rem_3.25rem] items-center gap-x-3 [&>*]:min-w-0";
/** Bề rộng tối thiểu bằng tổng cột nhỏ nhất, khe và lề, để cột cuối cuộn ngang tới được. */
const SHOW_MIN_W = "min-w-[58.25rem]";
const COMPLETED_MIN_W = "min-w-[69rem]";
import { useOriginRules } from "@/shared/hooks/use-origin-rules";
import { IntakeSourceLink } from "./origin-field";
import { intakeReadiness, lineIssues } from "./readiness";
import { headFieldsOf } from "./head-fields";

/* eslint-disable @typescript-eslint/no-explicit-any */

const money = new Intl.NumberFormat("vi-VN");

/** Mô tả trạng thái của phiếu ở thẻ bên phải. */
const STAGE: Record<VoucherStatus, { icon: ReactNode; tone: string; text: string }> = {
  DRAFT: {
    icon: <FilePen />,
    tone: "bg-neutral-subtle text-neutral-text",
    text: "Nháp, chưa trình",
  },
  PENDING: {
    icon: <Clock />,
    tone: "bg-warning-subtle text-warning-text",
    text: "Đang chờ duyệt",
  },
  APPROVED: {
    icon: <CheckCircle2 />,
    tone: "bg-info-subtle text-info-text",
    text: "Đã duyệt",
  },
  COMPLETED: {
    icon: <PackageCheck />,
    tone: "bg-success-subtle text-success-text",
    text: "Đã ghi tăng",
  },
  REJECTED: {
    icon: <XCircle />,
    tone: "bg-destructive-subtle text-destructive-text",
    text: "Bị từ chối",
  },
  CANCELLED: {
    icon: <Ban />,
    tone: "bg-neutral-subtle text-neutral-text",
    text: "Đã huỷ",
  },
};

/** Đường dẫn tới màn Thiết bị, lọc sẵn thiết bị của phiếu này. */
function assetsLink(record: { id: number; code?: string | null }) {
  return `/equipment?drill=intake.id:${record.id}&drillLabel=${encodeURIComponent(`phiếu ${record.code ?? "ghi tăng"}`)}`;
}

/** Menu phụ của phiếu: xem thiết bị đã sinh, tải lại, huỷ, xoá. */
function IntakeMoreMenu({ record, onTimeline, onAction }: {
  record: EquipmentIntake | undefined;
  onTimeline: () => void;
  /** Huỷ phiếu, Xoá: hộp hỏi lại do `VoucherActions` mở. */
  onAction: (action: TuckedAction) => void;
}) {
  const navigate = useNavigate();
  const generated = record?.status === "COMPLETED" ? record.generatedCount ?? 0 : 0;
  return (
    <VoucherMoreMenu resource="equipment_intakes" record={record} onTimeline={onTimeline} onAction={onAction}>
      {generated > 0 && record ? (
        <DropdownMenuItem onSelect={() => navigate(assetsLink(record))}>
          <CheckCircle2 />
          Xem thiết bị đã ghi tăng
          <span className="text-muted-foreground ms-auto text-xs tabular-nums">{generated}</span>
        </DropdownMenuItem>
      ) : null}
    </VoucherMoreMenu>
  );
}

/** Chứng từ của một dòng: của dòng, không có thì của đầu phiếu (phiếu cũ). */
function effective(line: IntakeLine, head: EquipmentIntake | undefined) {
  return {
    supplier: line.supplier ?? head?.supplier,
    documentNo: line.documentNo ?? head?.documentNo,
    documentDate: line.documentDate ?? head?.documentDate,
    fundingSource: line.fundingSource ?? head?.fundingSource,
    acquisitionMethod: line.acquisitionMethod ?? head?.acquisitionMethod,
    warrantyMonths: line.warrantyMonths ?? head?.warrantyMonths,
  };
}

/** Một mục "Tên: giá trị" trên cùng một dòng. */
function Fact({ label, children, wide }: { label: string; children: ReactNode; wide?: boolean }) {
  return (
    <div className={cn("flex min-w-0 items-baseline gap-1.5 text-sm", wide && "sm:col-span-2")}>
      <dt className="text-muted-foreground shrink-0">{label}:</dt>
      <dd className="min-w-0 font-medium break-words">{children ?? <span className="text-muted-foreground font-normal">Chưa khai</span>}</dd>
    </div>
  );
}

/**
 * Hộp chi tiết một thiết bị trên phiếu, chỉ xem. Nhóm nào trống thì ẩn. Phiếu đã ghi tăng thì liệt kê từng thiết
 * bị.
 */
function LineShowDialog({ line, head, config, issues, canWrite, assets, onClose }: {
  line: IntakeLine;
  head: EquipmentIntake | undefined;
  config: VoucherFormConfig | undefined;
  issues: string[];
  canWrite: boolean;
  assets?: IntakeAsset[];
  onClose: () => void;
}) {
  const doc = effective(line, head);
  const mismatch = line.receivedQuantity !== line.documentQuantity;
  const extra = lineDetailsText(config, (line as any).details);
  const unit = line.packUnit?.name ?? line.unit?.name ?? "";
  const title = line.catalog?.name ?? line.name;
  const ownDocument = line.supplier != null || line.documentNo != null || line.documentDate != null;
  const hasTech = !!(line.model || line.manufacturer || line.otherInfo);
  const serials = line.serialNumbers?.some((x) => x) ? line.serialNumbers : null;
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent size="wide" className="overflow-y-auto">
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>
            {[line.catalog?.code, line.trackingType ? TRACKING_TYPE_LABELS[line.trackingType] : null,
              `${line.receivedQuantity} ${unit}`.trim(), `nhận vào ${line.room?.name ?? "Kho"}`].filter(Boolean).join(" · ")}
          </DialogDescription>
          <MissingBeforeSubmit items={issues} inDialog />
        </DialogHeader>
        <section className="space-y-3">
          <h4 className="text-overline text-muted-foreground">Số lượng và giá</h4>
          <dl className="grid gap-x-4 gap-y-3 sm:grid-cols-2 lg:grid-cols-4">
            <Fact label="Số lượng">
              <span className={mismatch ? "text-warning-text" : undefined}>{line.receivedQuantity}</span>
              {unit ? <span className="text-muted-foreground font-normal"> {unit}</span> : null}
              {mismatch ? <span className="text-muted-foreground font-normal"> · hoá đơn ghi {line.documentQuantity}</span> : null}
            </Fact>
            {line.packUnit && line.packSize != null ? (
              <>
                <Fact label="Quy cách">{`1 ${line.packUnit.name} = ${Number(line.packSize).toLocaleString("vi-VN", { useGrouping: false })} ${line.unit?.name ?? ""}`}</Fact>
                <Fact label="Vào hệ thống">{`${Number(line.stockQuantity ?? 0).toLocaleString("vi-VN", { useGrouping: false })} ${line.unit?.name ?? ""}`}</Fact>
              </>
            ) : null}
            <Fact label="Đơn giá">{line.unitPrice != null ? `${money.format(line.unitPrice)} đ` : null}</Fact>
            <Fact label="Thành tiền">{line.amount != null ? `${money.format(line.amount)} đ` : null}</Fact>
            {doc.warrantyMonths != null ? <Fact label="Bảo hành">{`${doc.warrantyMonths} tháng`}</Fact> : null}
            {line.name && line.name !== title ? <Fact label="Tên trên chứng từ" wide>{line.name}</Fact> : null}
            {line.varianceReason ? <Fact label="Lý do nhận khác hoá đơn" wide>{line.varianceReason}</Fact> : null}
          </dl>
        </section>
        {hasTech ? (
          <section className="space-y-3">
            <h4 className="text-overline text-muted-foreground">Model, hãng, thông tin khác</h4>
            <dl className="grid gap-x-4 gap-y-3 sm:grid-cols-2 lg:grid-cols-4">
              {line.model ? <Fact label="Model">{line.model}</Fact> : null}
              {line.manufacturer ? <Fact label="Hãng sản xuất">{line.manufacturer}</Fact> : null}
              {line.otherInfo ? <Fact label="Thông tin khác" wide>{line.otherInfo}</Fact> : null}
            </dl>
          </section>
        ) : null}
        <section className="space-y-3">
          <h4 className="text-overline text-muted-foreground">Hoá đơn và nguồn kinh phí</h4>
          <dl className="grid gap-x-4 gap-y-3 sm:grid-cols-2 lg:grid-cols-4">
            {ownDocument ? (
              <>
                <Fact label="Nhà cung cấp" wide>{doc.supplier}</Fact>
                <Fact label="Số hoá đơn / hợp đồng">{doc.documentNo}</Fact>
                <Fact label="Ngày hoá đơn">{doc.documentDate ? formatPlainDate(doc.documentDate) : null}</Fact>
              </>
            ) : (
              <Fact label="Hoá đơn" wide>
                Theo hoá đơn của phiếu
                {doc.documentNo ? <span className="text-muted-foreground font-normal"> · {doc.documentNo}</span> : null}
              </Fact>
            )}
            {doc.fundingSource ? (
              <Fact label="Nguồn kinh phí">{`${FUNDING_LABELS[doc.fundingSource] ?? doc.fundingSource}${line.fundingNote ? `: ${line.fundingNote}` : ""}`}</Fact>
            ) : null}
            {doc.acquisitionMethod ? <Fact label="Hình thức mua sắm">{`${doc.acquisitionMethod.name}${line.acquisitionNote ? `: ${line.acquisitionNote}` : ""}`}</Fact> : null}
          </dl>
        </section>
        {extra ? (
          <section className="space-y-2">
            <h4 className="text-overline text-muted-foreground">Thông tin bổ sung</h4>
            <p className="text-sm">{extra}</p>
          </section>
        ) : null}
        {assets?.length ? (
          <section className="space-y-1">
            <h4 className="text-overline text-muted-foreground">{assets.length} thiết bị đã ghi tăng</h4>
            <AssetCodeList assets={assets} unit={line.packUnit?.name ?? line.unit?.name} unitPrice={line.unitPrice}
              quantityEach={line.trackingType === "serial" ? 1 : line.receivedQuantity} />
          </section>
        ) : serials ? (
          <section className="space-y-2">
            <h4 className="text-overline text-muted-foreground">Số serial</h4>
            {/* Serial lưu theo vị trí nên ghi kèm số thứ tự máy và bỏ ô trống. */}
            <p className="text-sm">{serials.map((x, i) => (x ? `Máy ${i + 1}: ${x}` : null)).filter(Boolean).join(" · ")}</p>
          </section>
        ) : null}
        {line.id != null ? (
          <AttachmentsPanel
            resource="equipment_intake_lines"
            title="Tệp hoá đơn"
            recordId={line.id}
            canWrite={canWrite}
            compact
            description="Hoá đơn, hợp đồng riêng của thiết bị này. Xem lại được ở từng hồ sơ thiết bị sau khi ghi tăng."
          />
        ) : null}
      </DialogContent>
    </Dialog>
  );
}

/** Chứng từ của cả phiếu gom từ các dòng, phiếu nhiều hoá đơn thì đủ mọi hoá đơn. */
function documentsOf(record: EquipmentIntake) {
  const lines = record.lines ?? [];
  const distinct = <T,>(pick: (e: ReturnType<typeof effective>) => T | null | undefined) =>
    [...new Set(lines.map((l) => pick(effective(l, record))).filter((v): v is T => v != null && v !== ""))];
  return {
    suppliers: distinct((e) => e.supplier),
    invoices: distinct((e) => e.documentNo),
    dates: distinct((e) => e.documentDate),
    fundings: distinct((e) => e.fundingSource) as string[],
    methods: distinct((e) => e.acquisitionMethod?.name),
  };
}

/** Phiếu ghi tăng dạng văn bản để in, ký và lưu hồ sơ. */
function IntakeDocument({ record, config }: { record: EquipmentIntake; config: VoucherFormConfig | undefined }) {
  const d = (record.details ?? {}) as Record<string, any>;
  const named = (v: any) => (v && typeof v === "object" ? v.name : v) as string | undefined;
  const lines = record.lines ?? [];
  const { suppliers, invoices, fundings } = documentsOf(record);
  const hasVariance = lines.some((l) => l.receivedQuantity !== l.documentQuantity);
  // Lần trình và lần duyệt gần nhất trong nhật ký phiếu.
  const { data: eventData } = useVoucherEvents("equipment_intakes", record.id);
  const events = Array.isArray(eventData) ? eventData : [];
  const last = (action: string) => [...events].reverse().find((e) => e.action === action);
  const submitted = last("SUBMIT");
  const approved = last("APPROVE");
  // Thủ kho là cán bộ phụ trách phòng kho nhận hàng, cùng người với hồ sơ thiết bị (EquipmentLifecycle.keeperOf).
  // Phiếu cũ đã khai tay thì giữ người đã khai.
  const storedKeeper = named(d.warehouseKeeper);
  const storeRoomId = lines.find((l) => l.room?.id)?.room?.id;
  const { result: storeRoom } = useOne<{ managingStaff?: { name?: string } | null }>({
    resource: "rooms",
    id: storeRoomId,
    queryOptions: { enabled: !storedKeeper && storeRoomId != null },
    errorNotification: false,
  });
  const keeper = storedKeeper ?? storeRoom?.managingStaff?.name;
  const qty = (l: IntakeLine) => (hasVariance ? [l.documentQuantity, l.receivedQuantity] : [l.receivedQuantity]);
  // Trường cấu hình thêm mà văn bản chưa có chỗ riêng thì vẫn hiện.
  const known = new Set(["deliveredBy", "delivererPhone", "deliveryRepresentative", "receiverName", "receiverPosition", "warehouseKeeper", "inspectionResult", "handoverMinutesNo"]);
  const extra = (config?.sections ?? []).flatMap((sec) => sec.fields)
    .filter((f) => !known.has(f.key) && d[f.key] != null && d[f.key] !== "")
    .map((f) => ({ label: f.label, value: named(d[f.key]) }));
  return (
    <DocumentSheet
      unit={record.school?.name}
      title="Phiếu ghi tăng thiết bị"
      number={record.code}
      date={record.intakeDate}
      facts={[
        { label: "Nguồn hình thành", value: record.originSource ? `${record.originSource.name}${record.originNote ? ` (${record.originNote})` : ""}` : null },
        { label: "Nguồn kinh phí", value: fundings.map((f) => FUNDING_LABELS[f] ?? f).join(", ") || null },
        { label: "Nhà cung cấp", value: suppliers.join("; ") || null, wide: suppliers.join("; ").length > 40 },
        { label: "Hoá đơn, hợp đồng số", value: invoices.join(", ") || null },
        { label: "Người giao", value: [d.deliveredBy, d.deliveryRepresentative ? `đại diện ${d.deliveryRepresentative}` : null, d.delivererPhone ? `ĐT ${d.delivererPhone}` : null].filter(Boolean).join(", ") || null },
        { label: "Người nhận", value: d.receiverName || null },
        { label: "Biên bản bàn giao số", value: d.handoverMinutesNo },
        ...extra,
        { label: "Ghi chú", value: record.note, wide: true },
      ]}
      table={{
        headers: ["STT", "Tên thiết bị", "Mã DM thiết bị", "ĐVT", ...(hasVariance ? ["SL chứng từ", "SL thực nhận"] : ["Số lượng"]), "Đơn giá", "Thành tiền"],
        rows: lines.map((l, i) => [
          i + 1,
          l.name || l.catalog?.name,
          l.catalog?.code ?? "",
          l.unit?.name ?? "",
          ...qty(l),
          l.unitPrice != null ? money.format(l.unitPrice) : "",
          l.amount != null ? money.format(l.amount) : "",
        ]),
        footer: [
          "",
          "Tổng cộng (đồng)",
          "",
          "",
          // Khác đơn vị tính thì không cộng số lượng.
          ...(record.totalReceived == null ? (hasVariance ? ["", ""] : [""])
            : hasVariance ? [lines.reduce((s, l) => s + l.documentQuantity, 0), record.totalReceived] : [record.totalReceived]),
          "",
          record.lines?.some((l) => l.unitPrice != null) ? money.format(Number(record.totalAmount ?? 0)) : "",
        ],
        alignCenter: [0, 3],
        alignRight: hasVariance ? [4, 5, 6, 7] : [4, 5, 6],
        grow: 1,
      }}
      // Chữ ký theo quy trình: cán bộ thiết bị lập và trình, lãnh đạo trường duyệt, hiện dấu kèm thời điểm từ nhật ký
      // phiếu.
      // Người giao ký tay. Thủ kho chỉ có khi kho đã khai người phụ trách.
      signers={[
        { title: "Người giao", name: d.deliveredBy },
        ...(keeper ? [{ title: "Thủ kho", name: keeper }] : []),
        {
          title: "Người lập phiếu",
          hint: "(Cán bộ thiết bị)",
          name: submitted?.actorName ?? record.createdBy?.name,
          stamp: submitted ? `Đã trình ${formatDateTime(submitted.createdAt)}` : null,
        },
        {
          title: "Lãnh đạo trường",
          hint: "(Duyệt, ghi tăng)",
          name: approved?.actorName,
          stamp: approved ? `Đã duyệt ${formatDateTime(approved.createdAt)}` : record.status === "PENDING" ? "Chờ duyệt" : null,
        },
      ]}
    />
  );
}

/**
 * Màn chi tiết phiếu ghi tăng (`/equipment-intakes/show/:id`).
 * Cột trái: bảng thiết bị, biên bản giao nhận, tệp đính kèm. Cột phải: thông tin phiếu, tổng tiền, việc cần hoàn
 * thiện của phiếu nháp.
 * Duyệt xong là ghi tăng: sinh thiết bị và khoá phiếu.
 */
export const EquipmentIntakeShow = () => {
  const { result: record, query } = useShow<EquipmentIntake>({});
  const completed = record?.status === "COMPLETED";
  const draft = record?.status === "DRAFT";
  const config = useVoucherForm("equipment_intakes");
  const stage = record ? STAGE[record.status] : null;
  const [timelineOpen, setTimelineOpen] = useState(false);
  const [opened, setOpened] = useState<number | null>(null);
  const [codesOpen, setCodesOpen] = useState<Set<number>>(() => new Set());
  const toggleCodes = (lineId: number) =>
    setCodesOpen((prev) => {
      const next = new Set(prev);
      if (next.has(lineId)) next.delete(lineId); else next.add(lineId);
      return next;
    });
  const eventCount = useVoucherEventCount("equipment_intakes", record?.id);
  const catalogOf = (l: any) => ({ trackingType: l?.trackingType, unit: l?.unit, assetCategory: l?.assetCategory });
  const rule = useOriginRules().ruleOf(record?.originSource?.id);
  const head = headFieldsOf(rule?.code ?? record?.originSource?.systemKey);
  const docs = record ? documentsOf(record) : null;
  /** Phiếu nhiều hoá đơn thì nối giá trị của các dòng bằng dấu phẩy. */
  const joined = (values: string[] | undefined, own: string | null | undefined) =>
    values && values.length > 1 ? values.join(", ") : own ?? values?.[0] ?? null;
  const readiness = intakeReadiness(record ?? {}, catalogOf, config, rule);
  const missing = readiness.filter((i) => !i.ok);
  const lines = record?.lines ?? [];
  const assets = useIntakeAssets(record?.id, completed);
  const showCodes = completed && assets.canRead;
  const grid = showCodes ? COMPLETED_GRID : SHOW_GRID;
  const issuesOf = (l: IntakeLine) => (draft ? lineIssues(l, catalogOf(l), config, record?.fundingSource, rule) : []);
  const canWrite = record?._can?.write === true;
  // Tệp đính kèm chỉ thêm, xoá khi phiếu còn nháp, kể cả nháp bị trả lại. Backend chặn cùng luật.
  const canAttach = draft && canWrite;
  // Hai dạng xem "Làm việc" và "Văn bản", nhớ theo người dùng.
  const [view, setView] = useVoucherView("intake");
  // Huỷ phiếu và Xoá nằm trong menu bánh răng. Menu báo việc được chọn, `VoucherActions` mở hộp hỏi lại.
  const [menuAction, setMenuAction] = useState<TuckedAction | null>(null);
  const tucked = useMemo(() => ({ request: menuAction, clear: () => setMenuAction(null) }), [menuAction]);

  const alerts = (
    <>
      {draft && record?.returnNote ? (
        <ReturnedNotice resource="equipment_intakes" id={record.id} note={record.returnNote} />
      ) : null}
      {record?.status === "REJECTED" && record.rejectReason ? (
        <RejectedNotice resource="equipment_intakes" id={record.id} note={record.rejectReason} />
      ) : null}
    </>
  );

  const main = view === "document" ? (
    <>
      {alerts}
      {record ? <IntakeDocument record={record} config={config} /> : null}
      <VoucherTimelineDialog resource="equipment_intakes" id={record?.id} open={timelineOpen} onOpenChange={setTimelineOpen} />
    </>
  ) : (
    <>
      {alerts}

      <Card className="gap-0 overflow-hidden py-0">
        <div className="px-4 pt-4 pb-3">
          <h3 className="flex items-center gap-2 text-base font-semibold">
            Danh sách thiết bị ghi tăng
            <HelpHint>
              {completed
                ? "Bấm vào dòng để xem chứng từ, hoá đơn."
                : "Bấm vào dòng để xem chứng từ, hoá đơn. Thiết bị được ghi tăng khi lãnh đạo trường duyệt phiếu."}
            </HelpHint>
          </h3>
        </div>
        <div className="overflow-x-auto border-t">
          <div className={showCodes ? COMPLETED_MIN_W : SHOW_MIN_W}>
            <div className={cn(grid, "bg-table-head text-overline text-table-head-text border-b px-3 py-2.5")}>
              <span className="text-center">#</span>
              {showCodes ? <span>Đã ghi tăng</span> : null}
              <span>Mã DM thiết bị</span>
              <span>Thiết bị</span>
              <span className="text-right">Số lượng</span>
              <span>ĐVT</span>
              <span className="text-right">Đơn giá</span>
              <span className="text-right">Thành tiền</span>
              {/* Cột "Đủ" chỉ có ở phiếu nháp. */}
              <span className="text-center" title={draft ? "Đủ để trình chưa" : undefined}>{draft ? "Đủ" : ""}</span>
            </div>
            {lines.map((line, i) => {
              const supplier = effective(line, record).supplier;
              // Mỗi hoá đơn một dòng tiêu đề ngay trên các thiết bị của nó.
              const docs = (record?.documents ?? []) as any[];
              const docAt = docs.findIndex((d) => d.id === line.documentId);
              const doc = docAt >= 0 ? docs[docAt] : null;
              const firstOfDoc = !!doc && lines.findIndex((x: any) => x.documentId === line.documentId) === i;
              const docNoun = documentNoun(record?.originSource?.systemKey) ?? "chứng từ";
              const mismatch = line.receivedQuantity !== line.documentQuantity;
              return (
                <Fragment key={line.id ?? line.lineNo}>
                {firstOfDoc ? (
                  <div className="bg-surface-subtle flex flex-wrap items-center gap-x-3 gap-y-1 border-b px-3 py-2 text-sm">
                    <span className="bg-primary text-primary-foreground rounded-md px-2 py-0.5 text-xs font-semibold whitespace-nowrap">
                      {docNoun.charAt(0).toUpperCase() + docNoun.slice(1)} {docAt + 1}
                    </span>
                    {/* Chỉ hiện tên nhà cung cấp, thông tin khác nằm ở thẻ bên phải và hộp chi tiết. */}
                    <span className="text-muted-foreground min-w-0 flex-1 truncate">{doc.supplier || "Chưa khai nhà cung cấp"}</span>
                  </div>
                ) : null}
                <div
                  key={line.id ?? line.lineNo}
                  role="button"
                  tabIndex={0}
                  onClick={() => setOpened(i)}
                  onKeyDown={(e) => {
                    if (e.key === "Enter" || e.key === " ") {
                      e.preventDefault();
                      setOpened(i);
                    }
                  }}
                  className={cn(grid, "hover:bg-muted/40 focus-visible:bg-muted/40 cursor-pointer border-b px-3 py-3 text-sm outline-none last:border-b-0")}
                >
                  <span className="text-muted-foreground text-center tabular-nums">{line.lineNo}</span>
                  {showCodes ? (
                    <AssetCodesCell
                      assets={line.id != null ? assets.byLine.get(line.id) : undefined}
                      loading={assets.loading}
                      open={line.id != null && codesOpen.has(line.id)}
                      onToggle={() => line.id != null && toggleCodes(line.id)}
                    />
                  ) : null}
                  <span className="text-primary truncate font-mono text-xs" title={line.catalog?.code}>{line.catalog?.code}</span>
                  {/* Chỉ hiện tên thiết bị. Cách quản lý, nhà cung cấp xem khi rê chuột. */}
                  <div className="truncate font-medium"
                    title={[line.name || line.catalog?.name, line.trackingType ? TRACKING_TYPE_LABELS[line.trackingType] : null, supplier].filter(Boolean).join(" · ")}
                  >
                    {line.name || line.catalog?.name}
                  </div>
                  <div className="text-right tabular-nums">
                    <span className={cn("font-medium", mismatch && "text-warning-text")}>{money.format(line.receivedQuantity)}</span>
                    {mismatch ? <div className="text-warning-text text-[0.6875rem]">HĐ {line.documentQuantity}</div> : null}
                    {completed && line.trackingType === "serial" && line.generatedCount !== line.receivedQuantity ? (
                      <div className="text-warning-text text-[0.6875rem]">ghi tăng {line.generatedCount}</div>
                    ) : null}
                  </div>
                  <span className="text-muted-foreground truncate" title={line.packUnit?.name ?? line.unit?.name}>{line.packUnit?.name ?? line.unit?.name ?? ""}</span>
                  <span className="text-right tabular-nums">{line.unitPrice != null ? money.format(line.unitPrice) : ""}</span>
                  <span className="text-right font-medium tabular-nums">{line.amount != null ? money.format(line.amount) : ""}</span>
                  {draft ? (
                    <LineStatus issues={issuesOf(line)} />
                  ) : (
                    <span />
                  )}
                  {showCodes && line.id != null && codesOpen.has(line.id) && (assets.byLine.get(line.id)?.length ?? 0) > 0 ? (
                    <AssetCodeList assets={assets.byLine.get(line.id)!} grid={grid} lineNo={line.lineNo}
                      quantityEach={line.trackingType === "serial" ? 1 : line.receivedQuantity}
                      unit={line.packUnit?.name ?? line.unit?.name} unitPrice={line.unitPrice} />
                  ) : null}
                </div>
                </Fragment>
              );
            })}
            {/* Tổng tiền ở chân bảng, dưới cột Thành tiền. */}
            {lines.length ? (
              <div className={cn(grid, "bg-surface-subtle border-t px-3 py-2.5 text-sm")}>
                <span className={cn("text-muted-foreground tabular-nums whitespace-nowrap", showCodes ? "col-span-3" : "col-span-2")}>
                  {record?.kindCount ?? lines.length} loại thiết bị
                </span>
                <span />
                {/* Khác đơn vị tính thì không cộng số lượng. */}
                <span className="text-right font-semibold tabular-nums">{record?.totalReceived != null ? money.format(record.totalReceived) : ""}</span>
                <span />
                <span className="text-muted-foreground text-right font-medium">Tổng cộng</span>
                <span className="text-right text-base font-semibold tabular-nums">
                  {`${money.format(Number(record?.totalAmount ?? 0))} đ`}
                </span>
                <span />
              </div>
            ) : null}
          </div>
        </div>
      </Card>

      {record && (record.documents ?? []).length ? (
        <div className={cn("grid gap-4", (record.documents ?? []).length > 1 && "lg:grid-cols-2")}>
          {(record.documents ?? []).map((d, i) => {
            const n = documentNoun(record?.originSource?.systemKey) ?? "chứng từ";
            return (
              <AttachmentsPanel key={d.id} resource="equipment_intake_documents" recordId={d.id} canWrite={canAttach} compact
                title={`Tệp ${n} ${(record.documents ?? []).length > 1 ? i + 1 : ""}`.trim()}
                description={[d.supplier, d.documentNo ? `số ${d.documentNo}` : null].filter(Boolean).join(" · ") || undefined} />
            );
          })}
        </div>
      ) : null}

      <HandoverCard config={config} details={record?.details} draft={draft} />

      <RelatedVouchers resource="equipment_intakes" id={record?.id} />

      <AttachmentsPanel
        resource="equipment_intakes"
        recordId={record?.id}
        canWrite={canAttach}
        compact
        description="Biên bản giao nhận và giấy tờ chung của phiếu. Hoá đơn của dòng nào thì bấm vào dòng đó để xem."
      />

      {opened != null && lines[opened] ? (
        <LineShowDialog
          line={lines[opened]}
          head={record}
          config={config}
          issues={issuesOf(lines[opened])}
          canWrite={canAttach}
          assets={showCodes && lines[opened].id != null ? assets.byLine.get(lines[opened].id!) : undefined}
          onClose={() => setOpened(null)}
        />
      ) : null}
      <VoucherTimelineDialog resource="equipment_intakes" id={record?.id} open={timelineOpen} onOpenChange={setTimelineOpen} />
    </>
  );

  const side = (
    <Card className="gap-0 py-0">
      <SideSection
        title="Phiếu ghi tăng"
        aside={
          <Button type="button" variant="ghost" size="sm" className="-me-2 h-7" onClick={() => setTimelineOpen(true)}>
            <History />
            Quá trình{eventCount ? ` (${eventCount})` : ""}
          </Button>
        }
      >
        <SideFact label="Số phiếu">
          {record?.code ? <span className="font-mono">{record.code}</span> : <span className="text-muted-foreground font-normal">Cấp khi trình</span>}
        </SideFact>
        <SideFact label="Người lập">{record?.createdBy?.name}</SideFact>
        <SideFact label="Trường">{record?.school?.name}</SideFact>
        <SideFact label="Ngày lập phiếu">{formatDateTime(record?.createdAt)}</SideFact>
        <SideFact label="Ngày ghi tăng">
          {record?.status === "COMPLETED" ? formatPlainDate(record?.intakeDate) : <span className="text-muted-foreground font-normal">Khi phiếu được duyệt</span>}
        </SideFact>
        <SideFact label="Năm học">{record?.schoolYear?.name ?? <span className="text-warning-text font-normal">Chưa chọn</span>}</SideFact>
        <SideFact label="Nguồn hình thành">
          {record?.originSource
            ? `${record.originSource.name}${record.originNote ? `: ${record.originNote}` : ""}`
            : <span className="text-warning-text font-normal">Chưa chọn</span>}
        </SideFact>
        {/* Nhãn chứng từ theo nguồn hình thành, giống form. Phiếu nhiều hoá đơn thì ghi đủ hoá đơn của các dòng. */}
        {(() => {
          const fundings = docs?.fundings.length ? docs.fundings : record?.fundingSource ? [record.fundingSource] : [];
          const supplier = joined(docs?.suppliers, record?.supplier);
          const documentNo = joined(docs?.invoices, record?.documentNo);
          const dates = docs?.dates.length ? docs.dates : record?.documentDate ? [record.documentDate] : [];
          const method = joined(docs?.methods, record?.acquisitionMethod?.name);
          return (
            <>
              {fundings.length ? <SideFact label="Nguồn kinh phí">{fundings.map((f) => FUNDING_LABELS[f] ?? f).join(", ")}</SideFact> : null}
              {supplier && head.supplier ? <SideFact label={head.supplier}>{supplier}</SideFact> : null}
              {documentNo && head.documentNo ? <SideFact label={head.documentNo.label}>{documentNo}</SideFact> : null}
              {dates.length && head.documentDate ? <SideFact label={head.documentDate}>{dates.map((x) => formatPlainDate(x)).join(", ")}</SideFact> : null}
              {method ? <SideFact label="Hình thức mua sắm">{method}</SideFact> : null}
            </>
          );
        })()}
        {record?.source ? <SideFact label="Lập từ"><IntakeSourceLink source={record.source} /></SideFact> : null}
        {record?.note ? <SideFact label="Ghi chú">{record.note}</SideFact> : null}
        {record?.cancelReason ? <SideFact label="Lý do huỷ">{record.cancelReason}</SideFact> : null}
        {stage ? (
          <p className={cn("flex items-start gap-2 rounded-md px-2.5 py-2 text-xs [&_svg]:mt-px [&_svg]:size-3.5 [&_svg]:shrink-0", stage.tone)}>
            {stage.icon}
            {completed && record?.confirmedAt ? `Đã ghi tăng lúc ${formatDateTime(record.confirmedAt)}` : stage.text}
          </p>
        ) : null}
      </SideSection>
      <VoucherActions
        resource="equipment_intakes"
        record={record}
        invalidates={["equipment", "equipment_items"]}
        tucked={tucked}
        layout="side"
        text={{
          approve: {
            label: "Duyệt và ghi tăng",
            title: "Duyệt phiếu và ghi tăng thiết bị?",
            description: (
              <div className="space-y-2">
                <p>
                  Mỗi thiết bị quản lý từng cái sẽ có một mã riêng. Vật tư tiêu hao thì mỗi dòng một mã chung cho cả lô.
                </p>
                <p>
                  {record?.totalReceived != null ? (
                    <>Tổng <span className="text-foreground font-medium">{record.totalReceived}</span> đơn vị trên{" "}</>
                  ) : "Gồm "}
                  <span className="text-foreground font-medium">{record?.lineCount ?? 0}</span> dòng. Sau khi duyệt,
                  phiếu KHÔNG sửa được nữa.
                </p>
              </div>
            ),
            confirm: "Duyệt và ghi tăng",
            done: "Đã duyệt, thiết bị đã được ghi tăng",
          },
        }}
      />

      <SideSection title="Số lượng thiết bị">
        {/* Các dòng khác đơn vị tính thì không có tổng số lượng, hiện số loại thiết bị. */}
        <div className="text-2xl font-semibold tracking-tight tabular-nums">
          {record?.totalReceived != null ? (
            <>{money.format(record.totalReceived)} <span className="text-muted-foreground text-base font-normal">đơn vị</span></>
          ) : (
            <>{record?.kindCount ?? 0} <span className="text-muted-foreground text-base font-normal">loại thiết bị</span></>
          )}
        </div>
        <p className="text-muted-foreground text-xs tabular-nums">
          {record?.totalReceived != null ? `${record?.kindCount ?? 0} loại thiết bị` : "Khác đơn vị tính"}
          {completed ? ` · đã sinh ${record?.generatedCount ?? 0} hồ sơ` : ""}
        </p>
        {completed && (record?.generatedCount ?? 0) > 0 && record ? (
          <div className="pt-1">
            <Button asChild variant="outline" size="sm" className="w-full">
              <Link to={assetsLink(record)}>
                <CheckCircle2 />
                Xem thiết bị
              </Link>
            </Button>
          </div>
        ) : null}
      </SideSection>

      {draft ? (
        <SideSection title={missing.length ? `Cần hoàn thiện (${missing.length})` : "Kiểm tra trước khi trình"}>
          <CompletionList
            showDone
            items={readiness.map((i) => ({ ...i, onClick: !i.ok && i.lines?.length ? () => setOpened(i.lines![0]) : undefined }))}
          />
          {missing.length && canWrite ? <p className="text-muted-foreground text-xs">Bấm Sửa trên đầu trang để hoàn thiện.</p> : null}
        </SideSection>
      ) : null}

    </Card>
  );

  return (
    <ShowView>
      <ShowViewHeader
        meta={
          record ? (
            <>
              <VoucherStatusBadge status={record.status} step={record.approvalStep} returned={!!record.returnNote} />
            </>
          ) : null
        }
        more={
          <IntakeMoreMenu record={record} onTimeline={() => setTimelineOpen(true)} onAction={setMenuAction} />
        }
        actions={
          <>
            {record ? (
              <VoucherViewSwitch view={view} onChange={setView} />
            ) : null}
          </>
        }
      />

      <LoadingOverlay loading={query.isLoading}>
        <VoucherTwoColumn main={main} side={side} />
      </LoadingOverlay>
    </ShowView>
  );
};

/**
 * Nút nhỏ "Còn thiếu N" mở danh sách việc còn thiếu trước khi trình, thay cho dải cảnh báo luôn hiện. Đủ thì ẩn.
 * Nằm trong hộp thoại thì bấm trong hộp không đóng popup (`inDialog`).
 */
function MissingBeforeSubmit({ items, title = "Còn thiếu trước khi trình", inDialog }: { items: string[]; title?: string; inDialog?: boolean }) {
  if (!items.length) return null;
  const keepOpen = (e: Event) => {
    if ((e.target as Element | null)?.closest?.("[role=dialog],[role=alertdialog]")) e.preventDefault();
  };
  return (
    <Popover>
      <PopoverTrigger asChild>
        <Button type="button" variant="ghost" size="sm" className={cn("text-warning-text h-7 px-2", inDialog && "-ms-2 self-start")}>
          <CircleAlert />
          Còn thiếu {items.length}
        </Button>
      </PopoverTrigger>
      <PopoverContent align={inDialog ? "start" : "end"} className="w-auto max-w-sm p-3 text-sm"
        {...(inDialog ? { onInteractOutside: keepOpen, onFocusOutside: keepOpen } : {})}>
        <p className="mb-1.5 font-medium">{title}</p>
        <ul className="text-muted-foreground list-disc space-y-1 ps-4 text-xs">
          {items.map((i, n) => <li key={`${n}:${i}`}>{i}</li>)}
        </ul>
      </PopoverContent>
    </Popover>
  );
}

/** Các ô của bên giao, bên nhận, vẽ trong khung riêng. */
const HANDOVER_SIDES = {
  "Bên giao": [["deliveredBy", "Người giao"], ["delivererPhone", "Số điện thoại"]],
  "Bên nhận": [["receiverName", "Người nhận"], ["receiverPosition", "Chức vụ"]],
} as const;

/** Biên bản giao nhận ở dạng "Làm việc". DERIVED_KEYS là ô do hệ thống tự suy, trống nghĩa là không suy ra được. */
const DERIVED_KEYS = new Set(["receiverPosition"]);

function HandoverCard({ config, details, draft }: { config: VoucherFormConfig | undefined; details: Details | undefined; draft: boolean }) {
  if (!config) return null;
  const d = (details ?? {}) as Record<string, unknown>;
  const text = (v: unknown) => (v && typeof v === "object" ? (v as { name?: string }).name : v == null || v === "" ? null : String(v));
  const fields = (config.sections ?? []).flatMap((sec) => sec.fields);
  const missing = fields.filter((f) => f.required && text(d[f.key]) == null);
  const sideKeys = new Set<string>(Object.values(HANDOVER_SIDES).flatMap((rows) => rows.map(([k]) => k)));
  const sideLabels = new Set(fields.filter((f) => sideKeys.has(f.key)).map((f) => f.label));
  const rest = detailFacts(config, details).filter((f) => !sideLabels.has(f.label));
  return (
    <Card className="gap-4 p-5">
      <div className="flex items-center justify-between gap-2">
        <h3 className="text-sm font-semibold">Biên bản giao nhận</h3>
        {draft ? <MissingBeforeSubmit items={missing.map((f) => f.label)} title="Trường bắt buộc còn thiếu trước khi trình" /> : null}
      </div>
      <div className="grid gap-4 sm:grid-cols-2">
        {Object.entries(HANDOVER_SIDES).map(([side, rows]) => (
          <section key={side} className="rounded-md border px-4 py-3">
            <h4 className="text-overline text-muted-foreground mb-2">{side}</h4>
            <dl className="grid gap-x-6 gap-y-2 sm:grid-cols-2">
              {/* Ô người dùng bỏ trống ghi "Không nhập", ô hệ thống không suy ra được ghi "Chưa xác định". */}
              {rows.map(([key, label]) => (
                <div key={key} className="flex min-w-0 items-baseline gap-1.5 text-sm">
                  <dt className="text-muted-foreground shrink-0">{label}:</dt>
                  <dd className="min-w-0 truncate font-medium">
                    {text(d[key]) ?? <span className="text-muted-foreground font-normal">{DERIVED_KEYS.has(key) ? "Chưa xác định" : "Không nhập"}</span>}
                  </dd>
                </div>
              ))}
            </dl>
          </section>
        ))}
      </div>
      {rest.length ? (
        <dl className="grid gap-x-8 gap-y-3 sm:grid-cols-2 lg:grid-cols-4">
          {rest.map((f) => (
            <div key={f.label} className="flex min-w-0 items-baseline gap-1.5 text-sm">
              <dt className="text-muted-foreground shrink-0">{f.label}:</dt>
              <dd className="min-w-0 font-medium whitespace-pre-line">{f.value}</dd>
            </div>
          ))}
        </dl>
      ) : null}
    </Card>
  );
}
