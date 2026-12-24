import { useEffect, useRef, useState, type ReactNode } from "react";

import { DataTablePagination } from "@/shared/components/data-table/data-table-pagination";
import { usePersistentState } from "@/shared/hooks/use-persistent-state";

/** Cỡ trang nhỏ nhất của ô chọn. Từ số dòng này trở xuống thì không cần phân trang. */
const SMALLEST_PAGE = 10;

/**
 * Chia trang một danh sách đã tải đủ về trình duyệt.
 * - `resetKey`: đổi ô tìm hoặc bộ lọc thì về trang đầu.
 * - `boxRef`: gắn vào khung cuộn của bảng, lật trang thì về đầu khung.
 * - `pager`: thanh lật trang, đặt ngoài khung cuộn. Danh sách ngắn thì không có.
 * - `pageOf(index)`, `setPage`: lật tới trang chứa phần tử thứ `index`.
 */
export function usePagedRows<T>(rows: T[], { resetKey = "", sizeKey, pageSizeLabel, defaultSize = 20 }: {
  resetKey?: string;
  /** Khoá lưu số dòng mỗi trang của màn này. */
  sizeKey: string;
  pageSizeLabel?: string;
  /** Số phần tử mỗi trang lúc chưa chọn. Phần tử là nhóm nhiều dòng thì để nhỏ hơn 20. */
  defaultSize?: number;
}) {
  const [page, setPage] = useState(1);
  const [size, setSize] = usePersistentState<number>(`${sizeKey}.pageSize`, defaultSize, "local");
  useEffect(() => setPage(1), [resetKey, size]);
  const pageCount = Math.max(1, Math.ceil(rows.length / size));
  const current = Math.min(page, pageCount);
  const boxRef = useRef<HTMLDivElement>(null);
  // Cần ngoặc nhọn: trình duyệt mới cho `scrollTo` trả về Promise mà effect không được trả về giá trị đó.
  useEffect(() => {
    boxRef.current?.scrollTo({ top: 0 });
  }, [current]);
  // `defaultSize` nhỏ hơn cỡ nhỏ nhất thì vẫn phải có thanh lật khi quá một trang.
  const pager: ReactNode = rows.length > Math.min(SMALLEST_PAGE, size) ? (
    <div className="shrink-0 border-t px-3 py-1.5" data-print="hide">
      <DataTablePagination currentPage={current} pageCount={pageCount} setCurrentPage={setPage} pageSize={size} setPageSize={setSize}
        total={rows.length} pageSizeLabel={pageSizeLabel} />
    </div>
  ) : null;
  return {
    visible: rows.slice((current - 1) * size, current * size),
    pager,
    boxRef,
    setPage,
    pageOf: (index: number) => Math.floor(index / size) + 1,
  };
}
