import { useResourceParams } from "@refinedev/core";

/* eslint-disable @typescript-eslint/no-explicit-any */

/**
 * Cột người dùng đã bật, tắt, lưu theo từng bảng ở localStorage. Chỉ lưu lựa chọn của người dùng,
 * không lưu cột do màn tự ẩn hiện.
 * Khoá lấy theo thứ tự: `meta.columnsKey`, `meta.exportResource`, resource của trang.
 */
export function useColumnsKey(table: { reactTable: { options: { meta?: unknown } } }): string {
  const { resource } = useResourceParams();
  const meta = table.reactTable.options.meta as { columnsKey?: string; exportResource?: string } | undefined;
  return `dth-columns:${meta?.columnsKey ?? meta?.exportResource ?? resource?.name ?? ""}`;
}

export function readColumnPrefs(key: string): Record<string, boolean> {
  try {
    const raw = window.localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as Record<string, boolean>) : {};
  } catch {
    return {};
  }
}

export function writeColumnPrefs(key: string, changes: Record<string, boolean>) {
  try {
    window.localStorage.setItem(key, JSON.stringify({ ...readColumnPrefs(key), ...changes }));
  } catch {
    // Không lưu được thì lựa chọn chỉ còn trong phiên này.
  }
}

/** Cột có nên hiện theo điều kiện của màn không, trừ khi người dùng đã tự tắt. */
export function autoVisible(key: string, columnId: string, wanted: boolean): boolean {
  return wanted && readColumnPrefs(key)[columnId] !== false;
}

