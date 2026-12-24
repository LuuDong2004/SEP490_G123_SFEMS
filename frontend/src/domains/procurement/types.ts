import type { Details } from "@/domains/voucher/form-types";
import type { ApprovalStep, VoucherBase, VoucherStatus } from "@/domains/voucher/types";

/**
 * Thiết bị đang được xin ở một đề xuất khác còn hiệu lực của trường (`GET /purchase_proposals/overlaps`):
 * nháp, chờ duyệt, đã duyệt, hoặc đã vào kế hoạch mà chưa ghi tăng. Bản nháp chưa trình thì `code` trống.
 */
export type ProposalOverlap = {
  catalogId: number;
  proposalId: number;
  code: string | null;
  status: VoucherStatus;
  approvalStep: ApprovalStep | null;
  returned: boolean;
  quantity: number;
  unitName: string | null;
};

type Ref = { id: number; code?: string; name: string };

/** Đề xuất mua sắm: cán bộ lập, lãnh đạo trường duyệt, lãnh đạo Sở duyệt, rồi đưa vào kế hoạch của Sở. */
export type PurchaseLineKind = "NEW" | "REPLACE";

export const PURCHASE_LINE_KIND_LABELS: Record<PurchaseLineKind, string> = {
  NEW: "Mua mới",
  REPLACE: "Thay thế",
};

export type PurchaseLine = {
  details?: Details;
  id: number;
  lineNo: number;
  kind: PurchaseLineKind;
  catalog: Ref;
  trackingType: string;
  name: string;
  unitName: string | null;
  quantity: number;
  unitPrice: number | null;
  amount: number | null;
  currentQuantity: number | null;
  requiredQuantity: number | null;
  note: string | null;
};

export type PurchaseProposal = VoucherBase & {
  proposalDate: string;
  budgetYear: number | null;
  reason: string | null;
  plan: { id: number; code: string | null; title: string; status: ProcurementPlanStatus } | null;
  intakeId: number | null;
  totalAmount: number;
  totalQuantity: number;
  lines: PurchaseLine[];
  lineCount: number;
};

/** Kế hoạch mua sắm của Sở. */
export type ProcurementPlanStatus = "DRAFT" | "PENDING" | "APPROVED" | "CANCELLED";

export const PLAN_STATUS_LABELS: Record<ProcurementPlanStatus, string> = {
  DRAFT: "Nháp",
  PENDING: "Chờ duyệt",
  APPROVED: "Đã duyệt",
  CANCELLED: "Đã huỷ",
};

export type ProposalRow = {
  id: number;
  code: string | null;
  school: Ref;
  status: string;
  budgetYear: number | null;
  reason: string | null;
  lineCount: number;
  totalQuantity: number;
  totalAmount: number;
};

export type CatalogTotal = {
  catalogId: number;
  catalogCode: string;
  catalogName: string;
  unitName: string | null;
  quantity: number;
  amount: number;
  schools: number;
};

/** Một dòng đề xuất trong kế hoạch: số trường đề nghị và số đưa vào kế hoạch (0 là bỏ dòng). */
export type PlanLine = {
  lineId: number;
  proposalId: number;
  proposalCode: string | null;
  school: Ref;
  lineNo: number;
  catalog: { id: number; code: string; name: string };
  name: string;
  unitName: string | null;
  requestedQuantity: number;
  plannedQuantity: number;
  /** Đơn giá Sở đặt trên kế hoạch. Chưa đặt thì lấy giá trường ghi. */
  unitPrice: number | null;
  /** Đơn giá trường ghi trên đề xuất, có thể trống. */
  proposedUnitPrice: number | null;
  amount: number;
};

/** Đề xuất chờ đưa vào kế hoạch, kèm các dòng thiết bị. */
export type PlanCandidate = { proposal: ProposalRow; lines: PlanLine[] };

export type ProcurementPlan = {
  id: number;
  /** KHMS-<năm ngân sách>-<số>, hệ thống cấp lúc lập. */
  code: string;
  managingBody: Ref;
  title: string;
  budgetYear: number;
  /** Năm học của kế hoạch. Năm ngân sách là năm kết thúc của năm học này. */
  schoolYear: { id: number; code?: string; name: string } | null;
  planDate: string;
  status: ProcurementPlanStatus;
  note: string | null;
  approvedAt: string | null;
  approvalNote: string | null;
  createdAt: string;
  updatedAt: string | null;
  createdBy: { id: number; code: string; name: string } | null;
  proposals: ProposalRow[] | null;
  lines: PlanLine[] | null;
  totals: CatalogTotal[] | null;
  totalAmount: number | null;
  proposalCount: number | null;
  details?: Details;
  _can?: { write?: boolean; delete?: boolean };
  _actions?: string[];
};

