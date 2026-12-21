import { cn } from "@/shared/lib/utils";

/**
 * Hiệu ứng nổi khi rê chuột lên dòng, dùng chung cho mọi bảng danh sách. Nhấc lên chứ không phóng to vì
 * phóng to làm chữ bị mờ. Bật giảm chuyển động thì chỉ đổi nền.
 */
export const LIFT_ROW = cn(
  "relative transition-[translate,box-shadow] duration-200 ease-[cubic-bezier(.2,.8,.2,1)]",
  "hover:z-[2] hover:-translate-y-0.5",
  "hover:shadow-[0_14px_30px_-12px_rgb(0_0_0/.28),0_0_0_1px_color-mix(in_srgb,var(--primary)_25%,transparent)]",
  "hover:[&>td]:!bg-[color-mix(in_srgb,var(--primary)_4%,var(--card))]",
  "motion-reduce:hover:translate-y-0 motion-reduce:hover:shadow-none",
);
