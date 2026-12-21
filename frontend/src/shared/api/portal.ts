import { API_URL } from "@/shared/api/constants";
import { getUserType } from "@/shared/api/session";
import { PORTAL_OF, PORTALS, UNGATED, type Portal } from "@/domains/portal/types";

export { getUserType };

export function currentPortal(token?: string | null): Portal | null {
  const type = getUserType(token);
  return type ? PORTAL_OF[type] : null;
}

/** Đường dẫn gốc của cổng, ví dụ `/school`. Rỗng khi chưa đăng nhập. */
export function portalBase(token?: string | null): string {
  const portal = currentPortal(token);
  return portal ? `/${portal}` : "";
}

/** Cổng ở đầu đường dẫn (`/so/equipment` là `so`), không có thì null. */
export function portalInPath(pathname: string): Portal | null {
  const first = pathname.split("/")[1] as Portal;
  return PORTALS.includes(first) ? first : null;
}

/**
 * Chèn cổng vào địa chỉ API: `<API_URL>/equipment` thành `<API_URL>/school/equipment`.
 * Bỏ qua địa chỉ ngoài API, `auth/*` và địa chỉ đã có cổng.
 */
export function withPortal(url: string, portal: Portal | null = currentPortal()): string {
  if (!portal) return url;
  const base = new URL(API_URL, window.location.origin).href.replace(/\/$/, "");
  const absolute = new URL(url, window.location.origin).href;
  if (!absolute.startsWith(base + "/")) return url;
  const rest = absolute.slice(base.length + 1);
  const first = rest.split(/[/?#]/)[0];
  if (UNGATED.includes(first) || PORTALS.includes(first as Portal)) return url;
  return `${base}/${portal}/${rest}`;
}

/**
 * Đưa địa chỉ trình duyệt về đúng cổng trước khi dựng router:
 * - Đã đăng nhập, địa chỉ chưa có cổng: thêm cổng của mình.
 * - Đã đăng nhập, địa chỉ ở cổng khác: về trang đầu cổng của mình.
 * - Chưa đăng nhập, địa chỉ có cổng: bỏ cổng (`/admin/login` thành `/login`).
 */
export function normalizePortalPath(): void {
  const { pathname, search, hash } = window.location;
  const mine = currentPortal();
  const there = portalInPath(pathname);
  let next: string | null = null;
  if (mine && there !== mine) {
    next = there ? `/${mine}/` : `/${mine}${pathname === "/" ? "/" : pathname}`;
  } else if (!mine && there) {
    next = pathname.slice(there.length + 1) || "/";
  }
  if (next && next !== pathname) window.history.replaceState(null, "", next + (there && mine ? "" : search + hash));
}
