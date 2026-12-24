import { formatPlainDate, todayLocal } from "@/shared/lib/format";

/** Ngày xa nhất được chọn cho ngày lập phiếu, cùng luật `VoucherDates` ở backend. Giá trị dạng `yyyy-MM-dd`. */
const oneYearAgo = () => {
  const t = todayLocal();
  return `${Number(t.slice(0, 4)) - 1}${t.slice(4)}`;
};

/**
 * Ngày lập lùi tối đa một năm so với hôm nay. `keep` là ngày đang lưu của phiếu nháp cũ, gửi lại đúng ngày đó thì
 * không chặn.
 */
export function recentDateIssue(label: string, value: unknown, keep?: string | null): string | undefined {
  const s = String(value ?? "").slice(0, 10);
  if (!s || s === keep) return undefined;
  const from = oneYearAgo();
  return s < from ? `${label} không được trước ${formatPlainDate(from)} — chỉ ghi lùi tối đa một năm so với hôm nay` : undefined;
}

/**
 * Kế hoạch mua sắm phải lập trong năm học của nó hoặc năm học liền trước. Ngày lập do hệ thống đặt nên lỗi báo ở ô
 * năm học.
 */
export function planYearIssue(planDate: string, year?: { name: string; startDate: string; endDate: string } | null): string | undefined {
  const s = planDate.slice(0, 10);
  if (!s || !year) return undefined;
  const from = `${Number(year.startDate.slice(0, 4)) - 1}${year.startDate.slice(4, 10)}`;
  const until = year.endDate.slice(0, 10);
  return s < from || s > until
    ? `Ngày lập ${formatPlainDate(s)} không hợp với năm học này — kế hoạch lập trong năm học đó hoặc năm học liền trước (từ ${formatPlainDate(from)} đến ${formatPlainDate(until)})`
    : undefined;
}