export type ProcurementSummary = {
  year: number | null;
  bodies: {
    bodyId: number | null;
    bodyName: string;
    schools: number;
    proposals: number;
    pending: number;
    approved: number;
    planned: number;
    amount: number;
    approvedAmount: number;
  }[];
  /** Số đề xuất theo tình trạng và dự toán của từng trường. */
  schools: {
    schoolId: number;
    schoolName: string;
    proposals: number;
    pending: number;
    approved: number;
    planned: number;
    amount: number;
  }[];
  catalogs: CatalogTotal[];
  amount: number;
  approvedAmount: number;
};

/** Mức đáp ứng của một thiết bị trong Danh mục thiết bị tối thiểu, ở một trường. */
export type NormRow = {
  normId: number;
  normCode: string;
  normName: string;
  catalogId: number | null;
  catalogCode: string | null;
  subjectId: number | null;
  subjectName: string | null;
  typeId: number | null;
  typeName: string | null;
  basis: string;
  /** Trống khi phụ lục không ghi số, khi đó không tính vào thống kê. */
  minQuantity: number | null;
  basisSize: number | null;
  quantityText: string | null;
  gradeLevels: string | null;
  /** Dòng tự chọn, không tính đủ hay thiếu. */
  optional: boolean;
  required: number | null;
  current: number;
  proposed: number;
  shortage: number | null;
  /** Phần có nhiều hơn số cần có. */
  surplus: number | null;
  warning: string | null;
  /** Số theo chuẩn của Bộ. `required` và `current` ở trên là số sau điều chỉnh đã duyệt. */
  baseRequired: number | null;
  baseCurrent: number;
  /** Sở có cho điều chỉnh thiết bị này ở cấp học của trường không. */
  adjustable: boolean;
  /** Điều chỉnh đã duyệt và đang có hiệu lực. */
  adjustment: NormAdjustment | null;
};

/** Điều chỉnh chuẩn đã duyệt của một thiết bị ở một trường. */
export type NormAdjustment = {
  lineId: number;
  method: "QUANTITY" | "SUBSTITUTE" | "CUSTOM";
  quantity: number | null;
  substituteId: number | null;
  substituteCode: string | null;
  substituteName: string | null;
  ratio: number | null;
  /** Số thiết bị thay thế đang có, trước khi quy đổi. */
  substituteCount: number;
  reason: string;
  approvedAt: string | null;
};

export type SchoolAdequacy = {
  schoolId: number;
  schoolCode: string;
  schoolName: string;
  level: string | null;
  levelCode: string | null;
  district: string | null;
  classCount: number | null;
  studentCount: number | null;
  /** Số loại thiết bị của danh mục tối thiểu được tính đủ hay thiếu. */
  norms: number;
  met: number;
  unknown: number;
  /** `...Items` đếm số loại thiết bị, `...Total` là tổng số lượng thiếu hoặc thừa. */
  shortItems: number;
  shortageTotal: number;
  surplusItems: number;
  surplusTotal: number;
  hasEquipment: boolean;
  inputs: StandardInputs;
  rows: NormRow[];
  /** Số thiết bị đạt theo chuẩn của Bộ, và số thiết bị đang có điều chỉnh. */
  baseMet: number;
  adjusted: number;
};

/** Số lớp, học sinh, giáo viên của trường dùng để tính chuẩn. */
export type StandardInputs = {
  classesDeclared: boolean;
  grades: { grade: number; classes: number; students: number; missingStudents: number }[];
  teachers: number;
  /** Theo từng môn: số giáo viên, số phòng bộ môn, số thiết bị tính theo giáo viên và theo phòng. */
  subjects: { subjectId: number; subjectName: string; teachers: number; rooms: number; perTeacher: number; perRoom: number }[];
};

export type SchoolStandardRow = {
  schoolId: number;
  schoolCode: string;
  schoolName: string;
  level: string | null;
  levelCode: string | null;
  district: string | null;
  norms: number;
  met: number;
  unknown: number;
  shortItems: number;
  shortageTotal: number;
  surplusItems: number;
  surplusTotal: number;
  hasEquipment: boolean;
  percent: number;
};

export type AdequacySummary = {
  schools: number;
  withData: number;
  fullyMet: number;
  withShortage: number;
  missingSize: number;
  percent: number;
  shortageTotal: number;
  surplusTotal: number;
  subjects: { subjectName: string; shortage: number; surplus: number; schools: number }[];
  rows: SchoolStandardRow[];
};
