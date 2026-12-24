import { useEffect, useState } from "react";

/**
 * Chỉ đổi giá trị khi đứng yên `ms` mili giây. Dùng cho truy vấn nặng: bấm lướt qua nhiều tab thì chỉ tab
 * cuối gọi API.
 */
export function useSettled(value: string, ms = 250): string {
  const [settled, setSettled] = useState(value);
  useEffect(() => {
    if (value === settled) return;
    const id = setTimeout(() => setSettled(value), ms);
    return () => clearTimeout(id);
  }, [value, settled, ms]);
  return settled;
}
