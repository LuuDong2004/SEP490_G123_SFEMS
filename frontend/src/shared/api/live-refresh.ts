import type { QueryClient, QueryKey } from "@tanstack/react-query";

/**
 * Có thông báo mới = dữ liệu ai đó vừa đổi (trình, duyệt, trả lại…): làm mới màn đang mở để khớp với thông báo, không bắt
 * người dùng tải lại trang. Truy vấn của màn đang mở đọc lại ngay; của màn khác chỉ đánh dấu cũ, mở tới mới đọc.
 *
 * Bản ghi CHI TIẾT chỉ đọc lại khi thông báo nói về đúng bản ghi đó và màn không phải form lập / sửa — đọc lại bản ghi
 * dưới một form đang gõ dở là mất chữ người dùng vừa nhập.
 */
const FORM_PATH = /\/(create|edit)(\/|$)/;

/** Khoá không thuộc dữ liệu nghiệp vụ: chuông tự cập nhật, phiên đăng nhập có nhịp riêng. */
const SKIP = new Set(["notifications", "auth", "access"]);

/** "/purchase-proposals/show/12" → "12". */
const idOf = (link: string | null | undefined) => /\/(?:show|edit)\/(\d+)/.exec(link ?? "")?.[1] ?? null;
/** "/so/purchase-proposals/show/12" → "purchase_proposals" — bỏ cổng ở đầu, gạch ngang thành gạch dưới. */
const resourceOf = (link: string | null | undefined) =>
  /([a-z0-9-]+)\/(?:show|edit)\/\d+/.exec(link ?? "")?.[1]?.replace(/-/g, "_") ?? null;

/** Xuất ra để kiểm thử: truy vấn `key` có được làm mới không khi nhận thông báo mang `link`, ở màn `path`. */
export function shouldRefresh(key: QueryKey, link: string | null | undefined, path: string): boolean {
  if (SKIP.has(String(key[0]))) return false;
  // Bản ghi của Refine: ["data", provider, resource, "one", id, …].
  if (key[0] === "data" && key[3] === "one") {
    return !FORM_PATH.test(path) && String(key[2]) === resourceOf(link) && String(key[4]) === idOf(link);
  }
  return true;
}

let timer: ReturnType<typeof setTimeout> | null = null;
let links: (string | null | undefined)[] = [];

/** Gộp các thông báo tới dồn (một lần duyệt báo nhiều việc) thành một lượt làm mới. */
export function refreshOnNotification(queryClient: QueryClient, link: string | null | undefined) {
  links.push(link);
  if (timer) clearTimeout(timer);
  timer = setTimeout(() => {
    const batch = links;
    links = [];
    timer = null;
    const path = window.location.pathname;
    void queryClient.invalidateQueries({ predicate: (q) => batch.some((l) => shouldRefresh(q.queryKey, l, path)) });
  }, 400);
}
