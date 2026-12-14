import type { AccessControlProvider } from "@refinedev/core";

import { getAuthorities } from "@/shared/api/session";
import { ACTION_TO_PERMISSION, permissionFor } from "@/shared/lib/permissions";
import { currentPortal } from "@/shared/api/portal";
import { portalAllows } from "@/domains/portal/types";

export const accessControlProvider: AccessControlProvider = {
  async can({ resource, action, params }) {
    const permissions = getAuthorities()?.permissions;

    // Chưa có quyền trong bộ nhớ đệm tức là đã hết phiên, `<Authenticated>` sẽ chuyển về màn đăng nhập.
    if (!permissions) {
      return { can: false };
    }

    // Mục nhóm trong menu không có resource nên luôn cho hiện.
    if (!resource) {
      return { can: true };
    }

    // Mã quyền là tên resource ghép với hành động, dùng đúng tên như backend.
    const required = permissionFor(resource, action);
    if (!required) {
      // Hành động chưa có mã quyền thì cho qua, backend vẫn kiểm tra.
      return { can: true };
    }

    if (!permissions.includes(required)) {
      return { can: false, reason: `Bạn cần quyền ${required}` };
    }
    // Cổng của tài khoản không mở việc này thì ẩn, dù vai có mã quyền.
    if (!portalAllows(currentPortal(), required)) {
      return { can: false, reason: "Không thuộc khu vực làm việc của tài khoản này" };
    }

    // Phạm vi dữ liệu theo dòng, đọc từ `_can` của bản ghi mà các nút truyền vào.
    // Không xét `read` vì dòng không được đọc thì backend đã không trả về.
    const record = params?.resource as
      | { _can?: Record<string, boolean> }
      | undefined;
    const rowAction = ACTION_TO_PERMISSION[action];

    if (record?._can && rowAction && rowAction !== "read") {
      // Thiếu cờ `_can` nghĩa là backend không báo phạm vi cho resource này, khi đó chỉ xét mã quyền ở trên.
      const allowed = record._can[rowAction];
      if (allowed === false) {
        return { can: false, reason: "Mục này nằm ngoài phạm vi dữ liệu của bạn" };
      }
    }

    return { can: true };
  },

  options: {
    buttons: {
      // Nút không có quyền thì ẩn, không hiện dạng mờ.
      enableAccessControl: true,
      hideIfUnauthorized: true,
    },
  },
};
