import { useCallback, useEffect, useRef, useState } from "react";

/**
 * Tải trang tiếp theo khi cuộn tới cuối danh sách. Trả về ref để gắn vào một thẻ đặt cuối danh sách, thẻ lọt vào
 * tầm nhìn thì gọi `onLoadMore`. `rootMargin` 200px để bắt đầu tải trước khi tới đáy.
 * `isFetching` để không gọi lại khi trang trước còn đang tải.
 */
export function useInfiniteScroll({
  hasMore,
  isFetching,
  onLoadMore,
  rootMargin = "200px",
  revision,
}: {
  hasMore: boolean;
  isFetching: boolean;
  onLoadMore: () => void;
  rootMargin?: string;
  /** Đổi mỗi khi danh sách dài thêm mà không qua `isFetching`, để dựng lại observer. */
  revision?: unknown;
}) {
  // Giữ trong ref để observer không phải dựng lại mỗi lần một trong hai cờ đổi.
  const state = useRef({ hasMore, isFetching, onLoadMore });
  state.current = { hasMore, isFetching, onLoadMore };

  // Giữ thẻ trong state, không dùng ref: thẻ có thể gắn vào DOM sau khi effect chạy (danh sách trong popover),
  // với ref thì effect không chạy lại và thẻ không được theo dõi.
  const [node, setNode] = useState<HTMLDivElement | null>(null);
  const attach = useCallback((el: HTMLDivElement | null) => setNode(el), []);

  useEffect(() => {
    if (!node) return;

    const observer = new IntersectionObserver(
      (entries) => {
        const seen = entries.some((entry) => entry.isIntersecting);
        if (!seen) return;
        const { hasMore: more, isFetching: busy, onLoadMore: load } = state.current;
        if (more && !busy) load();
      },
      { rootMargin }
    );

    observer.observe(node);
    return () => observer.disconnect();
    // Dựng lại khi tải xong: thẻ vẫn nằm trong tầm nhìn thì observer cũ không báo nữa, observer mới sẽ báo và tải
    // tiếp.
  }, [node, rootMargin, hasMore, isFetching, revision]);

  return attach;
}

/**
 * Hiện thêm `step` dòng mỗi khi cuộn tới cuối, cho danh sách đã có đủ trong trình duyệt.
 * `reset()` khi đổi từ khoá hoặc bộ lọc, `reveal(n)` để chắc chắn dòng thứ n đã hiện.
 */
export function useShowMore(total: number, step: number) {
  const [count, setCount] = useState(step);
  const shown = Math.min(count, total);
  const hasMore = shown < total;
  const attach = useInfiniteScroll({ hasMore, isFetching: false, onLoadMore: () => setCount((c) => c + step), revision: shown });
  return {
    count: shown,
    hasMore,
    attach,
    reset: () => setCount(step),
    reveal: (n: number) => setCount(Math.max(step, Math.ceil(n / step) * step)),
  };
}
