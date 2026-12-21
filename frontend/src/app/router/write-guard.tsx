import { useCan, useNavigation, useResourceParams } from "@refinedev/core";
import type { ReactNode } from "react";
import { Navigate } from "react-router";

import { Forbidden } from "@/shared/components/layout/forbidden";
import { FullPageSpinner } from "@/shared/components/spinner";

/**
 * Chặn đường dẫn thêm, sửa (`/x/create`, `/x/edit/:id`) khi tài khoản không có quyền ghi, kể cả theo cổng.
 * Trang sửa chuyển sang trang chi tiết, trang thêm báo không có quyền. Backend vẫn kiểm tra lại.
 */
export function WriteGuard({ children }: { children: ReactNode }) {
  const { resource, action, id } = useResourceParams();
  const { showUrl } = useNavigation();
  const writing = !!resource && (action === "create" || action === "edit" || action === "clone");
  const { data } = useCan({ resource: resource?.name ?? "", action: action ?? "", queryOptions: { enabled: writing } });
  if (!writing) return <>{children}</>;
  if (!data) return <FullPageSpinner label="Đang tải" />;
  if (data.can) return <>{children}</>;
  return action !== "create" && resource.show && id != null
    ? <Navigate to={showUrl(resource.name, id)} replace />
    : <Forbidden />;
}
