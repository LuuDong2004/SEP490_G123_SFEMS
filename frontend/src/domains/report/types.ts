/** Trang chủ và báo cáo (`/api/reports`). */

export type DashboardLevel = "CITY" | "BODY" | "SCHOOL" | "NONE";

export type Dashboard = {
  level: DashboardLevel;
  scope: string;
  kpis: {
    schools: number;
    equipment: number;
    originalValue: number;
    inUse: number;
    missing: number;
    pendingVouchers: number;
    /** Chỉ tính trên các trường đã nhập thiết bị (`adequacySchools`). */
    adequacyPercent: number;
    adequacySchools: number;
    /**
     * Phần trăm trường đạt chuẩn cơ sở vật chất tối thiểu, tính trên số trường đã khai phòng
     * (`facilitySchools`).
     */
    facilityPercent: number;
    facilitySchools: number;
  };
  statuses: { key: string; label: string; count: number }[];
  pending: { key: string; label: string; count: number }[];
  months: { month: string; intake: number }[];
  /**
   * 10 trường đầu cần đôn đốc: chưa nhập thiết bị, chưa khai phòng hoặc chưa có biên bản của đợt kiểm kê
   * đang mở.
   */
  attention: { id: number; name: string; equipment: number; rooms: number; inventoryDue: boolean;
    /** Đã khai thiết bị nhưng chưa đáp ứng danh mục tối thiểu. */
    equipmentShort: boolean;
    /** Đã khai phòng nhưng chưa đạt chuẩn cơ sở vật chất tối thiểu. */
    facilityShort: boolean }[];
  attentionTotal: number;
  /**
   * Đang xem năm học hiện tại. Khi đó biểu đồ ghi tăng lấy 12 tháng gần nhất, không thì lấy 12 tháng của năm
   * học.
   */
  yearCurrent: boolean;
  /** Kỳ của khối tình trạng xử lý phiếu: month, quarter, year, all. */
  period: string;
  /** Số phiếu lập trong kỳ theo trạng thái. */
  vouchers: { key: string; label: string; count: number }[];
  days: number;
  /** Số phiếu lập và số phiếu hoàn tất theo ngày. */
  daily: { date: string; created: number; completed: number }[];
  /** Tình trạng kỹ thuật của thiết bị còn trên sổ. */
  conditions: { key: string; label: string; count: number }[];
  /** Số phiếu chờ duyệt theo cấp đang phải duyệt. */
  waitingAt: { key: string; label: string; count: number }[];
};

/** Tham số lọc sẵn "Chờ duyệt" trên danh sách phiếu, theo dạng `syncWithLocation` của Refine. */
export const PENDING_FILTER = "filters[0][field]=status&filters[0][operator]=eq&filters[0][value]=PENDING";

/** Các nhóm của biểu đồ cơ cấu thiết bị. */
export const ASSET_STATUS_GROUPS: { key: string; label: string; statuses: string[] }[] = [
  { key: "use", label: "Đang sử dụng", statuses: ["IN_USE"] },
  { key: "stock", label: "Trong kho", statuses: ["IN_STOCK"] },
];

export type ReportDefinition = {
  name: string;
  title: string;
  description: string;
  /** Báo cáo theo kỳ, nhận tham số `from`, `to`. */
  period: boolean;
  /** Báo cáo theo năm ngân sách, nhận tham số `year`. */
  year: boolean;
  /** Xem được số liệu cuối năm học đã qua, nhận tham số `yearId`. */
  byYear: boolean;
  /** Các cách tổng hợp (tham số `group`), phần tử đầu là mặc định. Rỗng là không có lựa chọn. */
  groups: { key: string; label: string }[];
  /** Ô chọn riêng của báo cáo (tham số `choice`), ví dụ trạng thái ở danh sách thiết bị. Rỗng là không có. */
  choices: { key: string; label: string }[];
  /** Các bộ lọc theo thiết bị mà báo cáo nhận. `type` gửi qua tham số `typeId`. Rỗng là không lọc được. */
  filters: ReportAssetFilter[];
};

