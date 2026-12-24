import type { ReactNode } from "react";

/** Con số kèm đơn vị, ví dụ "627 thiết bị". Đơn vị nhỏ và mờ hơn số. */
export function WithUnit({ value, unit }: { value: ReactNode; unit: string }) {
  return (
    <>
      {value}
      <span className="text-muted-foreground ms-1.5 text-sm font-medium tracking-normal">{unit}</span>
    </>
  );
}
