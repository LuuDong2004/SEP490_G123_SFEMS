import { useCallback, useEffect, useState, type SetStateAction } from "react";

/**
 * `useState` có lưu vào trình duyệt. `local` cho lựa chọn giữ lâu dài, `session` chỉ giữ trong tab này.
 * Trình duyệt chặn lưu thì chạy như `useState` thường. Khoá đổi thì đọc lại giá trị từ khoá mới.
 */
export function usePersistentState<T>(key: string, initial: T, where: "local" | "session" = "session") {
  const storage = () => (where === "local" ? window.localStorage : window.sessionStorage);
  const read = (k: string): T => {
    try {
      const raw = storage().getItem(k);
      return raw === null ? initial : (JSON.parse(raw) as T);
    } catch {
      return initial;
    }
  };
  const [state, setState] = useState<{ key: string; value: T }>(() => ({ key, value: read(key) }));
  let current = state;
  if (state.key !== key) {
    // Cập nhật ngay khi vẽ để lần vẽ này đã dùng giá trị của khoá mới.
    current = { key, value: read(key) };
    setState(current);
  }
  const setValue = useCallback(
    (next: SetStateAction<T>) =>
      setState((s) => ({ key: s.key, value: typeof next === "function" ? (next as (prev: T) => T)(s.value) : next })),
    [],
  );
  useEffect(() => {
    try {
      storage().setItem(current.key, JSON.stringify(current.value));
    } catch {
      // trình duyệt chặn lưu hoặc hết chỗ thì chỉ giữ trong state
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [current.key, current.value]);
  return [current.value, setValue] as const;
}
