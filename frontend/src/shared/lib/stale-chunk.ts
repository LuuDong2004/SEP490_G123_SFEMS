/**
 * Tab mở từ trước một lần triển khai sẽ xin tệp JS cũ không còn trên server nên `import()` lỗi, phải tải lại
 * trang để lấy bản mới. Lần tải lại được ghi vào `sessionStorage`, trong 30 giây chỉ tải lại một lần để
 * không lặp vô tận.
 */
const KEY = "dth-stale-chunk-reload";
const WINDOW_MS = 30_000;

/** Tải lại trang nếu chưa vừa tải lại vì cùng lý do, trả `true` khi đang tải lại. */
export function reloadForStaleChunk(): boolean {
  try {
    const last = Number(sessionStorage.getItem(KEY) ?? 0);
    if (Date.now() - last < WINDOW_MS) return false;
    sessionStorage.setItem(KEY, String(Date.now()));
  } catch {
    // sessionStorage bị chặn thì vẫn tải lại.
  }
  window.location.reload();
  return true;
}
