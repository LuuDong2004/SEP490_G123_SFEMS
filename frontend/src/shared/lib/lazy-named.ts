import { lazy, type ComponentType, type LazyExoticComponent } from "react";

import { reloadForStaleChunk } from "./stale-chunk";

/**
 * `React.lazy` cho một export có tên: `lazyNamed(() => import("./users/list"), "UserList")`. Dùng ở
 * `index.ts` của feature để mỗi màn là một chunk riêng, chỉ tải khi mở. Nơi vẽ phải nằm dưới một
 * `<Suspense>`. Tải chunk lỗi (tab cũ sau một lần triển khai) thì tải lại trang, xem `stale-chunk.ts`.
 */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
export function lazyNamed<M extends Record<K, ComponentType<any>>, K extends keyof M>(
  load: () => Promise<M>,
  name: K,
): LazyExoticComponent<M[K]> {
  return lazy(() =>
    load().then(
      (m) => ({ default: m[name] }),
      (error: unknown) => {
        // Đang tải lại trang nên trả promise không bao giờ xong, để Suspense giữ màn chờ.
        if (reloadForStaleChunk()) return new Promise<never>(() => {});
        throw error;
      },
    ),
  );
}
