import { ENUM_CATALOG_RESOURCES } from "@/domains/enum-catalog/types";

/**
 * Quyết định giao diện hiện gì theo các quyền tải về lúc đăng nhập (lưu ở `session.ts`), không gọi API cho
 * từng nút. Chỉ để ẩn hiện, backend vẫn kiểm lại từng endpoint bằng `@PreAuthorize`. Mã quyền quyết định có
 * vào được resource không, cờ `_can` trên từng dòng quyết định dòng đó có sửa, xoá được không.
 */

/** Phần hành động ở cuối một mã quyền. */
export type PermissionAction = "read" | "write" | "delete" | "approve" | "export" | "configure" | "assign_leadership";

/**
 * Hành động của Refine và hành động trong mã quyền tương ứng. `clone` cần `write` vì kết quả là tạo bản ghi
 * mới. `approve` và `export` là hành động riêng của hệ thống, gọi qua `useCan({ action: "approve" })` hoặc
 * `permissionFor(resource, "export")`. `export` tách khỏi `read` vì xem trên màn và tải cả danh sách về là
 * hai quyền khác nhau.
 */
export const ACTION_TO_PERMISSION: Record<string, PermissionAction> = {
  list: "read",
  show: "read",
  create: "write",
  edit: "write",
  clone: "write",
  delete: "delete",
  approve: "approve",
  export: "export",
  /** Khai cấu hình của một nghiệp vụ (`<tài nguyên>:configure`). */
  configure: "configure",
  /** Bổ nhiệm hoặc thôi giữ chức vụ lãnh đạo trên hồ sơ nhân viên (`staff:assign_leadership`). */
  assign_leadership: "assign_leadership",
};

/**
 * Các màn không có mã quyền riêng, ai đăng nhập cũng mở được. Dữ liệu cần quyền bên trong màn
 * phải tự kiểm bằng `useCan`.
 */
const UNGUARDED_RESOURCES = new Set([
  "dashboard",
  // Màn này tự kiểm quyền của từng khối bên trong.
  "school_explorer",
  // Danh mục cố định chỉ đọc, API chỉ cần đăng nhập.
  ...ENUM_CATALOG_RESOURCES,
]);

/** Màn không có resource riêng thì dùng mã quyền của resource mà nó đọc. */
const PERMISSION_ALIASES: Record<string, string> = {
  facility_lookup: "rooms",
  // Bảng Chi tiết của màn Thiết bị và "Thiết bị trong phòng", backend kiểm bằng `equipment:read`.
  equipment_items: "equipment",
  equipment_adequacy: "purchase_proposals",
  equipment_minimum: "purchase_proposals",
};

/**
 * Mã quyền cần có cho một resource và một hành động, `null` khi không cần quyền. Thanh bên cũng dùng hàm này
 * để lọc menu, vì `useMenu` của Refine không xét quyền.
 */
export function permissionFor(
  resource: string | undefined,
  action: string
): string | null {
  if (!resource || UNGUARDED_RESOURCES.has(resource)) return null;
  // Trang Quy trình chỉ là hướng dẫn, không đọc dữ liệu. Thanh bên ẩn cả phân hệ nếu chỉ còn trang này.
  if (resource.startsWith("process_")) return null;
  const suffix = ACTION_TO_PERMISSION[action];
  // Mỗi báo cáo là một mục menu (`report_<tên>`) nhưng dùng chung quyền `reports:read`.
  const base = resource.startsWith("report_") ? "reports" : PERMISSION_ALIASES[resource] ?? resource;
  return suffix ? `${base}:${suffix}` : null;
}
