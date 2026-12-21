/**
 * Nơi giữ phiên đăng nhập ở trình duyệt. Để ở module vì auth provider và các hook của ky đều cần đọc
 * mà không đi qua state của React.
 * Dùng `localStorage` vì API nhận token qua header. Đổi lại, script trên trang đọc được token, nên access token
 * chỉ sống ngắn và refresh token thu hồi được ở backend.
 */

import type { UserType } from "@/domains/portal/types";
import type { API_URL } from "@/shared/api/constants";

const STORAGE_KEYS = {
  accessToken: "dth-auth-access-token",
  refreshToken: "dth-auth-refresh-token",
  identity: "dth-auth-identity",
  authorities: "dth-auth-authorities",
  authVersion: "dth-auth-version",
} as const;

/**
 * Header có trong mọi phản hồi, cho biết phiên bản quyền hiện tại của tài khoản (`AuthVersionAdvice` ở
 * backend).
 */
export const AUTH_VERSION_HEADER = "X-Auth-Version";

/** Người đang đăng nhập, khớp với `CurrentUserResponse` ở backend. */
export type Identity = {
  id: number;
  username: string;
  email: string;
  fullName: string;
  /**
   * Quản trị viên chưa bật xác thực qua email trong khi cổng Admin bắt buộc (`app.portal.admin-mfa-required`).
   * Khi đó backend chặn mọi API ngoài `/auth/*`, giao diện chỉ mở màn bật xác thực.
   */
  mfaSetupRequired?: boolean;
};

/** Quyền của tài khoản, theo `GET /auth/permissions`. Tải riêng vì token không chứa quyền. */
export type Authorities = {
  roles: string[];
  /** Mã quyền gộp từ mọi vai của tài khoản. */
  permissions: string[];
  /**
   * Cùng giá trị với header `X-Auth-Version`. Gửi kèm để quyền nhận qua kênh live cũng cập nhật được phiên
   * bản đang lưu.
   */
  version: string;
  /**
   * Các resource mà tài khoản chỉ thấy một phần dữ liệu. Dùng để báo cho người dùng biết khi danh sách trống.
   * Backend bản cũ có thể không gửi trường này.
   */
  scopedResources?: string[];
  /** Đơn vị công tác của tài khoản: trường hoặc cơ quan quản lý. */
  schoolId?: number | null;
  managingBodyId?: number | null;
  /** Cơ sở mà tài khoản bị giới hạn trong đó, trống là cả trường. Có giới hạn thì màn hình ẩn bộ lọc Cơ sở. */
  campusId?: number | null;
};

/** Cặp token do `/api/auth/login` và `/api/auth/refresh` trả về. */
export type TokenPair = {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: Identity;
};

/** Trình duyệt chặn lưu trữ thì `localStorage` ném lỗi. Khi đó coi như chưa đăng nhập, không để hỏng cả trang. */
function read(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function write(key: string, value: string) {
  try {
    localStorage.setItem(key, value);
  } catch {
    // Không lưu được thì phiên sẽ mất khi tải lại trang.
  }
}

function remove(key: string) {
  try {
    localStorage.removeItem(key);
  } catch {
    // Bỏ qua như trên.
  }
}

function readJson<T>(key: string): T | null {
  const raw = read(key);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as T;
  } catch {
    // Dữ liệu hỏng hoặc sai định dạng thì coi như không có.
    return null;
  }
}

export function getAccessToken(): string | null {
  return read(STORAGE_KEYS.accessToken);
}

export function getRefreshToken(): string | null {
  return read(STORAGE_KEYS.refreshToken);
}

/** Người đang đăng nhập, đọc từ bộ nhớ đệm để vẽ đầu trang ngay. */
export function getIdentity(): Identity | null {
  return readJson<Identity>(STORAGE_KEYS.identity);
}

/**
 * Vai trò và quyền đã lưu. Refine hỏi `can` cho từng menu và từng nút nên phải đọc tại chỗ.
 * Chỉ dùng để ẩn hiện, backend vẫn kiểm tra lại.
 */
export function getAuthorities(): Authorities | null {
  return readJson<Authorities>(STORAGE_KEYS.authorities);
}

/** Cơ sở mà tài khoản bị giới hạn trong đó, `null` là cả trường. */
export function getPinnedCampusId(): number | null {
  return getAuthorities()?.campusId ?? null;
}

/** Tài khoản có chỉ thấy một phần dữ liệu của resource này không. Dùng cho câu báo khi bảng trống. */
export function isScopedResource(resource: string | undefined): boolean {
  if (!resource) return false;
  return getAuthorities()?.scopedResources?.includes(resource) ?? false;
}

export function saveSession(tokens: TokenPair) {
  write(STORAGE_KEYS.accessToken, tokens.accessToken);
  write(STORAGE_KEYS.refreshToken, tokens.refreshToken);
  write(STORAGE_KEYS.identity, JSON.stringify(tokens.user));
  // Bỏ yêu cầu tải quyền đang chạy dở của tài khoản trước.
  inFlightAuthorities = null;
}

