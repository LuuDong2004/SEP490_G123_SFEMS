import { formatPlainDate } from "@/shared/lib/format";
import { VOUCHER_ROUTES } from "@/domains/equipment/types";
import type { ReportColumnType } from "@/domains/report/types";

/* eslint-disable @typescript-eslint/no-explicit-any */

const number = new Intl.NumberFormat("vi-VN", { useGrouping: false });
// Số đếm, số lượng không có dấu ngăn nghìn, tiền thì có.
const money = new Intl.NumberFormat("vi-VN");

export function format(value: string | number | null | undefined, type: ReportColumnType) {
  if (value == null || value === "") return "";
  if (type === "money") return money.format(Number(value));
  if (type === "number") return number.format(Number(value));
  if (type === "date") return formatPlainDate(String(value));
  return String(value);
}

export const numeric = (t: ReportColumnType) => t === "number" || t === "money";

/** Bộ lọc theo cột của từng báo cáo, lọc trên các dòng đã tải. Xuất Excel vẫn ra đủ các dòng. */
export const REPORT_FILTERS: Record<string, { key: string; label: string }[]> = {
  "room-standard": [
    { key: "subject", label: "môn" },
    { key: "room_type", label: "loại phòng" },
    { key: "verdict", label: "kết luận" },
  ],
};

/**
 * Hành động khi bấm một dòng: mở hồ sơ thiết bị, phòng, hoặc xem đánh giá chuẩn CSVC của một trường.
 * Id là khoá ẩn của dòng, không có trong `columns` và không ra Excel.
 */
export type RowAction =
  | { to: string; title: string }
  | { standard: { id: number; name: string }; title: string };

export function rowAction(report: string, row: Record<string, any>): RowAction | null {
  // Mở bản đánh giá chi tiết của trường.
  if (report === "facility-standard" && row.school_id != null)
    return { standard: { id: Number(row.school_id), name: String(row.name ?? "") }, title: "Xem đánh giá chi tiết" };
  if (row.room_id != null) return { to: `/rooms/show/${row.room_id}`, title: "Mở hồ sơ phòng" };
  if (row.equipment_id != null) return { to: `/equipment/show/${row.equipment_id}`, title: "Mở hồ sơ thiết bị" };
  return null;
}

/**
 * Đường dẫn tới phiếu của dòng lịch sử: `equipment_intakes` ra `/equipment-intakes/show/1`. Loại phiếu không có màn
 * thì trả null.
 */
export function voucherLink(row: Record<string, any>): string | null {
  const route = row.voucher_resource ? VOUCHER_ROUTES[String(row.voucher_resource)] : undefined;
  if (!route || row.voucher_id == null) return null;
  return `${route}/show/${row.voucher_id}`;
}
