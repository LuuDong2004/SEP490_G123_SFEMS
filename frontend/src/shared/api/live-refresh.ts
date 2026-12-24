import type { QueryClient, QueryKey } from "@tanstack/react-query";

/**
 * Có thông báo mới thì làm mới dữ liệu: màn đang mở đọc lại ngay, màn khác mở tới mới đọc. Bản ghi chi tiết
 * chỉ đọc lại khi thông báo nói về đúng bản ghi đó và không ở màn lập hoặc sửa, để không mất chữ đang nhập.
 */
const FORM_PATH = /\/(create|edit)(\/|$)/;

/** Các khoá không làm mới ở đây: chuông tự cập nhật, phiên đăng nhập có cách riêng. */
const SKIP = new Set(["notifications", "auth", "access"]);

/** "/purchase-proposals/show/12" cho ra "12". */
const idOf = (link: string | null | undefined) => /\/(?:show|edit)\/(\d+)/.exec(link ?? "")?.[1] ?? null;
/** "/so/purchase-proposals/show/12" cho ra "purchase_proposals". */
const resourceOf = (link: string | null | undefined) =>
  /([a-z0-9-]+)\/(?:show|edit)\/\d+/.exec(link ?? "")?.[1]?.replace(/-/g, "_") ?? null;

/** Có làm mới truy vấn `key` không, khi nhận thông báo mang `link` và đang ở màn `path`. */
export function shouldRefresh(key: QueryKey, link: string | null | undefined, path: string): boolean {
  if (SKIP.has(String(key[0]))) return false;
  // Khoá của Refine: ["data", provider, resource, "one", id, …].
  if (key[0] === "data" && key[3] === "one") {
    return !FORM_PATH.test(path) && String(key[2]) === resourceOf(link) && String(key[4]) === idOf(link);
  }
  return true;
}

let timer: ReturnType<typeof setTimeout> | null = null;
let links: (string | null | undefined)[] = [];

/** Gom các thông báo tới sát nhau thành một lần làm mới. */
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
