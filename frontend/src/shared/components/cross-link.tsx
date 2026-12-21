import { useCan } from "@refinedev/core";
import { ExternalLink } from "lucide-react";
import type { ReactNode } from "react";
import { Link } from "react-router";

import { cn } from "@/shared/lib/utils";

/**
 * Liên kết sang màn khác để làm nốt một việc, ví dụ khai hồ sơ cán bộ còn thiếu. Người không có quyền
 * (`resource`, `action`) chỉ thấy chữ thường. Đang ở form hay hộp thoại thì dùng `newTab` để không mất dữ
 * liệu đang nhập.
 */
export function CrossLink({ to, resource, action = "edit", newTab, plain, className, title, children }: {
  to: string;
  /** Resource và thao tác mà người xem phải có quyền thì chữ mới thành liên kết. */
  resource: string;
  action?: "edit" | "create" | "list";
  newTab?: boolean;
  /** Không vẽ biểu tượng mở ra ngoài, dùng cho ô bảng hẹp. */
  plain?: boolean;
  className?: string;
  title?: string;
  children: ReactNode;
}) {
  const can = useCan({ resource, action }).data?.can ?? false;
  if (!can) return <span className={className}>{children}</span>;
  return (
    <Link
      to={to}
      title={title ?? (newTab ? "Mở ở tab mới" : undefined)}
      {...(newTab ? { target: "_blank", rel: "noreferrer" } : {})}
      // Chặn sự kiện để bấm liên kết không thành bấm cả dòng.
      onClick={(e) => e.stopPropagation()}
      onDoubleClick={(e) => e.stopPropagation()}
      className={cn("inline-flex items-center gap-1 underline-offset-2 hover:underline", className)}
    >
      {children}
      {plain ? null : <ExternalLink className="size-3 shrink-0" />}
    </Link>
  );
}
