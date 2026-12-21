import type { AuthProvider } from "@refinedev/core";

import { currentPortal, portalBase, portalInPath } from "@/shared/api/portal";
import { API_URL } from "@/shared/api/constants";
import { connect, disconnect } from "@/shared/api/live";
import { queryClient } from "@/shared/api/query-client";
import {
  clearSession,
  getAccessToken,
  getAuthorities,
  getIdentity,
  getRefreshToken,
  homePath,
  lastSignedOutUser,
  loadAuthorities,
  refreshSession,
  revalidateAuthorities,
  saveSession,
  type Identity,
  type TokenPair,
} from "@/shared/api/session";

/**
 * Kiểm trang cũ `to` có phải của tài khoản vừa đăng nhập không: đường dẫn nội bộ, đúng cổng, và nếu tab vừa có người
 * rời phiên thì phải đúng người đó. Tab mới mở từ liên kết trong thư chưa có ai rời phiên nên vẫn về đúng trang.
 */
function sameOwner(to: string): boolean {
  if (!to.startsWith("/") || to.startsWith("//")) return false;
  const inPath = portalInPath(to);
  if (inPath && inPath !== currentPortal()) return false;
  const last = lastSignedOutUser();
  const now = getIdentity()?.username;
  return !last || (!!now && last.toLowerCase() === now.toLowerCase());
}

/**
 * Nối các API `/api/auth` vào Refine.
 * Dùng `fetch` thay cho ky dùng chung, vì ky tự gắn token và tự làm mới khi gặp 401.
 */

/** Dạng lỗi do `ApiExceptionHandler` trả về. */
type ApiError = {
  status?: number;
  message?: string;
  errors?: Record<string, string>;
};

async function readError(response: Response, fallback: string): Promise<ApiError> {
  try {
    return (await response.json()) as ApiError;
  } catch {
    // Không đọc được JSON khi proxy chặn hoặc backend không chạy.
    return { status: response.status, message: fallback };
  }
}

export const authProvider: AuthProvider = {
  async login({ username, password, code }) {
    try {
      const response = await fetch(`${API_URL}/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        // Màn đăng nhập dùng chung cho mọi loại tài khoản nên không gửi `area`.
        body: JSON.stringify({ username, password, code: code || undefined }),
      });

      if (!response.ok) {
        const error = await readError(response, "Đăng nhập không thành công");
        return {
          success: false,
          error: {
            // Mật khẩu đúng nhưng cần mã xác thực qua email. Form đăng nhập đọc tên lỗi này để hiện ô nhập mã.
            name: (error as { mfaRequired?: boolean }).mfaRequired ? "MfaRequired" : "Không đăng nhập được",
            // Backend dùng chung một câu cho mọi lần đăng nhập sai, hiện nguyên câu để không lộ lý do.
            message: error.message ?? "Tên đăng nhập hoặc mật khẩu không đúng",
          },
        };
      }

      saveSession((await response.json()) as TokenPair);

      // Token không chứa quyền nên phải tải riêng. Chờ xong mới vào, nếu không menu sẽ trống lúc đầu.
      if (!(await loadAuthorities(API_URL))) {
        clearSession();
        return {
          success: false,
          error: {
            name: "Không đăng nhập được",
            message: "Đã đăng nhập, nhưng không tải được quyền của bạn. Hãy thử lại.",
          },
        };
      }

      // Kênh live cần token nên chỉ mở được sau khi đăng nhập.
      connect();
      // Xoá dữ liệu của tài khoản đăng nhập trước trong cùng tab.
      queryClient.clear();
      // Tải lại trang để giao diện dựng theo cổng của tài khoản. Có `?to=` của đúng người này thì quay lại trang đó,
      // không thì về trang chủ theo vai (`homePath`).
      const to = new URLSearchParams(window.location.search).get("to");
      const target = to && sameOwner(to) ? to : homePath();
      window.location.replace(`${portalBase()}${target.replace(/^\/(admin|so|ubnd|school)(?=\/|$)/, "") || "/"}`);
      return { success: true };
    } catch {
      return {
        success: false,
        error: {
          name: "Không đăng nhập được",
          message: "Không kết nối được. Kiểm tra mạng rồi thử lại.",
        },
      };
    }
  },

  /** Đóng phiên ở backend rồi xoá phiên ở trình duyệt. Backend lỗi thì vẫn đăng xuất ở trình duyệt. */
  async logout() {
    const refreshToken = getRefreshToken();
    if (refreshToken) {
      try {
        await fetch(`${API_URL}/auth/logout`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ refreshToken }),
        });
      } catch {
        // Mất mạng hoặc backend không chạy thì bỏ qua, token sẽ tự hết hạn.
      }
    }

    // Ngắt kênh live trước khi xoá phiên, vì kết nối đang gắn với tài khoản vừa rời đi.
    disconnect();
    clearSession();
    // Tải lại ở gốc, không mang địa chỉ cũ, để người đăng nhập sau vào đúng trang chủ của họ.
    window.location.replace("/");
    return { success: true };
  },

  /**
   * Kiểm phiên trước khi vẽ giao diện. Access token hết hạn mà refresh token còn thì làm mới, không bắt đăng
   * nhập lại. Hàm này cũng bảo đảm quyền đã được tải, nhờ vậy `can` trả lời được ngay mà không cần gọi API.
   */
  async check() {
    const signedIn =
      Boolean(getAccessToken()) ||
      (Boolean(getRefreshToken()) && Boolean(await refreshSession(API_URL)));

    if (signedIn) {
      // Chỉ gọi backend một lần mỗi lần tải trang, sau đó đọc bộ nhớ đệm, vì Refine gọi `check` mỗi khi cửa sổ
      // được focus. Không được chấp nhận danh sách quyền rỗng, vì khi đó mọi menu và nút đều bị ẩn.
      const authorities = await revalidateAuthorities(API_URL);
      if (authorities) {
        // Mở lại kênh live sau khi tải lại trang, gọi nhiều lần không sao.
        connect();
        return { authenticated: true };
      }
    }

    clearSession();
    return {
      authenticated: false,
      redirectTo: "/login",
      logout: true,
    };
  },

  /**
   * Xử lý lỗi của các yêu cầu dữ liệu. Gặp 401 ở đây nghĩa là `data.ts` đã thử làm mới token mà không được,
   * nên đăng xuất. 403 chỉ là thiếu quyền nên không đăng xuất.
   */
  async onError(error) {
    if (error?.statusCode === 401 || error?.status === 401) {
      disconnect();
      clearSession();
      return { logout: true, redirectTo: "/login", error };
    }
    return {};
  },

  /** Người đang đăng nhập, đọc từ bộ nhớ đệm. */
  async getIdentity(): Promise<Identity | null> {
    return getIdentity();
  },

  /** Danh sách mã quyền, đọc từ bộ nhớ đệm do `check` nạp. */
  async getPermissions(): Promise<string[]> {
    return getAuthorities()?.permissions ?? [];
  },
};
