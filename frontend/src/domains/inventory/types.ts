import type { Details } from "@/domains/voucher/form-types";
import type { EquipmentRef, VoucherBase } from "@/domains/voucher/types";

type Ref = { id: number; code: string | null; name: string };

/** Đợt kiểm kê do Sở phát động. */
export type InventoryCampaign = {
  id: number;
  managingBody: Ref;
  /** Năm học của đợt. Đợt cũ có thể trống. */
  schoolYear: Ref | null;
  title: string;
  /** Số công văn phát động, không bắt buộc. */
  documentNo: string | null;
  cutoffDate: string;
  deadline: string;
  note: string | null;
  overdue: boolean;
  createdAt: string;
  /** Trạng thái duyệt đợt: nháp, chờ lãnh đạo Sở duyệt, đã duyệt (phát động tới trường). */
  status: CampaignApproval;
  /** Lý do trả lại hoặc ý kiến khi duyệt. */
  approvalNote: string | null;
  submittedAt: string | null;
  approvedAt: string | null;
  _can?: { write?: boolean; delete?: boolean; submit?: boolean; approve?: boolean };
};

export type CampaignApproval = "DRAFT" | "PENDING" | "APPROVED";

export const CAMPAIGN_APPROVAL_LABELS: Record<CampaignApproval, string> = {
  DRAFT: "Nháp",
  PENDING: "Chờ duyệt",
  APPROVED: "Đã duyệt",
};

export type CampaignProgressRow = {
  schoolId: number;
  schoolCode: string;
  schoolName: string;
  sessionId: number | null;
  sessionCode: string | null;
  status: string | null;
  /** Người xem có mở được biên bản không. Sở không đọc được biên bản trường chưa duyệt. */
  canOpen: boolean;
  /** Số hạng mục cơ sở vật chất đã kiểm và tổng số của biên bản. */
  facilityChecked?: number;
  facilityTotal?: number;
};

export type CampaignProgress = {
  total: number;
  notStarted: number;
  drafting: number;
  pending: number;
  completed: number;
  /** Trường có phiếu bị từ chối và chưa lập phiếu khác. */
  rejected: number;
  schools: CampaignProgressRow[];
};

/** Tình trạng của đợt, tính theo ngày. Hết ngày kết thúc thì đợt tự kết thúc. */
export type CampaignState = "upcoming" | "active" | "ended";

export const CAMPAIGN_STATE_LABELS: Record<CampaignState, string> = {
  upcoming: "Chưa hiệu lực",
  active: "Đang diễn ra",
  ended: "Đã kết thúc",
};

/** `today` dạng "yyyy-MM-dd" nên so sánh chuỗi được. */
export function campaignStateOf(c: { cutoffDate: string; deadline: string }, today: string): CampaignState {
  return today < c.cutoffDate ? "upcoming" : today > c.deadline ? "ended" : "active";
}

/**
 * Tiến độ của một trường trong đợt, suy từ phiếu kiểm kê của trường.
 * Cùng cách chia với `InventoryCampaignService.progress` ở backend.
 */
export type CampaignStage = "done" | "pending" | "drafting" | "rejected" | "none";

export const CAMPAIGN_STAGE_LABELS: Record<CampaignStage, string> = {
  done: "Đã duyệt",
  pending: "Chờ duyệt",
  drafting: "Đang kiểm",
  rejected: "Bị từ chối",
  none: "Chưa bắt đầu",
};

export const campaignStageOf = (status?: string | null): CampaignStage =>
  !status ? "none"
    : status === "APPROVED" || status === "COMPLETED" ? "done"
      : status === "PENDING" ? "pending"
        : status === "REJECTED" ? "rejected"
          : "drafting";

/** Loại chênh lệch, khớp với `InventoryLine.Discrepancy` ở backend. */
export type Discrepancy = "MISSING" | "WRONG_ROOM" | "CONDITION" | "SHORTAGE";

export const DISCREPANCY_LABELS: Record<Discrepancy, string> = {
  MISSING: "Thiếu",
  WRONG_ROOM: "Sai vị trí",
  CONDITION: "Sai tình trạng",
  SHORTAGE: "Thiếu số lượng",
};

/**
 * Duyệt biên bản thì làm gì với từng loại chênh lệch. Thiếu số lượng (hoá chất, vật tư theo lô)
 * chỉ ghi trong biên bản nên không có ở đây.
 */
export const DISCREPANCY_OUTCOMES: Record<Exclude<Discrepancy, "SHORTAGE"> | "SURPLUS", string> = {
  MISSING: "ghi trạng thái Mất vào hồ sơ thiết bị",
  WRONG_ROOM: "chuyển thiết bị về phòng thực tế thấy (về kho thì Trong kho, về phòng khác thì Đang sử dụng)",
  CONDITION: "ghi tình trạng thực tế vào hồ sơ thiết bị",
  SURPLUS: "lập phiếu ghi tăng nháp (nguồn Kiểm kê thừa)",
};

