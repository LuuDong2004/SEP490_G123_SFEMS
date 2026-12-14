import { useState } from "react";

export type VoucherView = "work" | "document";

/**
 * Dạng xem của màn chi tiết phiếu, luôn mở ở dạng "Làm việc" và không lưu lại. `_name` không dùng, giữ cho
 * các chỗ gọi.
 */
// eslint-disable-next-line @typescript-eslint/no-unused-vars
export function useVoucherView(_name: string) {
  return useState<VoucherView>("work");
}
