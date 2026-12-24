import type { CSSProperties } from "react";

/**
 * Bảng màu cho dữ liệu của màn Thiết bị. Mỗi môn học, loại thiết bị gắn cố định một màu (băm theo tên) để cột trái
 * và bảng giống nhau.
 */
const HUES = [250, 165, 60, 300, 15, 200, 135, 35, 275, 340];

export function hueOf(name: string | null | undefined): number {
  if (!name) return 250;
  let h = 0;
  for (const ch of name) h = (h * 31 + ch.codePointAt(0)!) >>> 0;
  return HUES[h % HUES.length];
}

/** Màu đậm của một sắc, dùng cho biểu tượng, chấm. */
export const hueColor = (h: number) => `oklch(0.62 0.13 ${h})`;

/** Nhãn nhạt theo sắc. Màu pha với màu chữ chính nên dùng được ở cả chế độ sáng và tối. */
export const hueChip = (h: number): CSSProperties => ({
  background: `color-mix(in oklch, ${hueColor(h)} 14%, transparent)`,
  color: `color-mix(in oklch, ${hueColor(h)} 70%, var(--foreground))`,
});

/** Màu của từng cột số lượng theo trạng thái. */
const TEAL = "text-[color:color-mix(in_oklch,var(--chart-4)_75%,var(--foreground))]";

/** `text`: màu số trong ô. `head`: màu chữ tiêu đề cột. */
export const QTY_TONE: Record<string, { text: string; head: string }> = {
  total: { text: "text-foreground font-semibold", head: "text-foreground" },
  usable: { text: "text-success-text font-semibold", head: "text-success-text" },
  required: { text: "text-foreground font-medium", head: "text-foreground" },
  shortage: { text: "text-destructive-text font-semibold", head: "text-destructive-text" },
  in_use: { text: "text-info-text font-medium", head: "text-info-text" },
  in_stock: { text: `${TEAL} font-medium`, head: `${TEAL}` },
  missing: { text: "text-destructive-text font-medium", head: "text-destructive-text" },
};
