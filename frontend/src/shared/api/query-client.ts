import { keepPreviousData, QueryClient } from "@tanstack/react-query";

/** Mã HTTP của lỗi, từ data provider của Refine (`statusCode`) hoặc từ ky (`response.status`). */
function statusOf(error: unknown): number | undefined {
  const e = error as { statusCode?: unknown; status?: unknown; response?: { status?: unknown } } | null;
  const s = e?.statusCode ?? e?.response?.status ?? e?.status;
  return typeof s === "number" ? s : undefined;
}

/**
 * Bộ nhớ đệm truy vấn của cả ứng dụng, `App.tsx` truyền cho `<Refine>` và `authProvider.login` xoá khi đổi
 * người. Truyền instance riêng thì Refine không áp mặc định của nó, nên phải khai lại `refetchOnWindowFocus`
 * và `placeholderData`. Lỗi 4xx không thử lại, lỗi mạng và 5xx thử lại một lần.
 */
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      refetchOnWindowFocus: false,
      placeholderData: keepPreviousData,
      staleTime: 10_000,
      retry: (failureCount, error) => {
        const status = statusOf(error);
        if (status !== undefined && status >= 400 && status < 500) return false;
        return failureCount < 1;
      },
    },
    // Gửi lệnh ghi luôn kể cả khi mất mạng để báo lỗi ngay, không treo nút Đang lưu.
    mutations: { networkMode: "always" },
  },
});

/** Truy vấn xác thực luôn chạy lại, vì `authProvider.check` là nơi làm mới access token hết hạn. */
queryClient.setQueryDefaults(["auth"], { staleTime: 0 });