/** Cập nhật danh tính sau `GET /auth/me`, không đụng tới token. */
export function saveIdentity(identity: Identity) {
  write(STORAGE_KEYS.identity, JSON.stringify(identity));
}

/** Người vừa rời phiên trong tab này, để màn đăng nhập biết có nên quay về trang cũ (`?to=`) không. */
const LAST_USER_KEY = "sfems.lastUser";

export function lastSignedOutUser(): string | null {
  try {
    return window.sessionStorage.getItem(LAST_USER_KEY);
  } catch {
    return null;
  }
}

export function clearSession() {
  // Chưa có ai đăng nhập thì giữ nguyên người rời phiên trước đó.
  const leaving = getIdentity()?.username ?? lastSignedOutUser();
  remove(STORAGE_KEYS.accessToken);
  remove(STORAGE_KEYS.refreshToken);
  remove(STORAGE_KEYS.identity);
  remove(STORAGE_KEYS.authorities);
  remove(STORAGE_KEYS.authVersion);
  inFlightAuthorities = null;
  // Phiên sau phải đọc lại quyền từ backend.
  revalidated = false;
  // Bộ lọc, trang đang xem lưu ở sessionStorage là của người vừa đăng xuất, phải xoá để người sau không bị dính.
  // Lựa chọn giao diện ở localStorage thì giữ.
  try {
    window.sessionStorage.clear();
    if (leaving) window.sessionStorage.setItem(LAST_USER_KEY, leaving);
  } catch {
    // Trình duyệt chặn lưu trữ nên không có gì để xoá.
  }
}

/** Đăng xuất ở một tab thì các tab khác cùng trình duyệt về màn đăng nhập ngay. Trả về hàm gỡ. */
export function watchSignOutElsewhere(onSignedOut: () => void): () => void {
  const handler = (e: StorageEvent) => {
    // key null là cả localStorage bị xoá.
    const ended = e.key === null || (e.key === STORAGE_KEYS.refreshToken && !e.newValue);
    if (ended && !getRefreshToken()) onSignedOut();
  };
  window.addEventListener("storage", handler);
  return () => window.removeEventListener("storage", handler);
}

/**
 * Góc nhìn của giao diện, quyết định menu và trang chủ: `school` cho tài khoản trường, `management` cho Sở,
 * `full` cho quản trị viên. Không ảnh hưởng tới quyền hay phạm vi dữ liệu.
 */
export type Perspective = "school" | "management" | "full";

/**
 * Loại tài khoản trong access token (claim `userType`), backend cũng dùng giá trị này để chặn cổng.
 * Chưa đăng nhập hoặc token không có claim thì trả null.
 */
export function getUserType(token: string | null = getAccessToken()): UserType | null {
  if (!token) return null;
  try {
    const part = token.split(".")[1];
    const json = JSON.parse(atob(part.replace(/-/g, "+").replace(/_/g, "/")));
    return (json.userType as UserType) ?? null;
  } catch {
    return null;
  }
}

export function getPerspective(): Perspective {
  // Xét theo loại tài khoản trước, token không có loại mới xét theo vai và đơn vị.
  const type = getUserType();
  if (type === "SYSTEM") return "full";
  if (type === "SCHOOL") return "school";
  if (type === "SO") return "management";
  const authorities = getAuthorities();
  if (authorities?.roles?.includes("ADMIN")) return "full";
  return authorities?.schoolId != null ? "school" : "management";
}

/**
 * Màn mở đầu sau khi đăng nhập. Tài khoản chỉ có vai SCHOOL_STAFF vào danh sách thiết bị, các vai khác vào
 * trang chủ.
 */
export function homePath(): string {
  // Quản trị viên vào danh sách người dùng.
  if (getUserType() === "SYSTEM") return "/users";
  const roles = getAuthorities()?.roles ?? [];
  const staffOnly = roles.includes("SCHOOL_STAFF") && !roles.some((r) => r.endsWith("_LEADER") || r === "ADMIN");
  return staffOnly ? "/equipment" : "/dashboard";
}

/**
 * Gọi khi quyền của tài khoản thật sự thay đổi. Cần có vì Refine giữ kết quả quyền trong react-query,
 * ghi lại bộ nhớ đệm ở đây không làm giao diện vẽ lại. `AuthoritiesSync` nghe ở đây để làm mới.
 */
const listeners = new Set<() => void>();

export function subscribeToAuthorities(listener: () => void): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

/**
 * Tải vai trò và quyền rồi lưu lại. Dùng `fetch` thay cho ky dùng chung, vì ky gặp 401 sẽ làm mới token,
 * mà làm mới token lại gọi hàm này. Trả `null` khi gọi không được, khác với danh sách quyền rỗng.
 */
