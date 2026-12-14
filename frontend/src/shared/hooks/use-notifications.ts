import { useCallback, useEffect } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useCan, useInvalidate, useNotification } from "@refinedev/core";

import { NOTIFICATIONS, subscribe } from "@/shared/api/live";
import { refreshOnNotification } from "@/shared/api/live-refresh";
import { kyInstance } from "@/shared/api/data";

/**
 * Dữ liệu của chuông: các thông báo mới nhất và số chưa đọc. Danh sách đọc qua HTTP, WebSocket chỉ để cập nhật ngay,
 * vì tin đến lúc mất kết nối sẽ không có trên WebSocket.
 */

export type Notification = {
  id: number;
  level: "INFO" | "SUCCESS" | "WARNING" | "ERROR";
  title: string;
  body: string | null;
  link: string | null;
  read: boolean;
  readAt: string | null;
  createdAt: string;
};

const RECENT_KEY = ["notifications", "recent"];
const UNREAD_KEY = ["notifications", "unread"];

/** Báo các tab khác của cùng trình duyệt là tin đã đọc, trình duyệt không có BroadcastChannel thì bỏ qua. */
const READ_CHANNEL = "sfems-notifications-read";
const readChannel = typeof BroadcastChannel === "undefined" ? null : new BroadcastChannel(READ_CHANNEL);

/** Dùng `kyInstance` để có token, tự làm mới token khi gặp 401 và kiểm `X-Auth-Version`. */
async function get<T>(path: string): Promise<T> {
  // Đường dẫn tương đối, không có dấu / ở đầu, vì ky tự ghép `prefixUrl`. Truyền địa chỉ đầy đủ thì bị ghép hai lần.
  return kyInstance.get(`notifications/${path}`).json<T>();
}

/**
 * `live` là nhận tin trực tiếp. Chỉ chuông ở đầu trang bật, nếu màn Thông báo cũng bật thì số chưa đọc tăng
 * hai lần.
 */
export function useNotifications({ live = false }: { live?: boolean } = {}) {
  const queryClient = useQueryClient();
  const { open } = useNotification();

  // Tài khoản không có quyền đọc thông báo thì ẩn chuông.
  const { data: canRead } = useCan({ resource: "notifications", action: "list" });
  const enabled = canRead?.can ?? false;

  const recent = useQuery({
    queryKey: RECENT_KEY,
    queryFn: () => get<Notification[]>("recent"),
    enabled,
  });

  const unread = useQuery({
    queryKey: UNREAD_KEY,
    queryFn: () => get<{ unread: number }>("unread-count"),
    enabled,
    // Quay lại tab thì đọc lại số chưa đọc, phòng khi đã đọc ở tab hay máy khác.
    refetchOnWindowFocus: true,
  });

  const refresh = useCallback(() => {
    void queryClient.invalidateQueries({ queryKey: ["notifications"] });
  }, [queryClient]);

  // Tab khác vừa đánh dấu đã đọc thì đọc lại ngay, chỉ chuông nghe.
  useEffect(() => {
    if (!enabled || !live || !readChannel) return;
    const onMessage = () => refresh();
    readChannel.addEventListener("message", onMessage);
    return () => readChannel.removeEventListener("message", onMessage);
  }, [enabled, live, refresh]);

  useEffect(() => {
    if (!enabled || !live) return;

    return subscribe(NOTIFICATIONS, (body) => {
      const arrived = body as Notification;

      // Thêm tin vào đầu danh sách, không gọi lại API. Tin đã có (gửi lại sau khi kết nối lại) thì không đếm lần
      // nữa.
      const seen = (queryClient.getQueryData<Notification[]>(RECENT_KEY) ?? []).some((n) => n.id === arrived.id);
      queryClient.setQueryData<Notification[]>(RECENT_KEY, (current) => {
        const rest = (current ?? []).filter((n) => n.id !== arrived.id);
        return [arrived, ...rest].slice(0, 20);
      });
      if (!seen && !arrived.read) {
        queryClient.setQueryData<{ unread: number }>(UNREAD_KEY, (current) => ({
          unread: (current?.unread ?? 0) + 1,
        }));
      }

      open?.({
        type: arrived.level === "ERROR" || arrived.level === "WARNING" ? "error" : "success",
        message: arrived.title,
        description: arrived.body ?? undefined,
        key: `notification-${arrived.id}`,
      });

      // Màn đang mở tự tải lại danh sách liên quan đến tin.
      if (!seen) refreshOnNotification(queryClient, arrived.link);
    });
  }, [enabled, live, queryClient, open]);

  // Bảng ở màn Thông báo là truy vấn của Refine, không nằm dưới khoá ["notifications"] của chuông nên phải làm mới
  // riêng. Chỉ làm mới sau khi đánh dấu đã đọc. `refresh` được màn đó gọi mỗi lần bảng đọc xong, làm mới bảng ở đó
  // sẽ thành vòng lặp.
  const invalidate = useInvalidate();
  const afterMark = useCallback(() => {
    refresh();
    void invalidate({ resource: "notifications", invalidates: ["list"] });
  }, [refresh, invalidate]);

  const markRead = useCallback(
    async (id: number) => {
      await kyInstance.post(`notifications/${id}/read`);
      afterMark();
      readChannel?.postMessage("read");
    },
    [afterMark]
  );

  const markAllRead = useCallback(async () => {
    await kyInstance.post(`notifications/read-all`);
    afterMark();
    readChannel?.postMessage("read");
  }, [afterMark]);

  return {
    enabled,
    notifications: recent.data ?? [],
    unreadCount: unread.data?.unread ?? 0,
    isLoading: recent.isLoading,
    markRead,
    markAllRead,
    refresh,
  };
}