export type ReportAssetFilter = {
  key: "type" | "status" | "condition";
  label: string;
  options: { key: string; label: string }[];
};

export type ReportColumnType = "text" | "number" | "money" | "date";

export type Report = {
  name: string;
  title: string;
  subtitle: string;
  columns: { key: string; label: string; type: ReportColumnType }[];
  rows: Record<string, string | number | null>[];
  /** Giá trị dòng "Tổng" của các cột không cộng được. Cột không có ở đây thì cộng các dòng. */
  totals?: Record<string, number>;
};

/**
 * Các báo cáo trên menu, đường dẫn `/reports/<name>`, resource `report_<name>`, dùng chung quyền `reports:read`.
 * `name` phải khớp tên báo cáo của `/api/reports`.
 */
export const REPORT_MENU: { name: string; resource: string; label: string; title: string }[] = [
  { name: "equipment-by-school", resource: "report_equipment_by_school", label: "Tổng hợp thiết bị", title: "Tổng hợp thiết bị" },
  { name: "equipment-by-catalog", resource: "report_equipment_by_catalog", label: "Thiết bị theo danh mục", title: "Tổng hợp thiết bị theo danh mục" },
  { name: "equipment-by-status", resource: "report_equipment_by_status", label: "Theo trạng thái sử dụng", title: "Thiết bị theo trạng thái sử dụng" },
  { name: "equipment-by-condition", resource: "report_equipment_by_condition", label: "Theo tình trạng kỹ thuật", title: "Thiết bị theo tình trạng kỹ thuật" },
  { name: "facilities", resource: "report_facilities", label: "Cơ sở vật chất", title: "Tổng hợp cơ sở vật chất" },
  { name: "csvc-statistics", resource: "report_csvc_statistics", label: "Biểu số liệu CSVC", title: "Biểu số liệu cơ sở vật chất" },
  { name: "equipment-ledger", resource: "report_equipment_ledger", label: "Bảng theo dõi thiết bị", title: "Bảng theo dõi thiết bị" },
  { name: "facility-standard", resource: "report_facility_standard", label: "Mức độ chuẩn CSVC", title: "Đánh giá mức độ chuẩn CSVC" },
  { name: "room-standard", resource: "report_room_standard", label: "Chuẩn phòng bộ môn", title: "Đánh giá chuẩn phòng bộ môn" },
  { name: "idle-equipment", resource: "report_idle_equipment", label: "Nằm kho kéo dài", title: "Thiết bị nằm kho kéo dài" },
  { name: "inventory", resource: "report_inventory", label: "Kết quả kiểm kê", title: "Kết quả kiểm kê" },
  { name: "movements", resource: "report_movements", label: "Tăng, giảm thiết bị", title: "Tăng, giảm thiết bị" },
  { name: "purchase", resource: "report_purchase", label: "Nhu cầu và kế hoạch mua sắm", title: "Nhu cầu và kế hoạch mua sắm" },
  { name: "adequacy", resource: "report_adequacy", label: "Đáp ứng danh mục tối thiểu", title: "Mức đáp ứng danh mục thiết bị tối thiểu" },
  { name: "data-quality", resource: "report_data_quality", label: "Chất lượng dữ liệu", title: "Chất lượng dữ liệu theo trường" },
  { name: "data-anomalies", resource: "report_data_anomalies", label: "Dữ liệu bất thường", title: "Thiết bị có dữ liệu bất thường" },
  { name: "last-update", resource: "report_last_update", label: "Thời điểm cập nhật", title: "Thời điểm cập nhật dữ liệu của đơn vị" },
  { name: "stale-schools", resource: "report_stale_schools", label: "Đơn vị chưa cập nhật", title: "Đơn vị chưa cập nhật dữ liệu" },
  { name: "vouchers", resource: "report_vouchers", label: "Tình hình xử lý chứng từ", title: "Tình hình xử lý chứng từ" },
];
