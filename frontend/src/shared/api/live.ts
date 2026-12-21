import { Client, type StompSubscription } from "@stomp/stompjs";

import { API_URL } from "@/shared/api/constants";
import { applyAuthorities, getAccessToken, refreshSession } from "@/shared/api/session";

/**
 * Kênh live: một kết nối STOMP dùng chung cho cả ứng dụng, chỉ nhận tin từ backend.
 * Để ở module thay vì state của React vì kết nối sống lâu hơn component.
 */

/**
 * Suy từ `API_URL` vì cùng một máy chủ. `API_URL` có thể là đường dẫn tương đối (`/api`) nên ghép với địa
 * chỉ trang.
 */
function socketUrl(): string {
  const url = new URL(API_URL, window.location.href);
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  // Điểm kết nối nằm ở gốc, không nằm dưới `/api`.
  url.pathname = "/ws";
  return url.toString();
}

/** Kênh nhận thông báo của người dùng. */
export const NOTIFICATIONS = "/user/queue/notifications";

/** Kênh nhận quyền mới của tài khoản. Không cần mã quyền nào để nghe. */
export const AUTHORITIES = "/user/queue/auth";

type Handler = (body: unknown) => void;

const handlers = new Map<string, Set<Handler>>();
const subscriptions = new Map<string, StompSubscription>();

let client: Client | null = null;
let connected = false;

/**
 * Nghe một kênh, trả về hàm để dừng nghe. Nhiều component cùng nghe một kênh thì chỉ mở một subscription,
 * đóng khi không còn ai nghe.
 */
export function subscribe(destination: string, handler: Handler): () => void {
  const existing = handlers.get(destination) ?? new Set<Handler>();
  existing.add(handler);
  handlers.set(destination, existing);

  if (connected) {
    open(destination);
  }

  return () => {
    const set = handlers.get(destination);
    if (!set) return;
    set.delete(handler);
    if (set.size === 0) {
      handlers.delete(destination);
      subscriptions.get(destination)?.unsubscribe();
      subscriptions.delete(destination);
    }
  };
}

/** Mở kết nối, đã mở rồi hoặc chưa đăng nhập thì bỏ qua. */
export function connect() {
  if (client || !getAccessToken()) {
    return;
  }

  client = new Client({
    brokerURL: socketUrl(),
    // Gửi token trong khung CONNECT để không lộ trên URL và log.
    // Đọc token mới ở mỗi lần kết nối lại vì token cũ có thể đã hết hạn.
    beforeConnect: () => {
      const token = getAccessToken();
      client!.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {};
    },
    reconnectDelay: 5_000,
    // Cần heartbeat để phát hiện kết nối đã đứt (proxy ngắt, máy ngủ) mà kết nối lại.
    heartbeatIncoming: 20_000,
    heartbeatOutgoing: 20_000,

    onConnect: () => {
      connected = true;
      // Kết nối lại là một phiên mới ở backend nên phải đăng ký lại mọi kênh.
      handlers.forEach((_, destination) => open(destination));
    },

    onWebSocketClose: () => {
      connected = false;
      subscriptions.clear();
    },

    /** Thường do token hết hạn lúc kết nối lại. Làm mới token để lần tự kết nối sau dùng token mới. */
    onStompError: () => {
      void refreshSession(API_URL);
    },
  });

  // Nghe ngay từ đây để quyền luôn được cập nhật, kể cả khi tab để yên không gửi yêu cầu nào.
  // Có cả `X-Auth-Version` dự phòng cho lúc kênh này bị đứt.
  subscribe(AUTHORITIES, (body) => {
    // Tin gửi tới đã kèm danh sách quyền nên không cần gọi API.
    applyAuthorities(body);
  });

  client.activate();
}

/** Đóng kết nối và bỏ mọi kênh. Gọi khi đăng xuất để người đăng nhập sau không dùng kết nối của người trước. */
export function disconnect() {
  handlers.clear();
  subscriptions.clear();
  connected = false;
  void client?.deactivate();
  client = null;
}

function open(destination: string) {
  if (!client || subscriptions.has(destination)) {
    return;
  }
  const subscription = client.subscribe(destination, (message) => {
    let body: unknown;
    try {
      body = JSON.parse(message.body);
    } catch {
      // Bỏ qua tin không phải JSON.
      return;
    }
    handlers.get(destination)?.forEach((handler) => handler(body));
  });
  subscriptions.set(destination, subscription);
}
