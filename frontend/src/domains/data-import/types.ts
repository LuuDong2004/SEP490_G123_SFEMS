/** Nhập dữ liệu đầu vào qua vùng chờ (`/api/data_imports`). */

export type ImportSheetKey = "campus" | "staff" | "building" | "room" | "class" | "student" | "equipment"
  | "equipment_outside" | "schools" | "wards";

/**
 * Loại dữ liệu của một lô: dữ liệu đầu vào của một trường (nhiều trang) hoặc một danh mục dùng chung (một
 * trang).
 */
export type ImportKind = "school_data" | "schools" | "wards";

/** Kết quả kiểm tra cả lô danh mục: số thêm, sửa, ngừng và lỗi. */
export type ImportPreview = {
  created: number;
  updated: number;
  unchanged: number;
  outOfScope: number;
  deactivated: number;
  deactivateMissing: boolean;
  batchErrors: string[];
  deactivate: { code: string; name: string }[];
  kept: { code: string; name: string; note?: string }[];
};

export type ImportColumn = { key: string; label: string; required: boolean; hint: string };

export type ImportSheetInfo = {
  key: ImportSheetKey;
  title: string;
  columns: ImportColumn[];
};

export type ImportSheetCount = {
  sheet: ImportSheetKey;
  title: string;
  total: number;
  ok: number;
  warning: number;
  error: number;
  exists: number;
  skipped: number;
};

export type ImportBatchStatus = "DRAFT" | "COMMITTED";

export type ImportBatch = {
  id: number;
  kind: ImportKind;
  /** Tên hiển thị của loại dữ liệu, ví dụ "Dữ liệu đầu vào của trường". */
  kindTitle: string;
  /** Trường của lô. Lô danh mục thì là null. */
  school: { id: number; name: string } | null;
  fileName: string;
  status: ImportBatchStatus;
  createdAt: string;
  createdBy: string | null;
  /** Vai trò của người tải tệp lên. */
  createdByRole: string | null;
  committedAt: string | null;
  committedBy: string | null;
  sheets: ImportSheetCount[];
  errors: number;
  /** Số bản ghi đã tạo khi ghi, theo tên bảng. */
  created: Record<string, number>;
  /** Kết quả kiểm tra cả lô, chỉ có ở lô danh mục. */
  preview: ImportPreview | null;
};

/**
 * OK: hợp lệ. WARNING: có lưu ý, vẫn ghi được. ERROR: chặn ghi. EXISTS: đã có, không tạo lại.
 * SKIPPED: người nhập bỏ qua.
 */
export type ImportRowStatus = "OK" | "WARNING" | "ERROR" | "EXISTS" | "SKIPPED";

export type ImportMessage = { level: "error" | "warning"; field: string; text: string };

export type ImportRow = {
  id: number;
  rowNo: number;
  data: Record<string, string>;
  skipped: boolean;
  status: ImportRowStatus;
  messages: ImportMessage[];
  /** Giá trị hệ thống đã hiểu được từ dòng, ví dụ thiết bị trong danh mục đã ghép, ngày suy ra. */
  resolved: Record<string, string | number | null>;
  /** Cách sửa của lần sửa gần nhất. Chưa ai sửa thì trống. */
  editSource: ImportEditSource | null;
  /** Cách sửa gần nhất của từng ô, dùng để tô màu ô trên lưới. */
  editedCells: Record<string, ImportEditSource>;
};

/** Cách sửa một ô: sửa tay hoặc Sửa nhanh theo luật. */
export type ImportEditSource = "manual" | "rule";

/** Một lần sửa ô, hiện ở tab Lịch sử của lô. `field` là `_skip` nghĩa là bỏ hoặc dùng lại dòng. */
export type ImportEdit = {
  id: number;
  sheet: string;
  rowNo: number;
  rowId: number | null;
  field: string;
  oldValue: string | null;
  newValue: string | null;
  source: ImportEditSource;
  editedAt: string;
  editedBy: string | null;
};

/** Một gợi ý Sửa nhanh cho một ô. Người dùng nhận thì gửi PATCH như sửa tay. */
export type ImportFixSuggestion = {
  rowId: number;
  field: string;
  from: string;
  to: string;
  reason: string;
  /** Tên ô và số dòng, dùng khi gợi ý sửa dòng ở trang khác. */
  fieldLabel?: string | null;
  rowNo?: number | null;
  /** Gợi ý chưa chắc chắn nên không tích sẵn. */
  review?: boolean;
  /** Các giá trị ô này nhận, có thì hiện ô chọn thay cho ô gõ. */
  options?: string[];
};

export const IMPORT_ROW_STATUS: Record<ImportRowStatus, string> = {
  OK: "Hợp lệ",
  WARNING: "Có lưu ý",
  ERROR: "Lỗi",
  EXISTS: "Đã có trên hệ thống",
  SKIPPED: "Bỏ qua",
};

export const IMPORT_BATCH_STATUS: Record<ImportBatchStatus, string> = {
  DRAFT: "Đang chờ ghi",
  COMMITTED: "Đã ghi vào hệ thống",
};

/** Số giờ được hoàn tác sau khi ghi, phải khớp với `OnboardingService.UNDO_HOURS`. */
export const UNDO_HOURS = 24;

/** Cách hệ thống ghép một dòng thiết bị với danh mục. */
export const CATALOG_MATCH: Record<string, string> = {
  code: "theo mã",
  alias: "theo mã phần mềm cũ đã biết",
  name: "theo tên",
  own: "thiết bị riêng của trường",
  formula: "theo công thức hoá học",
  "other-level": "danh mục cấp học khác",
  new: "ngoài danh mục — sẽ tạo mới",
};

/** Nhãn của các bảng đã tạo khi ghi. */
export const CREATED_LABELS: Record<string, string> = {
  schools: "trường mới",
  wards: "phường/xã mới",
  campuses: "cơ sở",
  staff: "cán bộ",
  subject_teams: "tổ bộ môn",
  buildings: "khối nhà",
  rooms: "phòng",
  school_classes: "lớp",
  students: "học sinh",
  equipment_catalogs: "thiết bị ngoài danh mục",
  equipment: "thiết bị",
};
