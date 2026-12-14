/** Nhãn các giá trị cố định của thiết bị, mã giữ như backend. */

export const PHYSICAL_TYPE_LABELS: Record<string, string> = {
  PHYSICAL: "Thiết bị vật lý",
  DIGITAL: "Thiết bị số / phần mềm",
  LEARNING_SUPPORT: "Hệ thống hỗ trợ học tập",
};

/** Không có tình trạng hỏng vì báo hỏng nằm ngoài phạm vi đồ án. */
export const EQUIPMENT_CONDITION_LABELS: Record<string, string> = {
  TOT: "Tốt",
  TRUNG_BINH: "Trung bình",
  KEM: "Kém",
};

export const ASSET_STATUS_LABELS: Record<string, string> = {
  IN_STOCK: "Trong kho",
  IN_USE: "Đang sử dụng",
  LOST: "Mất",
};

/** Thiết bị đã ra khỏi sổ, không tính vào số thiết bị của trường. Backend dùng cùng luật. */
export const OFF_BOOK_STATUSES = ["LOST"];

export const ASSET_CATEGORY_LABELS: Record<string, string> = {
  FIXED_ASSET: "Tài sản cố định (TSCĐ)",
  DURABLE_TOOL: "Đồ dùng / Dụng cụ lâu bền (CCDC)",
  SUPPLY: "Vật tư",
  CHEMICAL: "Hóa chất / Vật liệu",
};

/**
 * Nguồn kinh phí, khớp với `FundingSource` ở backend. "Chưa xác định nguồn" chỉ do hệ thống ghi,
 * người dùng không chọn được.
 */
export const FUNDING_LABELS: Record<string, string> = {
  STATE_BUDGET: "Ngân sách",
  TUITION: "Học phí",
  REVENUE: "Nguồn thu sự nghiệp",
  DEVELOPMENT_FUND: "Quỹ phát triển sự nghiệp",
  SPONSORSHIP: "Tài trợ",
  OTHER: "Nguồn khác",
  UNDETERMINED: "Chưa xác định nguồn",
};

/** Các nguồn kinh phí người dùng chọn được, theo thứ tự hiển thị. */
export const FUNDING_OPTIONS = ["STATE_BUDGET", "TUITION", "REVENUE", "DEVELOPMENT_FUND", "SPONSORSHIP", "OTHER"];

/** Khoá hệ thống của hình thức mua sắm "Khác". So theo khoá này vì mã hiển thị là HTM… */
export const OTHER_ACQUISITION_KEY = "KHAC";

/**
 * Luật của một nguồn hình thành (`GET /origin_sources/rules`): nguồn kinh phí được chọn, khi nào bắt buộc,
 * có phải ghi rõ không, có hình thức mua sắm không. Luật nằm ở backend (`OriginRule`), giao diện chỉ đọc.
 */
export type OriginRule = {
  /** Mã của dòng `origin_sources` áp dụng luật này. */
  code: string;
  name: string;
  fundingSources: string[];
  fundingRequired: "ALWAYS" | "WHEN_COST" | "NEVER";
  noteRequired: boolean;
  acquisitionMethod: boolean;
  /** Các hình thức mua sắm không dùng được với nguồn này. */
  excludedAcquisitionMethods?: string[];
};

/** Nguồn kinh phí có dùng được với nguồn hình thành này không. Cùng luật với `OriginRule.allows` ở backend. */
export function fundingAllowed(rule: OriginRule | undefined, funding: unknown) {
  if (!rule || funding == null || funding === "") return true;
  return rule.fundingSources.includes(String(funding)) || (funding === "UNDETERMINED" && rule.fundingRequired !== "ALWAYS");
}

/** Dòng có đơn giá này có phải khai nguồn kinh phí không. Cùng luật với `OriginRule.requiresFunding`. */
export function fundingRequired(rule: OriginRule | undefined, unitPrice: unknown) {
  if (!rule) return true;
  if (rule.fundingRequired === "ALWAYS") return true;
  return rule.fundingRequired === "WHEN_COST" && Number(unitPrice ?? 0) > 0;
}

/** Một dòng lịch sử thiết bị (`GET /equipment/{id}/history`). */
export type EquipmentHistoryRow = {
  id: number;
  action: string;
  field: string | null;
  fromValue: string | null;
  toValue: string | null;
  voucherResource: string | null;
  voucherId: number | null;
  voucherCode: string | null;
  note: string | null;
  actorName: string | null;
  createdAt: string;
};

export const EQUIPMENT_HISTORY_ACTION_LABELS: Record<string, string> = {
  GHI_TANG: "Ghi tăng",
  CAP_NHAT: "Cập nhật hồ sơ",
  KIEM_KE: "Kiểm kê",
};

export const EQUIPMENT_HISTORY_FIELD_LABELS: Record<string, string> = {
  room: "Phòng",
  manager: "Người quản lý",
  status: "Trạng thái",
  condition: "Tình trạng",
  school: "Trường",
  code: "Mã thiết bị",
  serialNumber: "Số serial",
  model: "Model",
  manufacturer: "Hãng sản xuất",
  productionYear: "Năm sản xuất",
  warrantyExpiry: "Hạn bảo hành",
  assetCategory: "Phân loại kế toán",
  note: "Ghi chú",
  remainingValue: "Giá trị còn lại",
  quantity: "Số lượng",
};

/** Đường dẫn màn phiếu theo tên resource, để mở phiếu gốc từ lịch sử và thông báo. */
export const VOUCHER_ROUTES: Record<string, string> = {
  equipment_intakes: "/equipment-intakes",
  inventory_sessions: "/inventory-sessions",
  purchase_proposals: "/purchase-proposals",
};
