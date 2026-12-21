import type { DataProvider } from "@refinedev/core";
import { createSimpleRestDataProvider } from "@refinedev/rest/simple-rest";
import { toast } from "sonner";

import { API_URL } from "@/shared/api/constants";
import { withPortal } from "@/shared/api/portal";
import {
  AUTH_VERSION_HEADER,
  clearSession,
  getAccessToken,
  getIdentity,
  reconcileAuthVersion,
  refreshSession,
  saveIdentity,
} from "@/shared/api/session";

/** Data provider REST của Refine. Token được gắn vào mọi yêu cầu ở các hook của ky bên dưới. */
const SIGNAL_HEADER = "X-Client-Signal";
const signals = new Map<string, AbortSignal>();
let signalSeq = 0;

/** Số lần tự gửi lại khi backend trả 429. */
const MAX_THROTTLE_RETRIES = 3;

function sleep(ms: number, signal: AbortSignal) {
  return new Promise<void>((resolve) => {
    const id = setTimeout(resolve, ms);
    signal.addEventListener("abort", () => { clearTimeout(id); resolve(); }, { once: true });
  });
}

let lastThrottleWarning = 0;

function warnThrottled() {
  if (Date.now() - lastThrottleWarning < 30_000) return;
  lastThrottleWarning = Date.now();
  toast.warning("Thao tác quá nhanh, vui lòng chậm lại", {
    id: "request-throttle",
    description: "Hệ thống đang xử lý các yêu cầu trước, sẽ tự tải lại sau giây lát.",
  });
}

/**
 * `fetch` theo cổng: đổi `/api/equipment` thành `/api/school/equipment` ngay trước khi gửi.
 * Mọi lời gọi API đều đi qua đây nên màn hình không cần biết đang ở cổng nào.
 */
export async function portalFetch(input: Request | string | URL, init?: RequestInit): Promise<Response> {
  if (!(input instanceof Request)) return fetch(withPortal(String(input)), init);
  const url = withPortal(input.url);
  if (url === input.url) return fetch(input, init);
  const body = input.method === "GET" || input.method === "HEAD" ? undefined : await input.clone().arrayBuffer();
  const moved = new Request(url, {
    method: input.method,
    headers: input.headers,
    body,
    signal: input.signal,
    credentials: input.credentials,
    redirect: input.redirect,
  });
  return fetch(moved, init);
}

const base = createSimpleRestDataProvider({
  apiURL: API_URL,
  kyOptions: {
    fetch: portalFetch,
    // Tắt gửi lại của ky. Gửi lại khi 401 sẽ chồng với việc làm mới token, gửi lại khi 409 hoặc 422
    // thì lặp lệnh ghi đã bị từ chối.
    retry: 0,
    // Mặc định của ky là 10 giây, không đủ cho các truy vấn tổng hợp toàn ngành. Tải tệp dùng `DOWNLOAD_TIMEOUT`.
    timeout: 60_000,
    hooks: {
      beforeRequest: [
        (request) => {
          const accessToken = getAccessToken();
          if (accessToken) {
            request.headers.set("Authorization", `Bearer ${accessToken}`);
          }
        },
        /**
         * Gắn tín hiệu huỷ của react-query vào yêu cầu đọc, để rời màn thì yêu cầu cũ dừng ngay.
         * `@refinedev/rest` không chuyển `signal` cho ky nên `withSignal` gửi qua một header tạm.
         */
        (request) => {
          const id = request.headers.get(SIGNAL_HEADER);
          if (!id) return;
          const signal = signals.get(id);
          const headers = new Headers(request.headers);
          headers.delete(SIGNAL_HEADER);
          if (request.method !== "GET" && request.method !== "HEAD") {
            return new Request(request, { headers });
          }
          return new Request(request, { headers, signal: signal ? AbortSignal.any([request.signal, signal]) : request.signal });
        },
        /**
         * Bỏ `Content-Type: application/json` khi gửi tệp để trình duyệt tự ghi `multipart/form-data`,
         * nếu không backend trả 415.
         * Phải đứng cuối vì ky dừng ở hook đầu tiên trả về Request, đứng trước thì tệp gửi đi thiếu token.
         */
        (request, options) => {
          if (!(options.body instanceof FormData)) return;
          const headers = new Headers(request.headers);
          headers.delete("Content-Type");
          return new Request(request.url, { method: request.method, headers, body: options.body, signal: request.signal });
        },
      ],
      afterResponse: [
        /**
         * Access token hết hạn (401) thì làm mới token rồi gửi lại một lần. Làm mới không được thì trả
         * nguyên lỗi 401 để `authProvider.onError` đăng xuất. Lỗi 403 là thiếu quyền nên không gửi lại.
         */
        async (request, _options, response) => {
          if (response.status !== 401) {
            return response;
          }

          // Nhiều yêu cầu cùng gặp 401 thì dùng chung một lần làm mới.
          const accessToken = await refreshSession(API_URL);
          if (!accessToken) {
            clearSession();
            return response;
          }

          // Tạo Request mới vì bản cũ còn token hết hạn.
          const retried = request.clone();
          retried.headers.set("Authorization", `Bearer ${accessToken}`);
          return portalFetch(retried);
        },

        /**
         * Backend trả 429 thì đợi theo `Retry-After` rồi gửi lại, tối đa ba lần. Gửi lại lệnh ghi vẫn an toàn
         * vì yêu cầu bị trả 429 chưa được xử lý.
         */
        async (request, _options, response) => {
          if (response.status !== 429) return response;
          let next = response;
          for (let n = 0; next.status === 429 && n < MAX_THROTTLE_RETRIES && !request.signal.aborted; n++) {
            // Lần đầu đợi lặng lẽ, từ lần thứ hai mới báo cho người dùng.
            if (n > 0) warnThrottled();
            const seconds = Number(next.headers.get("Retry-After")) || 1;
            await sleep(Math.min(seconds, 10) * 1000 + Math.random() * 300, request.signal);
            if (request.signal.aborted) break;
            // Phần thân của yêu cầu chỉ đọc được một lần nên mỗi lần gửi phải dùng một bản sao.
            next = await portalFetch(request.clone());
          }
          return next;
        },

        /**
         * Backend trả 403 `adminBlock: "mfa"` khi quản trị viên chưa bật xác thực qua email.
         * Ghi lại vào danh tính rồi tải lại trang, khi đó chỉ còn màn bật xác thực.
         */
        async (_request, _options, response) => {
          if (response.status !== 403) return response;
          const body = (await response.clone().json().catch(() => null)) as { adminBlock?: string } | null;
          const identity = getIdentity();
          if (body?.adminBlock === "mfa" && identity && !identity.mfaSetupRequired) {
            saveIdentity({ ...identity, mfaSetupRequired: true });
            window.location.reload();
          }
          return response;
        },

        /**
         * So `X-Auth-Version` trong mỗi phản hồi với bản đang lưu để biết quyền của tài khoản đã đổi chưa.
         * Không cần chờ, vì chỉ để cập nhật menu.
         */
        async (_request, _options, response) => {
          reconcileAuthVersion(response.headers.get(AUTH_VERSION_HEADER), API_URL);
          return response;
        },

        /**
         * Đổi phản hồi lỗi thành lỗi ném ra theo dạng `HttpError` của Refine. `@refinedev/rest` không kiểm
         * `response.ok` trong `getList` và `getOne`, nên thiếu hook này thì màn hình nhận nội dung lỗi như
         * dữ liệu và bị hỏng. Phải đứng cuối, sau bước gửi lại khi 401 và bước đọc `X-Auth-Version`.
         */
        async (_request, _options, response) => {
          if (response.ok) {
            return response;
          }

          // Đọc từ bản sao để nơi bắt lỗi vẫn đọc được nội dung. Proxy có thể trả về nội dung không phải JSON.
          const body = (await response
            .clone()
            .json()
            .catch(() => null)) as {
            message?: string;
            errors?: Record<string, string>;
          } | null;

          throw {
            message:
              body?.message || response.statusText || "Yêu cầu không thành công",
            statusCode: response.status,
            errors: body?.errors,
          };
        },
      ],
    },
  },
});

