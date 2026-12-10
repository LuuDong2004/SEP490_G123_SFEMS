import { useQueryClient } from "@tanstack/react-query";
import { Component, useEffect, useState, type ReactNode } from "react";
import { useLocation } from "react-router";

import { StatusScreen } from "@/shared/components/layout/status-screen";

type Down = false | "offline" | "server";

/**
 * Lỗi do không gọi được máy chủ. "offline": trình duyệt không gửi được yêu cầu (mất mạng) — báo MSG04.
 * "server": máy chủ trả 502 / 503 / 504 (đang khởi động lại, quá tải).
 */
function serverDown(error: unknown): Down {
  const e = error as { statusCode?: number; status?: number; response?: { status?: number }; name?: string; message?: string } | null;
  const status = e?.statusCode ?? e?.status ?? e?.response?.status;
  if (status === 502 || status === 503 || status === 504) return "server";
  return e?.name === "TypeError" || /Failed to fetch|NetworkError|Load failed/i.test(String(e?.message ?? "")) ? "offline" : false;
}

/**
 * Màn 503 thay cho vùng nội dung khi máy chủ không phản hồi — thay vì các ô "Đang tải…" đứng mãi hay bảng trống không lời
 * giải thích. Theo dõi mọi truy vấn: một lượt hỏng vì máy chủ thì bật, một lượt thành công thì tự tắt. "Thử lại" gọi lại mọi
 * truy vấn đang mở.
 */
export function ServerDownGate({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [down, setDown] = useState<Down>(false);
  useEffect(
    () =>
      queryClient.getQueryCache().subscribe((event) => {
        if (event.type !== "updated") return;
        if (event.action.type === "error") {
          const kind = serverDown(event.action.error);
          if (kind) setDown(kind);
        }
        if (event.action.type === "success") setDown(false);
      }),
    [queryClient],
  );
  if (!down) return <>{children}</>;
  const offline = down === "offline";
  return (
    <StatusScreen code="503" title={offline ? "Không kết nối được máy chủ" : "Máy chủ chưa phản hồi"}
      description={offline ? "Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại."
        : "Hệ thống đang bận hoặc vừa khởi động lại. Thử lại sau ít phút."}
      retry={() => {
        setDown(false);
        void queryClient.refetchQueries({ type: "active" });
      }} />
  );
}

/**
 * Màn 500 khi một màn bị lỗi lúc hiển thị — thay cho trang trắng. Chỉ bọc vùng nội dung: menu, đầu trang vẫn dùng được.
 * Đổi màn (đường dẫn khác) là tự xoá lỗi.
 */
class Boundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  componentDidCatch(error: unknown) {
    console.error("[QLTB] Màn hình gặp lỗi khi hiển thị:", error);
  }

  render() {
    if (!this.state.failed) return this.props.children;
    return (
      <StatusScreen code="500" title="Màn này đang gặp lỗi"
        description="Tải lại thường sẽ hết. Nếu vẫn lỗi, báo quản trị viên kèm tên màn."
        retry={() => window.location.reload()} />
    );
  }
}

export function ScreenErrorBoundary({ children }: { children: ReactNode }) {
  const { pathname } = useLocation();
  return <Boundary key={pathname}>{children}</Boundary>;
}

/** `/…/show/12`, `/…/edit/abc` → "12", "abc": id bản ghi trên đường dẫn. */
function routeRecordId(pathname: string): string | null {
  const m = /\/(?:show|edit)\/([^/]+)\/?$/.exec(pathname);
  return m ? decodeURIComponent(m[1]) : null;
}

/**
 * Màn 404 "Không tìm thấy bản ghi" thay cho vùng nội dung khi bản ghi trên đường dẫn không có (BL-10): `/show/999999`
 * hay `/edit/abc` trước đây hiện khung trống, form trống như phiếu mới. Chỉ bật khi truy vấn ĐỌC MỘT bản ghi của
 * Refine (khoá `["data", …, "one", id, …]`) đúng id trên đường dẫn hỏng 404 / 400 — bản ghi phụ trên màn hỏng thì không
 * che cả màn. Đổi đường dẫn là tự tắt.
 */
export function RecordNotFoundGate({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const { pathname } = useLocation();
  const [missing, setMissing] = useState<string | null>(null);
  useEffect(() => {
    const wanted = routeRecordId(pathname);
    if (wanted == null) return;
    return queryClient.getQueryCache().subscribe((event) => {
      if (event.type !== "updated" || event.action.type !== "error") return;
      const key = event.query.queryKey as unknown[];
      if (key[0] !== "data" || key[3] !== "one" || String(key[4]) !== wanted) return;
      const e = event.action.error as { statusCode?: number; status?: number } | null;
      const status = e?.statusCode ?? e?.status;
      if (status === 404 || status === 400) setMissing(pathname);
    });
  }, [queryClient, pathname]);
  if (missing !== pathname) return <>{children}</>;
  return (
    <StatusScreen code="404" title="Không tìm thấy bản ghi"
      description="Bản ghi này không có, đã bị xoá hoặc nằm ngoài phạm vi của bạn. Quay lại danh sách để chọn bản ghi khác." />
  );
}
