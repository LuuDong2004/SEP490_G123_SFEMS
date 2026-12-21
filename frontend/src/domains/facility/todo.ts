
/**
 * Mức của một mục "Cần hoàn thiện" (`GET /api/facility_todo/{schoolId}`).
 * ERROR: thiếu dữ liệu làm sai số liệu. WARNING: số đáng ngờ, vẫn lưu được.
 */
export type FacilityTodoSeverity = "ERROR" | "WARNING";

/** Nơi sửa: danh sách lớp, hạng mục, khối nhà, diện tích đất. */
export type FacilityTodoActionKind = "classes" | "rooms" | "buildings" | "landArea";

export type FacilityTodoItem = {
  key: string;
  severity: FacilityTodoSeverity;
  count: number;
  title: string;
  impact: string;
  action: { kind: FacilityTodoActionKind; filter?: string | null };
};

/** Mục đang dùng để lọc danh sách hạng mục: `key` gửi lên qua `todo=<key>`, `title` hiện trên nhãn lọc. */
export type FacilityTodoFilter = { key: string; title: string };

/** Chữ trên nút của từng loại. */
export const FACILITY_TODO_ACTION_LABELS: Record<FacilityTodoActionKind, string> = {
  classes: "Nhập lớp",
  rooms: "Xem",
  buildings: "Xem",
  landArea: "Khai",
};
