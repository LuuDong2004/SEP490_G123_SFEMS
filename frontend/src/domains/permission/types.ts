
import { PORTAL_OF, portalAllows, type UserType } from "@/domains/portal/types";

/** Phạm vi của quyền, khớp với `PermissionScope` ở backend. */
export type PermissionScope = "SYSTEM" | "ORGANIZATION" | "COMMON";

export const SCOPE_LABELS: Record<PermissionScope, string> = {
  SYSTEM: "Quản trị hệ thống",
  ORGANIZATION: "Nghiệp vụ đơn vị",
  COMMON: "Dùng chung",
};

/** Quyền có tên khác đoạn đường dẫn mà nó bảo vệ, giống `PermissionGrants` ở backend. */
const SEGMENT: Record<string, string> = { staff_accounts: "staff" };

/**
 * Vai loại `roleType` có được gán quyền này không, giống `PermissionGrants.grantable` ở backend.
 * Vai chỉ nhận quyền mà cổng của loại tài khoản đó mở, nên vai quản trị chỉ xem và xuất được dữ liệu nghiệp vụ.
 */
export function grantable(permission: { code: string; scope: PermissionScope }, roleType: string): boolean {
  if (permission.scope === "SYSTEM" && roleType !== "SYSTEM") return false;
  if (permission.code === "school_year_profiles:confirm") return roleType === "SCHOOL";
  const [resource, action] = permission.code.split(":");
  return portalAllows(PORTAL_OF[roleType as UserType] ?? null, `${SEGMENT[resource] ?? resource}:${action}`);
}

/** Các phiếu có bước duyệt, một vai không được vừa lập vừa duyệt cùng loại phiếu (GBR-07). */
// Giống `PermissionGrants.VOUCHERS` ở backend. Kế hoạch mua sắm không thuộc luật này vì là việc nội bộ của Sở.
const VOUCHERS: Record<string, string> = {
  equipment_intakes: "Phiếu ghi tăng",
  inventory_sessions: "Phiếu kiểm kê",
  purchase_proposals: "Đề xuất mua sắm",
};

/** Tên các loại phiếu mà bộ quyền này vừa lập vừa duyệt. Rỗng là hợp lệ. */
export function selfApproving(codes: Set<string>): string[] {
  return Object.entries(VOUCHERS)
    .filter(([r]) => codes.has(`${r}:write`) && codes.has(`${r}:approve`))
    .map(([, label]) => label);
}

export type Permission = {
  id: number;
  code: string;
  name: string;
  description: string | null;
  /** Quyền có sẵn từ migration. */
  systemPermission: boolean;
  /** Loại vai được gán quyền này. */
  scope: PermissionScope;
};

/** Ba hành động chính của một mã quyền. */
export const PERMISSION_ACTIONS = ["read", "write", "delete"] as const;

export type PermissionAction = (typeof PERMISSION_ACTIONS)[number];

/** Kiểu badge của từng hành động. */
export const ACTION_VARIANTS: Record<
  string,
  "secondary" | "outline" | "destructive"
> = {
  read: "outline",
  write: "secondary",
  delete: "destructive",
};

/** Nhãn tiếng Việt của từng hành động. */
export const ACTION_LABELS: Record<string, string> = {
  read: "Đọc",
  write: "Ghi",
  delete: "Xoá",
  approve: "Duyệt",
  export: "Xuất",
  confirm: "Xác nhận",
  assign_leadership: "Giao chức vụ lãnh đạo",
};

/** Tên hiển thị của từng resource. Chưa có ở đây thì `humanizeResource` ghép từ mã. */
const RESOURCE_LABELS: Record<string, string> = {
  dashboard: "Tổng hợp",
  users: "Người dùng",
  roles: "Vai trò",
  permissions: "Quyền",
  notifications: "Thông báo",
  row_level_policies: "Phân quyền dòng dữ liệu",
  departments_of_education: "Cơ quan quản lý",
  schools: "Trường học",
  education_levels: "Cấp học",
  tasks: "Công việc",
  acquisition_methods: "Hình thức mua sắm",
  activity_logs: "Lịch sử đăng nhập",
  buildings: "Khối nhà",
  campuses: "Cơ sở",
  code_rules: "Quy tắc sinh mã của danh mục chung",
  data_transfer: "Nhập / xuất dữ liệu",
  equipment: "Thiết bị",
  equipment_catalogs: "Danh mục thiết bị",
  equipment_intakes: "Phiếu ghi tăng",
  equipment_norms: "Định mức thiết bị",
  equipment_standards: "Bộ tiêu chuẩn",
  equipment_types: "Loại thiết bị",
  grades: "Khối lớp",
  legal_documents: "Văn bản căn cứ",
  inventory_campaigns: "Đợt kiểm kê",
  inventory_sessions: "Phiếu kiểm kê",
  origin_sources: "Nguồn hình thành",
  procurement_plans: "Kế hoạch mua sắm",
  purchase_proposals: "Đề xuất mua sắm",
  reports: "Báo cáo",
  room_types: "Loại CSVC",
  facility_groups: "Khối CSVC",
  facility_standard_rules: "Chuẩn CSVC",
  rooms: "Phòng",
  school_classes: "Lớp học",
  students: "Học sinh",
  school_code_rules: "Mã tự tăng của trường",
  school_users: "Tài khoản của trường",
  school_years: "Năm học",
  staff: "Cán bộ",
  staff_accounts: "Tài khoản cán bộ",
  subject_teams: "Tổ bộ môn",
  subjects: "Môn học",
  units: "Đơn vị tính",
  wards: "Phường/xã",
  approval_flows: "Luồng phê duyệt",
  data_changes: "Lịch sử thay đổi dữ liệu",
  data_imports: "Nhập dữ liệu đầu vào",
  mail_config: "Cấu hình thư",
  notification_type_settings: "Cài đặt thông báo",
  school_norm_adjustments: "Điều chỉnh chuẩn của trường",
  school_profile: "Hồ sơ trường",
  school_year_profiles: "Hồ sơ năm học",
  staff_assignments: "Phân công giáo viên",
};

/** Tách `resource:action` để gom nhóm theo resource. Mã không có dấu hai chấm thì thành nhóm riêng. */
export function splitPermissionCode(code: string): {
  resource: string;
  action: string;
} {
  const separator = code.indexOf(":");
  if (separator === -1) {
    return { resource: code, action: code };
  }
  return {
    resource: code.slice(0, separator),
    action: code.slice(separator + 1),
  };
}

/** Tên hiển thị của resource, không có trong bảng nhãn thì đổi gạch dưới thành dấu cách. */
export function humanizeResource(resource: string): string {
  const known = RESOURCE_LABELS[resource];
  if (known) return known;
  const spaced = resource.replace(/_/g, " ");
  return spaced.charAt(0).toUpperCase() + spaced.slice(1);
}
