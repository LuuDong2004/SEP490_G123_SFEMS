import type { Details } from "./form-types";

/** Phần chung của mọi loại phiếu: trạng thái, bước duyệt, nhật ký duyệt, tệp đính kèm. */

export type VoucherStatus = "DRAFT" | "PENDING" | "APPROVED" | "COMPLETED" | "REJECTED" | "CANCELLED";

export const VOUCHER_STATUS_LABELS: Record<VoucherStatus, string> = {
  DRAFT: "Nháp",
  PENDING: "Chờ duyệt",
  APPROVED: "Đã duyệt",
  COMPLETED: "Hoàn tất",
  REJECTED: "Bị từ chối",
  CANCELLED: "Đã huỷ",
};

export type ApprovalStep = "SCHOOL" | "MANAGING_BODY";

/** Người duyệt của từng bước, dùng trong câu "Chờ ... duyệt". */
export const APPROVAL_STEP_LABELS: Record<ApprovalStep, string> = {
  SCHOOL: "lãnh đạo trường",
  MANAGING_BODY: "lãnh đạo Sở",
};

/** Các thao tác backend cho phép người đang xem làm trên phiếu (`_actions`). */
export type VoucherAction =
  | "edit"
  | "intake"
  | "submit"
  /** Đi kèm `submit` khi phiếu không qua cấp duyệt nào, khi đó nút ghi "Duyệt" thay cho "Trình". */
  | "submit_direct"
  | "cancel"
  | "delete"
  | "approve"
  | "return"
  | "reject"
  | "complete"
  /** Kiểm kê: ghi kết quả kiểm đếm. */
  | "count";

/** Phần chung mọi phiếu trả về. */
export type VoucherBase = {
  id: number;
  code: string | null;
  school: { id: number; code: string; name: string };
  status: VoucherStatus;
  approvalStep: ApprovalStep | null;
  submittedAt: string | null;
  cancelReason: string | null;
  returnNote: string | null;
  rejectReason: string | null;
  note: string | null;
  createdAt: string;
  updatedAt: string | null;
  completedAt?: string | null;
  _can?: { write?: boolean; delete?: boolean };
  _actions?: VoucherAction[];
  /** Các ô chứng từ riêng của loại phiếu, xem `form-types.ts`. */
  details?: Details;
  /** Tối đa 3 thiết bị đầu của phiếu, chỉ có ở danh sách. */
  lineItems?: { code: string | null; name: string | null }[];
  lineCount?: number;
  /** Các cơ sở có trong phiếu, chỉ có ở danh sách khi trường có nhiều cơ sở. */
  campuses?: { id: number; name: string; primary?: boolean; branch?: boolean }[];
};

/**
 * Người duyệt của phiếu (`GET /voucher_events/approvers`). `pending`: những người duyệt được bước `step`.
 * Đã quyết thì là những người đã duyệt hoặc từ chối ở lần trình gần nhất.
 */
export type VoucherApprovers = {
  step: ApprovalStep | null;
  pending: boolean;
  /** Phiếu nháp: `people` là những người sẽ duyệt bước đầu khi trình. */
  upcoming: boolean;
  people: { step: ApprovalStep | null; name: string }[];
};

export type VoucherEventAction = "SUBMIT" | "APPROVE" | "RETURN" | "REJECT" | "CANCEL" | "COMPLETE";

export const VOUCHER_EVENT_LABELS: Record<VoucherEventAction, string> = {
  SUBMIT: "Trình duyệt",
  APPROVE: "Duyệt",
  RETURN: "Trả lại",
  REJECT: "Từ chối",
  CANCEL: "Huỷ phiếu",
  COMPLETE: "Hoàn tất",
};

export type VoucherEvent = {
  id: number;
  action: VoucherEventAction;
  fromStatus: VoucherStatus | null;
  toStatus: VoucherStatus;
  step: ApprovalStep | null;
  note: string | null;
  actorId: number | null;
  actorName: string | null;
  createdAt: string;
};

export type AttachmentInfo = {
  id: number;
  resource: string;
  recordId: number;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  note: string | null;
  createdById: number | null;
  createdAt: string;
  /** Ảnh đại diện của bản ghi, mỗi bản ghi tối đa một ảnh. */
  cover?: boolean;
  /** Khung cắt vuông của ảnh đại diện: "x,y,zoom". */
  coverCrop?: string | null;
};

/** Câu trạng thái của phiếu, ví dụ "Chờ lãnh đạo trường duyệt". */
export function voucherStatusText(status: VoucherStatus, step: ApprovalStep | null, returned?: boolean): string {
  if (status === "PENDING" && step) return `Chờ ${APPROVAL_STEP_LABELS[step]} duyệt`;
  // Phiếu bị trả lại vẫn ở trạng thái nháp nhưng người lập phải sửa rồi trình lại, nên ghi khác với nháp thường.
  if (status === "DRAFT" && returned) return "Bị trả về";
  return VOUCHER_STATUS_LABELS[status];
}

/** Thiết bị trên một dòng phiếu (`EquipmentSummary` ở backend). */
export type EquipmentRef = {
  id: number;
  code: string;
  name: string;
  room: { id: number; code: string; name: string } | null;
  manager?: { id: number; code: string; name: string } | null;
  status: string;
  condition?: string | null;
  serialNumber?: string | null;
  catalog?: { id: number; code: string; name: string } | null;
  trackingType?: string | null;
  unitName?: string | null;
  /** False thì số lượng của lô phải là số nguyên. */
  unitAllowsFraction?: boolean | null;
  unit?: { id: number; code?: string; name: string } | null;
  quantity?: number | null;
  originalValue?: number | null;
  productionYear?: number | null;
  usageStartYear?: number | null;
  warrantyExpiry?: string | null;
  fundingSource?: string | null;
  originSource?: string | null;
};

/** Một dòng phiếu trỏ tới thiết bị, dùng chung cho mọi loại phiếu. */
export type EquipmentLine = {
  id: number;
  lineNo: number;
  equipment: EquipmentRef;
  quantity?: number | null;
  stockBefore?: number | null;
  note: string | null;
  details?: Details;
};

