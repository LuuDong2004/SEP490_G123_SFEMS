import { useQueryClient } from "@tanstack/react-query";
import { Component, useEffect, useState, type ReactNode } from "react";
import { useLocation } from "react-router";

import { StatusScreen } from "@/shared/components/layout/status-screen";

type Down = false | "offline" | "server";

/**
 * Lỗi do không gọi được backend. "offline": trình duyệt không gửi được yêu cầu (mất mạng), báo MSG04.
 * "server": trả 502, 503, 504 (đang khởi động lại hoặc quá tải).
 */
function serverDown(error: unknown): Down {
  const e = error as { statusCode?: number; status?: number; response?: { status?: number }; name?: string; message?: string } | null;
  const status = e?.statusCode ?? e?.status ?? e?.response?.status;
  if (status === 502 || status === 503 || status === 504) return "server";
  return e?.name === "TypeError" || /Failed to fetch|NetworkError|Load failed/i.test(String(e?.message ?? "")) ? "offline" : false;
}

/**
 * Màn 503 thay cho vùng nội dung khi backend không phản hồi. Theo dõi mọi truy vấn: một truy vấn hỏng vì
 * backend thì bật, một truy vấn thành công thì tắt. "Thử lại" gọi lại mọi truy vấn đang mở.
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

/** Màn 500 khi một màn lỗi lúc vẽ. Chỉ bọc vùng nội dung nên menu vẫn dùng được, chuyển màn là xoá lỗi. */
class Boundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  componentDidCatch(error: unknown) {
    console.error("[SFEMS] Màn hình gặp lỗi khi hiển thị:", error);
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

/** Id bản ghi trên đường dẫn `/…/show/12` hoặc `/…/edit/abc`. */
function routeRecordId(pathname: string): string | null {
  const m = /\/(?:show|edit)\/([^/]+)\/?$/.exec(pathname);
  return m ? decodeURIComponent(m[1]) : null;
}

/** Màn 404 khi bản ghi chính trên đường dẫn không có, chỉ bật khi truy vấn đọc một bản ghi đúng id đó lỗi 404 / 400. */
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