export type InventoryLine = {
  details?: Details;
  id: number;
  lineNo: number;
  /** Trống khi hồ sơ thiết bị đã bị xoá sau khi duyệt, khi đó đọc `equipmentCode` và `equipmentName`. */
  equipment: EquipmentRef | null;
  /** Mã và tên thiết bị, lấy từ hồ sơ hoặc từ bản chụp lúc lập phiếu. Luôn có. */
  equipmentCode: string;
  equipmentName: string;
  expectedRoom: Ref | null;
  expectedCondition: string | null;
  found: boolean | null;
  foundRoom: Ref | null;
  foundCondition: string | null;
  discrepancies: Discrepancy[];
  /** Hoá chất, vật tư theo lô: số trên sổ lúc lập phiếu và số đếm được. */
  expectedQuantity?: number | null;
  countedQuantity?: number | null;
  note: string | null;
};

export type InventorySurplus = {
  id: number;
  lineNo: number;
  catalog: Ref;
  name: string;
  quantity: number;
  room: Ref | null;
  note: string | null;
};

export type InventorySession = VoucherBase & {
  campaign: Ref | null;
  title: string;
  inventoryDate: string;
  room: Ref | null;
  council: string | null;
  conclusion: string | null;
  /** Họ tên người kết luận. */
  concludedBy: string | null;
  summary: {
    total: number;
    checked: number;
    matched: number;
    missing: number;
    wrongRoom: number;
    wrongCondition: number;
    surplus: number;
  };
  lines: InventoryLine[];
  surplus: InventorySurplus[];
  lineCount: number;
};

/** Số chênh lệch của một nhóm (phòng, môn học hoặc trường), khớp với `InventoryDiscrepancies.Row` ở backend. */
export type DiscrepancyCounts = {
  id: number | null;
  name: string | null;
  /** Phòng loại kho, hoặc thiết bị chưa xếp phòng. Chỉ dùng khi nhóm theo phòng. */
  storeroom: boolean;
  total: number;
  checked: number;
  matched: number;
  missing: number;
  wrongRoom: number;
  wrongCondition: number;
};

/** `GET /inventory_sessions/{id}/breakdown`. */
export type SessionBreakdown = { rooms: DiscrepancyCounts[]; subjects: DiscrepancyCounts[] };

/** `GET /inventory_campaigns/{id}/discrepancies`. Phần số trống khi người xem chưa mở được biên bản. */
export type CampaignDiscrepancyRow = {
  schoolId: number;
  schoolCode: string;
  schoolName: string;
  sessionId: number | null;
  sessionCode: string | null;
  status: string | null;
  counts: DiscrepancyCounts | null;
  surplus: number;
};

/** Tiêu đề các cột số của bảng chênh lệch. */
export const COUNT_HEADS = ["Theo hệ thống", "Đã kiểm", "Khớp", "Thiếu", "Sai vị trí", "Sai tình trạng"];

/** Cộng các nhóm thành một hàng tổng. */
export function sumCounts(rows: DiscrepancyCounts[]): DiscrepancyCounts {
  const total: DiscrepancyCounts = { id: null, name: "Cộng", storeroom: false, total: 0, checked: 0, matched: 0, missing: 0, wrongRoom: 0, wrongCondition: 0 };
  for (const r of rows) {
    total.total += r.total;
    total.checked += r.checked;
    total.matched += r.matched;
    total.missing += r.missing;
    total.wrongRoom += r.wrongRoom;
    total.wrongCondition += r.wrongCondition;
  }
  return total;
}

/** Khối nhà hoặc phòng trong biên bản kiểm kê, kết cấu và hiện trạng trên sổ so với thực tế. */
export type InventoryFacilityLine = {
  id: number;
  roomId: number | null;
  buildingId: number | null;
  code: string;
  name: string;
  typeName: string;
  typeKind: string | null;
  buildingName: string | null;
  structureBefore: string | null;
  conditionBefore: string | null;
  structureFound: string | null;
  conditionFound: string | null;
  checked: boolean;
  note: string | null;
  appliedAt: string | null;
};

/**
 * `GET /inventory_sessions/{id}/facility-lines`. `editable`: phiếu còn nháp.
 * `applicable`: phiếu đã duyệt và còn dòng khác sổ chưa áp dụng.
 */
export type InventoryFacilityLines = {
  lines: InventoryFacilityLine[];
  total: number;
  checked: number;
  changed: number;
  applied: number;
  editable: boolean;
  applicable: boolean;
};
