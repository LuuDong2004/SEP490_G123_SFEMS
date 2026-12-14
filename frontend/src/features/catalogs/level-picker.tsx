import { useEffect } from "react";
import { useSearchParams } from "react-router";

/** Giá trị `?level=` của lựa chọn "Ngoài danh mục tối thiểu". */
export const OUTSIDE = "outside";

/**
 * Cấp học đang xem, lưu trên địa chỉ `?level=TH|THCS|THPT|outside`.
 * Thiếu cấp hoặc cấp tài khoản không thấy thì ghi lại thành `fallback`.
 */
export function useLevelParam(levels: { id: number; code: string }[], fallback: string | undefined) {
  const [params, setParams] = useSearchParams();
  const raw = params.get("level");
  const outside = raw === OUTSIDE;
  const level = outside ? undefined : levels.find((l) => l.code === raw);

  useEffect(() => {
    if (!levels.length || outside || level || !fallback) return;
    setParams((p) => {
      const next = new URLSearchParams(p);
      next.set("level", fallback);
      return next;
    }, { replace: true });
  }, [levels.length, outside, level, fallback, setParams]);

  return { outside, level };
}
