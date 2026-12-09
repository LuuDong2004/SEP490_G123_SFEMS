import { formatPlainDate, todayLocal } from "@/shared/lib/format";

/**
 * Ngày lập của phiếu — khớp `VoucherDates` ở máy chủ. Không sau hôm nay đã có `dateRule="PAST_OR_TODAY"`; ở đây chặn
 * lùi quá xa (01/01/1951 trước đây vẫn lưu được, tester báo 29/11/2026). Giá trị `yyyy-MM-dd`.
 */
const oneYearAgo = () => {
  const t = todayLocal();
  return `${Number(t.slice(0, 4)) - 1}${t.slice(4)}`;
};

/** Lùi tối đa một năm so với hôm nay. `keep`: ngày đang lưu của phiếu nháp cũ — gửi lại đúng ngày đó thì không chặn. */
export function recentDateIssue(label: string, value: unknown, keep?: string | null): string | undefined {
  const s = String(value ?? "").slice(0, 10);
  if (!s || s === keep) return undefined;
  const from = oneYearAgo();
  return s < from ? `${label} không được trước ${formatPlainDate(from)} — chỉ ghi lùi tối đa một năm so với hôm nay` : undefined;
}

/** Kế hoạch mua sắm lập trong năm học của nó hoặc năm học liền trước — ngày lập do hệ thống đặt nên lỗi nằm ở năm học được chọn. */
export function planYearIssue(planDate: string, year?: { name: string; startDate: string; endDate: string } | null): string | undefined {
  const s = planDate.slice(0, 10);
  if (!s || !year) return undefined;
  const from = `${Number(year.startDate.slice(0, 4)) - 1}${year.startDate.slice(4, 10)}`;
  const until = year.endDate.slice(0, 10);
  return s < from || s > until
    ? `Ngày lập ${formatPlainDate(s)} không hợp với năm học này — kế hoạch lập trong năm học đó hoặc năm học liền trước (từ ${formatPlainDate(from)} đến ${formatPlainDate(until)})`
    : undefined;
}
