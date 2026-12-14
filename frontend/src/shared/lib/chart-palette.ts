/**
 * Thứ tự màu của các loạt trong biểu đồ, gán cố định theo số thứ tự. Đã chọn để phân biệt được ở cả nền sáng
 * và nền tối. Tối đa 5 loạt, nhiều hơn thì gộp phần cuối vào "Khác".
 */
export const SERIES_COLORS = [
  "var(--chart-1)",
  "var(--chart-2)",
  "var(--chart-3)",
  "var(--chart-4)",
  "var(--chart-5)",
] as const;

/** Màu nhạt hơn của một loạt, dùng làm đầu sáng của dải gradient. */
export function seriesLight(color: string) {
  return `color-mix(in oklch, ${color} 62%, white)`;
}

/** Nền gradient cho các thanh HTML. */
export function seriesGradient(color: string, angle = 90) {
  return `linear-gradient(${angle}deg, ${color}, ${seriesLight(color)})`;
}

/** Màu thứ i cho một loạt. Quá 5 thì nơi gọi phải gộp "Khác" trước. */
export function seriesColor(i: number) {
  return SERIES_COLORS[Math.min(i, SERIES_COLORS.length - 1)];
}

/** Số đếm viết liền, không có dấu chấm hàng nghìn, vì "5.609" dễ đọc nhầm thành số thập phân. */
export const count = new Intl.NumberFormat("vi-VN", { useGrouping: false });
export const compactMoney = new Intl.NumberFormat("vi-VN", { notation: "compact", maximumFractionDigits: 1 });

const oneDecimal = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 1, useGrouping: false });

/** Số tiền rút gọn kèm chữ: "6,4 tỷ đ", "850 triệu đ". `compactMoney` ghi "6,4 T" nên dễ hiểu sai. */
export function shortMoney(value: number): string {
  const abs = Math.abs(value);
  if (abs >= 1e9) return `${oneDecimal.format(value / 1e9)} tỷ đ`;
  if (abs >= 1e6) return `${oneDecimal.format(value / 1e6)} triệu đ`;
  return `${count.format(value)} đ`;
}
