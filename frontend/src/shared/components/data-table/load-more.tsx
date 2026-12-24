/**
 * Điểm canh ở cuối danh sách cuộn, gắn `attach` của `useInfiniteScroll` hoặc `useShowMore`. Lọt vào tầm nhìn
 * là tải thêm. Đặt ngay sau bảng, trong khung cuộn.
 */
export function LoadMore({ attach, hasMore, loading }: { attach: (el: HTMLDivElement | null) => void; hasMore: boolean; loading?: boolean }) {
  if (!hasMore) return null;
  return (
    <div ref={attach} className="text-muted-foreground py-3 text-center text-xs">
      {loading ? "Đang tải thêm…" : "Cuộn để xem thêm"}
    </div>
  );
}