/** Thời hạn cho một lần tải tệp (xuất Excel, tệp đính kèm). */
export const DOWNLOAD_TIMEOUT = 180_000;

type ReadParams = { meta?: { headers?: Record<string, string>; queryContext?: { signal?: AbortSignal } } & Record<string, unknown> };

/** Chuyển tín hiệu huỷ của react-query (`meta.queryContext.signal`) xuống ky qua header tạm `X-Client-Signal`. */
// eslint-disable-next-line @typescript-eslint/no-explicit-any -- giữ nguyên chữ ký generic của từng hàm Refine
function withSignal<F extends (params: any) => Promise<unknown>>(run: F): F {
  return (async (params: Parameters<F>[0]) => {
    const meta = (params as ReadParams).meta;
    const signal = meta?.queryContext?.signal;
    if (!signal) return run(params);
    const id = String(++signalSeq);
    signals.set(id, signal);
    try {
      return await run({ ...params, meta: { ...meta, headers: { ...meta?.headers, [SIGNAL_HEADER]: id } } });
    } finally {
      signals.delete(id);
    }
  }) as F;
}

export const kyInstance = base.kyInstance;

type CustomParams = { method: string; headers?: Record<string, string> };

/**
 * Khai `Content-Type: application/json` cho lệnh `custom` có thân. `@refinedev/rest` không khai nên trình duyệt ghi
 * `text/plain` và Spring trả 415. Nơi gọi đã khai thì giữ nguyên.
 */
// eslint-disable-next-line @typescript-eslint/no-explicit-any -- giữ nguyên chữ ký generic của hàm Refine
function withJsonBody<F extends (params: any) => Promise<unknown>>(run: F): F {
  return (async (params: Parameters<F>[0]) => {
    const p = params as CustomParams;
    if (!["post", "put", "patch"].includes(p.method)) return run(params);
    const declared = Object.keys(p.headers ?? {}).some((k) => k.toLowerCase() === "content-type");
    return run(declared ? params : { ...params, headers: { ...p.headers, "Content-Type": "application/json" } });
  }) as F;
}

/** Data provider của Refine, các lệnh đọc có tín hiệu huỷ khi rời màn. */
export const dataProvider = {
  ...base.dataProvider,
  getList: withSignal(base.dataProvider.getList),
  getOne: withSignal(base.dataProvider.getOne),
  getMany: base.dataProvider.getMany && withSignal(base.dataProvider.getMany),
  custom: base.dataProvider.custom && withSignal(withJsonBody(base.dataProvider.custom)),
} as DataProvider;
