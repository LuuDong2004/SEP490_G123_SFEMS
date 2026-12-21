import { kyInstance } from "@/shared/api/data";

/** Một lần xuất thực hiện trên trình duyệt: in, lưu PDF hoặc xuất CSV. */
export type ExportEvent = {
  /** Tên resource của màn đã xuất, ví dụ `equipment`. */
  resource: string;
  format: "PDF" | "CSV";
  /** Số dòng đã xuất, không biết thì bỏ trống. */
  rows?: number;
  /** Phạm vi, bộ lọc hoặc tiêu đề bản in. */
  detail?: string;
};

/** Hai lần báo trong khoảng này tính là một, vì có thể có hai `PrintSheet` cùng nghe một lần in. */
const DEDUPE_MS = 1500;
let last: { key: string; at: number } | null = null;

const clip = (s: string | undefined, max: number) => (s && s.length > max ? s.slice(0, max) : s);

/**
 * Ghi lần xuất vào nhật ký hoạt động (`POST /activity_logs/exports`). Xuất Excel đi qua backend nên đã tự ghi,
 * còn in PDF và CSV thì phải báo từ đây. Ghi lỗi thì bỏ qua, không chặn việc in hay tải tệp.
 */
export function logExport(event: ExportEvent) {
  const resource = event.resource.replace(/-/g, "_").replace(/[^a-z0-9_]/g, "").slice(0, 60) || "unknown";
  const key = `${resource}|${event.format}|${event.detail ?? ""}`;
  const now = Date.now();
  if (last && last.key === key && now - last.at < DEDUPE_MS) return;
  last = { key, at: now };
  void kyInstance
    .post("activity_logs/exports", {
      json: {
        resource,
        format: event.format,
        rows: event.rows,
        detail: clip(event.detail, 1000),
        path: clip(window.location.pathname + window.location.search, 500),
      },
    })
    .catch(() => undefined);
}

