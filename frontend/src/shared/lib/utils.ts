import { ClassValue, clsx } from "clsx";
import { extendTailwindMerge } from "tailwind-merge";

/**
 * Ghép các class, class sau đè class trước khi trùng nhóm. Class tự định nghĩa có tên bắt đầu giống Tailwind
 * phải khai nhóm riêng ở đây: `text-overline` không khai thì `tailwind-merge` coi như một màu chữ và bỏ mất
 * khi đi cùng `text-muted-foreground`.
 */
// Tham số kiểu để khai thêm tên nhóm mới, mặc định chỉ nhận các nhóm có sẵn của tailwind-merge.
const twMerge = extendTailwindMerge<"dth-type">({
  extend: {
    classGroups: {
      "dth-type": ["text-overline"],
    },
  },
});

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}
