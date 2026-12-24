import type { UserType } from "@/domains/portal/types";

/** Tài khoản người dùng API trả về, khớp `UserResponse` ở backend (sửa tay khi backend đổi). */
export type User = {
  id: number;
  username: string;
  email: string;
  fullName: string;
  status: UserStatus;
  roles: RoleSummary[];
  /** Rỗng nếu tài khoản không thuộc trường nào. */
  school: SchoolSummary | null;

  /** Cơ quan quản lý của tài khoản Sở. Rỗng với tài khoản trường và quản trị. */
  managingBody: ManagingBodySummary | null;
  /** Loại tài khoản, không đổi sau khi tạo. */
  userType: UserType;
  /** Thông tin riêng theo loại tài khoản, ô không thuộc loại để null. */
  profile: UserProfile | null;
  createdAt: string;
  updatedAt: string | null;
  lastLoginAt: string | null;
};

/** Vai rút gọn, không kèm danh sách quyền. */
export type RoleSummary = {
  id: number;
  code: string;
  name: string;
};

/** Trường rút gọn. */
/** Cơ quan quản lý rút gọn, kèm loại. */
export type ManagingBodySummary = {
  id: number;
  code: string;
  name: string;
  type: "so" | "khac";
};

export type SchoolSummary = {
  id: number;
  code: string;
  name: string;
};

/** Trạng thái tài khoản, khớp `UserStatus` ở backend (viết thường). */
export type UserStatus = "active" | "inactive" | "locked";

export const STATUS_LABELS: Record<UserStatus, string> = {
  active: "Đang hoạt động",
  inactive: "Đã ngưng",
  locked: "Bị khoá",
};


export const STATUS_OPTIONS: { label: string; value: UserStatus }[] = [
  { label: "Đang hoạt động", value: "active" },
  { label: "Đã ngưng", value: "inactive" },
  { label: "Bị khoá", value: "locked" },
];

/** Chức vụ suy từ vai (`*_LEADER` là LEADER), chỉ đọc. */
export type UserPosition = "LEADER" | "STAFF";

/** Thông tin riêng theo loại, khớp `UserResponse.Profile` ở backend. */
export type UserProfile = {
  position: UserPosition | null;
  jobTitle: string | null;
  workPhone: string | null;
  note: string | null;
  superAdmin: boolean | null;
  allowedIps: string | null;
};

export const USER_TYPE_LABELS: Record<UserType, string> = {
  SYSTEM: "Quản trị hệ thống",
  SO: "Sở GD&ĐT",
  SCHOOL: "Trường học",
};

/** Tên chức vụ theo loại tài khoản. */
export function positionLabel(type: UserType, position: UserPosition | null | undefined): string | null {
  if (!position) return null;
  if (type === "SCHOOL") return position === "LEADER" ? "Hiệu trưởng" : "Cán bộ";
  return position === "LEADER" ? "Lãnh đạo" : "Chuyên viên";
}
