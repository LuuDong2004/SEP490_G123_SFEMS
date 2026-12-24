import { useList } from "@refinedev/core";
import { useEffect, useMemo, useSyncExternalStore } from "react";
import { useSearchParams } from "react-router";

import type { SchoolYearOption } from "@/domains/school-year/types";

/**
 * Năm học đang chọn của cả hệ thống, chọn ở đầu trang. Mọi màn theo năm đọc từ đây. Chưa chọn thì là năm
 * hiện tại của danh mục. Lưu trong sessionStorage nên tab mới sẽ về năm hiện tại. Liên kết có `?year=` thì
 * đặt năm đó.
 */
const KEY = "sfems.schoolYear";
const listeners = new Set<() => void>();

function read(): number | null {
  try {
    const raw = window.sessionStorage.getItem(KEY);
    return raw ? Number(raw) || null : null;
  } catch {
    return null;
  }
}

let chosen: number | null = read();

function write(id: number | null) {
  if (id === chosen) return;
  chosen = id;
  try {
    if (id == null) window.sessionStorage.removeItem(KEY);
    else window.sessionStorage.setItem(KEY, String(id));
  } catch {
    // trình duyệt chặn lưu thì chỉ giữ trong bộ nhớ
  }
  listeners.forEach((l) => l());
}

const subscribe = (l: () => void) => {
  listeners.add(l);
  return () => listeners.delete(l);
};

/** Tên ngắn của năm học: "2026–2027". Lấy cặp năm trong tên trước rồi mới tới mã, vì mã có thể là "NH006". */
export const yearLabel = (y: { code?: string | null; name?: string | null } | null | undefined) => {
  if (!y) return "";
  const span = /(\d{4})\s*[-–]\s*(\d{4})/.exec(`${y.name ?? ""} ${y.code ?? ""}`);
  return span ? `${span[1]}–${span[2]}` : (y.name ?? y.code ?? "");
};

/** Mọi năm học của danh mục, mới nhất trước. */
export function useSchoolYears() {
  const { result, query } = useList<SchoolYearOption>({
    resource: "school_years",
    pagination: { pageSize: 100 },
    sorters: [{ field: "sortOrder", order: "asc" }],
  });
  const years = useMemo(() => [...(result?.data ?? [])].sort((a, b) => b.startDate.localeCompare(a.startDate)), [result]);
  return { years, current: years.find((y) => y.current) ?? null, loading: query.isLoading };
}

/**
 * Năm học đang chọn: `id`, `year` (bản ghi), `setId` (đổi cho cả hệ thống), `past` (năm đã qua,
 * các màn nhập liệu nên chuyển sang chỉ xem).
 */
export function useSchoolYear() {
  const { years, current, loading } = useSchoolYears();
  const picked = useSyncExternalStore(subscribe, () => chosen, () => null);
  // Năm đã chọn không còn trong danh mục thì về năm hiện tại.
  const valid = picked != null && (loading || years.some((y) => y.id === picked)) ? picked : null;
  const id = valid ?? current?.id ?? null;
  const year = years.find((y) => y.id === id) ?? null;
  const setId = (next: number | null) => write(next != null && current && next === current.id ? null : next);
  return { id, setId, year, years, current, loading, past: !!year && !!current && year.startDate < current.startDate };
}

/** Liên kết có `?year=` thì đặt năm đó rồi bỏ tham số khỏi địa chỉ. Gọi một lần ở khung ứng dụng. */
export function useYearFromUrl() {
  const [params, setParams] = useSearchParams();
  const fromUrl = Number(params.get("year")) || null;
  useEffect(() => {
    if (fromUrl == null) return;
    write(fromUrl);
    setParams((p) => {
      const n = new URLSearchParams(p);
      n.delete("year");
      return n;
    }, { replace: true });
  }, [fromUrl, setParams]);
}