export function loadAuthorities(
  apiUrl: typeof API_URL
): Promise<Authorities | null> {
  // Nhiều phản hồi cùng báo phiên bản mới thì chỉ tải một lần.
  inFlightAuthorities ??= fetchAuthorities(apiUrl).finally(() => {
    inFlightAuthorities = null;
  });
  return inFlightAuthorities;
}

let inFlightAuthorities: Promise<Authorities | null> | null = null;

async function fetchAuthorities(apiUrl: string): Promise<Authorities | null> {
  const accessToken = getAccessToken();
  if (!accessToken) return null;

  try {
    const response = await fetch(`${apiUrl}/auth/permissions`, {
      headers: { Authorization: `Bearer ${accessToken}` },
    });

    if (!response.ok) {
      return null;
    }

    revalidated = true;
    return applyAuthorities(await response.json());
  } catch {
    return null;
  }
}

/**
 * Nơi duy nhất ghi quyền vào bộ nhớ đệm, dùng cho cả dữ liệu tải từ API và dữ liệu nhận qua kênh live.
 * Dữ liệu sai dạng thì trả null.
 */
export function applyAuthorities(payload: unknown): Authorities | null {
  const authorities = payload as Authorities | null;
  if (!authorities || !Array.isArray(authorities.permissions)) {
    return null;
  }

  // Chỉ báo khi quyền thật sự đổi, vì hàm này chạy ở mỗi lần tải trang.
  const serialized = JSON.stringify(authorities);
  const changed = read(STORAGE_KEYS.authorities) !== serialized;

  write(STORAGE_KEYS.authorities, serialized);
  // Ghi phiên bản cùng lúc với quyền để hai giá trị luôn khớp nhau.
  write(STORAGE_KEYS.authVersion, authorities.version ?? "");

  if (changed) {
    listeners.forEach((listener) => listener());
  }
  return authorities;
}

/** Lần tải trang này đã đọc quyền từ backend chưa. */
let revalidated = false;

/**
 * Đọc quyền từ backend một lần mỗi lần tải trang, sau đó đọc bộ nhớ đệm. Refine gọi `check` mỗi khi cửa sổ
 * được focus nên không thể lần nào cũng gọi API. Giữa hai lần tải trang thì `X-Auth-Version` báo khi quyền
 * đổi.
 */
export async function revalidateAuthorities(
  apiUrl: typeof API_URL
): Promise<Authorities | null> {
  if (revalidated) {
    // Bộ nhớ đệm bị xoá thì đọc lại từ backend, không coi là không có quyền.
    return getAuthorities() ?? (await loadAuthorities(apiUrl));
  }

  // Gọi không được thì dùng bộ nhớ đệm để không đăng xuất vì lỗi mạng. `revalidated` vẫn là false nên lần sau thử
  // lại.
  return (await loadAuthorities(apiUrl)) ?? getAuthorities();
}

/** So phiên bản quyền trong phản hồi với bản đang lưu, khác thì tải lại quyền. Không có header thì bỏ qua. */
export function reconcileAuthVersion(version: string | null, apiUrl: typeof API_URL) {
  if (!version || version === read(STORAGE_KEYS.authVersion)) {
    return;
  }
  // Ghi trước khi tải để các phản hồi tới cùng lúc không gọi tải thêm lần nữa.
  write(STORAGE_KEYS.authVersion, version);
  void loadAuthorities(apiUrl);
}

/**
 * Đổi refresh token lấy cặp token mới, mỗi lúc chỉ chạy một lần. Refresh token chỉ dùng được một lần,
 * nên nhiều yêu cầu cùng gặp 401 mà tự làm mới riêng thì người dùng bị đăng xuất.
 * Trả access token mới, hoặc `null` nếu phiên đã hết.
 */
let inFlightRefresh: Promise<string | null> | null = null;

export function refreshSession(apiUrl: typeof API_URL): Promise<string | null> {
  inFlightRefresh ??= performRefresh(apiUrl).finally(() => {
    inFlightRefresh = null;
  });
  return inFlightRefresh;
}

async function performRefresh(apiUrl: string): Promise<string | null> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) return null;

  try {
    // Dùng `fetch` vì chính ky dùng chung gọi hàm này khi gặp 401.
    const response = await fetch(`${apiUrl}/auth/refresh`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken }),
    });

    if (!response.ok) {
      clearSession();
      return null;
    }

    const tokens = (await response.json()) as TokenPair;
    saveSession(tokens);
    // Tiện cập nhật luôn quyền. Không chờ để yêu cầu đang đợi token được gửi lại ngay.
    void loadAuthorities(apiUrl);
    return tokens.accessToken;
  } catch {
    // Lỗi mạng cũng xoá phiên, vì không còn token nào dùng được.
    clearSession();
    return null;
  }
}
