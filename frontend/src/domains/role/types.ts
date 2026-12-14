/** Vai trò, khớp với `RoleResponse` ở backend. Kiểu và hàm về quyền lấy lại từ `domains/permission`. */

import { ACTION_LABELS, type PermissionScope } from "@/domains/permission/types";
import type { UserType } from "@/domains/portal/types";

export type {
  Permission,
  PermissionAction,
} from "@/domains/permission/types";
export {
  ACTION_LABELS,
  ACTION_VARIANTS,
  PERMISSION_ACTIONS,
  humanizeResource,
  splitPermissionCode,
} from "@/domains/permission/types";

export type Role = {
  id: number;
  code: string;
  name: string;
  description: string | null;
  /** Vai có sẵn của hệ thống. Backend không cho xoá hay đổi mã. */
  systemRole: boolean;
  /** Loại tài khoản dùng vai này, không đổi sau khi tạo. */
  roleType: UserType;
  permissions: PermissionSummary[];
};

export type PermissionSummary = {
  id: number;
  code: string;
  name: string;
  scope: PermissionScope;
};

export function actionLabel(action: string): string {
  return ACTION_LABELS[action] ?? action;
}

/** Tên ngắn của các vai có sẵn, dùng ở menu tài khoản. Vai do quản trị viên tạo thì hiện bằng mã. */
export const SYSTEM_ROLE_LABELS: Record<string, string> = {
  ADMIN: "Quản trị viên",
  SO_LEADER: "Lãnh đạo Sở",
  SO_SPECIALIST: "Chuyên viên Sở",
  SCHOOL_LEADER: "Lãnh đạo trường",
  SCHOOL_STAFF: "Cán bộ thiết bị",
};
