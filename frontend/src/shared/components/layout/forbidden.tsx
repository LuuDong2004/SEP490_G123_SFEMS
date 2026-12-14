import { useTranslate } from "@refinedev/core";
import { ShieldAlert } from "lucide-react";

import { StatusScreen } from "@/shared/components/layout/status-screen";

/** Màn 403 khi tài khoản mở một màn không có quyền. Backend vẫn tự chặn, đây chỉ là phần hiển thị. */
// `resource` không còn dùng, giữ lại cho các chỗ gọi cũ.
export function Forbidden(props: { resource?: string }) {
  void props;
  const t = useTranslate();
  return (
    <StatusScreen code="403" icon={<ShieldAlert />}
      title={t("pages.error.forbiddenTitle", "You do not have access to this page")}
      description={t("pages.error.forbiddenAskAdmin", "Ask an administrator if you need it.")} />
  );
}

Forbidden.displayName = "Forbidden";
