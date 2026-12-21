import { portalAllows } from "@/domains/portal/types";
import { currentPortal } from "@/shared/api/portal";
import { getAuthorities } from "@/shared/api/session";

import { permissionFor } from "./permissions";

/**
 * Người đang xem có sửa được bản ghi này không: có mã quyền ghi, cổng cho ghi và dòng nằm trong phạm vi
 * (`_can.write`). Không chỉ nhìn `_can` vì quản trị viên thấy mọi dòng nhưng không có quyền ghi dữ liệu
 * nghiệp vụ.
 */
export function canWriteRecord(resource: string, record: { _can?: Record<string, boolean> } | null | undefined) {
  const code = permissionFor(resource, "edit");
  if (code && !(getAuthorities()?.permissions?.includes(code) && portalAllows(currentPortal(), code))) return false;
  return record?._can?.write !== false;
}
