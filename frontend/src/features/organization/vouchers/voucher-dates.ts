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

/** Kế hoạch mua sắm: trong năm học của kế hoạch hoặc năm học liền trước, không sau hôm nay. */
export function planDateIssue(value: unknown, year?: { name: string; startDate: string; endDate: string } | null): string | undefined {
  const s = String(value ?? "").slice(0, 10);
  if (!s) return undefined;
  if (!year) return recentDateIssue("Ngày lập", s);
  const from = `${Number(year.startDate.slice(0, 4)) - 1}${year.startDate.slice(4, 10)}`;
  const today = todayLocal();
  const until = year.endDate.slice(0, 10) > today ? today : year.endDate.slice(0, 10);
  const why = `kế hoạch năm học ${year.name.replace(/^năm học\s+/i, "")} lập trong năm học đó hoặc năm học liền trước, không sau hôm nay`;
  if (until < from) return `Chưa lập được: ngày lập sớm nhất là ${formatPlainDate(from)} — ${why}`;
  if (s < from || s > until) return `Ngày lập phải từ ${formatPlainDate(from)} đến ${formatPlainDate(until)} — ${why}`;
  return undefined;
}
