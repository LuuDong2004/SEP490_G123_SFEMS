import { withoutDemoTag } from "@/shared/lib/format";
import {
  ASSET_STATUS_LABELS,
  EQUIPMENT_HISTORY_ACTION_LABELS,
  type EquipmentHistoryRow,
} from "@/domains/equipment/types";

/**
 * Một mục trên dòng thời gian của lịch sử thiết bị. `repeat = false`: các dòng của cùng một phiếu, mới trước.
 * `repeat = true`: nhiều lần giống nhau liên tiếp, mỗi dòng một phiếu khác, hiện "N lần".
 */
export type HistoryEntryData = { rows: EquipmentHistoryRow[]; repeat: boolean };

/**
 * Gộp lịch sử (đã sắp mới trước) thành các mục:
 * 1. Mọi dòng của cùng một phiếu thành một mục, đứng ở mốc mới nhất của phiếu. Dòng không gắn phiếu đứng riêng.
 * 2. Các mục một dòng giống nhau và liền nhau gộp tiếp thành "N lần".
 */
export function buildEntries(rows: EquipmentHistoryRow[]): HistoryEntryData[] {
  const byVoucher = new Map<string, EquipmentHistoryRow[]>();
  const groups: EquipmentHistoryRow[][] = [];
  for (const r of rows) {
    const key = r.voucherResource && r.voucherId != null ? `${r.voucherResource}:${r.voucherId}` : null;
    const existing = key ? byVoucher.get(key) : undefined;
    if (existing) {
      existing.push(r);
      continue;
    }
    const group = [r];
    if (key) byVoucher.set(key, group);
    groups.push(group);
  }

  const same = (a: EquipmentHistoryRow, b: EquipmentHistoryRow) =>
    [a.action, a.field, a.fromValue, a.toValue, a.note].join("|") === [b.action, b.field, b.fromValue, b.toValue, b.note].join("|");
  const out: HistoryEntryData[] = [];
  for (const group of groups) {
    const last = out[out.length - 1];
    if (group.length === 1 && last && (last.repeat || last.rows.length === 1) && same(last.rows[0], group[0])) {
      last.rows.push(group[0]);
      last.repeat = true;
    } else {
      out.push({ rows: group, repeat: false });
    }
  }
  return out;
}

/** Thứ tự các trường trong một mục, trường không có ở đây xếp cuối. */
const FIELD_ORDER = ["status", "condition", "room", "manager", "school", "code"];

/**
 * Mỗi trường đã đổi trong phiếu thành một chuỗi giá trị theo thời gian: "Trong kho → Đang sử dụng → Mất".
 * `asc` là các dòng cũ trước. Giá trị đầu "—" nghĩa là trước đó để trống.
 */
export function fieldChains(asc: EquipmentHistoryRow[]): { field: string; values: string[] }[] {
  const chains = new Map<string, string[]>();
  for (const r of asc) {
    if (!r.field) continue;
    let values = chains.get(r.field);
    if (!values) {
      values = [r.fromValue ?? "—"];
      chains.set(r.field, values);
    }
    const next = r.toValue ?? "—";
    if (values[values.length - 1] !== next) values.push(next);
  }
  const rank = (field: string) => {
    const i = FIELD_ORDER.indexOf(field);
    return i < 0 ? FIELD_ORDER.length : i;
  };
  return [...chains].map(([field, values]) => ({ field, values })).sort((a, b) => rank(a.field) - rank(b.field));
}

/**
 * Một bước của phiếu: các dòng cùng việc, cùng người làm, cách nhau dưới một phút, vì một lần bấm có thể ghi nhiều
 * trường.
 */
export type Step = { at: string; actor: string; action: string; notes: string[] };

export function stepsOf(asc: EquipmentHistoryRow[]): Step[] {
  const steps: Step[] = [];
  let startedAt = 0;
  for (const r of asc) {
    const at = new Date(r.createdAt).getTime();
    const actor = r.actorName ?? "Hệ thống";
    const last = steps[steps.length - 1];
    if (last && last.actor === actor && last.action === r.action && at - startedAt < 60_000) {
      last.at = r.createdAt;
      if (r.note && !last.notes.includes(r.note)) last.notes.push(r.note);
    } else {
      steps.push({ at: r.createdAt, actor, action: r.action, notes: r.note ? [r.note] : [] });
      startedAt = at;
    }
  }
  return steps;
}

/** Tên một bước: phần đầu của ghi chú, không có thì tên việc. */
function stepLabel(step: Step): string {
  const note = step.notes[0];
  return note ? note.split(/ — |; /)[0] : (EQUIPMENT_HISTORY_ACTION_LABELS[step.action] ?? step.action);
}

/** Các nhóm của nút lọc, theo việc của mục. */
export type HistoryGroupKey = "GHI_TANG" | "KIEM_KE" | "CAP_NHAT";

export const HISTORY_GROUP_LABELS: Record<HistoryGroupKey, string> = {
  GHI_TANG: "Ghi tăng",
  KIEM_KE: "Kiểm kê",
  CAP_NHAT: "Cập nhật hồ sơ",
};

/** Nhóm của một mục, theo việc của dòng mới nhất. */
export function entryGroup(entry: HistoryEntryData): HistoryGroupKey | null {
  const action = entry.rows[0].action;
  return action in HISTORY_GROUP_LABELS ? (action as HistoryGroupKey) : null;
}

/** Khoá và nhãn tháng của một mốc, ví dụ "Tháng 10 / 2026". */
export function monthOf(iso: string): { key: string; label: string } {
  const d = new Date(iso);
  return { key: `${d.getFullYear()}-${d.getMonth()}`, label: `Tháng ${d.getMonth() + 1} / ${d.getFullYear()}` };
}

const two = (n: number) => String(n).padStart(2, "0");
const hhmm = (d: Date) => `${two(d.getHours())}:${two(d.getMinutes())}`;

/** Ngày giờ đầy đủ: "27/10/2026 16:40". */
export function fullDateTime(iso: string): string {
  const d = new Date(iso);
  return `${two(d.getDate())}/${two(d.getMonth() + 1)}/${d.getFullYear()} ${hhmm(d)}`;
}

/** Ngày giờ rút gọn: "28/10 22:05", khác năm thì "28/10/2025 22:05". */
export function shortDateTime(iso: string, now = new Date()): string {
  const d = new Date(iso);
  const day = `${two(d.getDate())}/${two(d.getMonth() + 1)}${d.getFullYear() === now.getFullYear() ? "" : `/${d.getFullYear()}`}`;
  return `${day} ${hhmm(d)}`;
}

/** Phần tên trường trong tên tài khoản kiểu "Cán bộ thiết bị THCS Bình An", tính từ chữ chỉ cấp học. */
const SCHOOL_SUFFIX = /\s(?:THPT|THCS|TH|Tiểu học|Trường)\s.*$/s;

/**
 * Rút gọn tên người làm: bỏ đuôi "(demo)" và tên trường, "Cán bộ thiết bị THCS Bình An (demo)" thành "Cán bộ thiết
 * bị".
 * Không chỉ so với trường hiện tại vì người làm có thể thuộc trường khác.
 */
export function shortActor(name: string, schoolName?: string | null): string {
  let out = withoutDemoTag(name);
  if (schoolName && out.endsWith(" " + schoolName)) out = out.slice(0, -schoolName.length - 1);
  out = out.replace(SCHOOL_SUFFIX, "");
  return out.trim() || name;
}

/**
 * Ghi chú của một mục, bỏ phần lặp lại tiêu đề. Ghi chú dạng "Tiêu đề: nội dung" chỉ giữ nội dung.
 * Mục không đổi trường nào thì ghép nội dung vào tiêu đề: "Kiểm kê — khớp sổ".
 */
export function tidyNotes(title: string, notes: string[], hasChanges: boolean): { title: string; notes: string[] } {
  const norm = (s: string) => s.trim().toLowerCase();
  const t = norm(title);
  let outTitle = title;
  const kept: string[] = [];
  for (const raw of notes) {
    const n = norm(raw);
    if (n === t || n.startsWith(t + " theo")) continue;
    if (n.startsWith(t + ":")) {
      const rest = raw.trim().slice(title.length + 1).trim();
      if (!rest) continue;
      if (!hasChanges && outTitle === title) outTitle = `${title} — ${rest}`;
      else kept.push(rest);
      continue;
    }
    kept.push(raw.trim());
  }
  return { title: outTitle, notes: kept };
}

/** Các trạng thái cuối mà dòng kết quả phải tô đỏ. */
const BAD_STATUSES = new Set(["LOST"].map((code) => ASSET_STATUS_LABELS[code]));

/** Nội dung hiển thị của một mục: tên việc, dòng kết quả và phần "Chi tiết". */
export type EntrySummary = {
  title: string;
  /** Một dòng kết quả ngắn dưới tên việc, không cần thì null. */
  result: string | null;
  /** Kết quả xấu (mất) thì tô đỏ. */
  bad: boolean;
  /** Chi tiết: mỗi trường một chuỗi giá trị cũ đến mới. */
  changes: { field: string; values: string[] }[];
  /** Chi tiết: các bước của phiếu hoặc ghi chú không lên dòng kết quả, nối bằng dấu chấm phẩy. */
  steps: string | null;
};

/** "Kho thiết bị → Phòng học 101". Trước đó trống thì chỉ lấy giá trị cuối. */
const fromTo = (values: string[]) => {
  const first = values[0];
  const last = values[values.length - 1];
  return first === "—" || first === last ? last : `${first} → ${last}`;
};

/**
 * Tóm tắt một phiếu (các dòng cũ trước). Đổi chỗ hoặc người giữ thì kết quả là giá trị cũ đến mới, còn lại lấy ghi
 * chú của bước cuối.
 * Ghi chú chỉ nhắc lại số phiếu thì bỏ.
 */
export function summarize(asc: EquipmentHistoryRow[]): EntrySummary {
  const changes = fieldChains(asc);
  const steps = stepsOf(asc);
  const last = asc[asc.length - 1].action;
  const code = asc[asc.length - 1].voucherCode;
  const tidied = tidyNotes(EQUIPMENT_HISTORY_ACTION_LABELS[last] ?? last, steps[steps.length - 1].notes, changes.length > 0);
  // Một lần bấm ghi nhiều trường thường có ghi chú lồng nhau ("Khớp sổ" và "Khớp sổ, đổi phòng"), chỉ giữ câu đầy đủ.
  const notes = tidied.notes
    .filter((n) => !code || !n.includes(code))
    .filter((n, _, all) => !all.some((o) => o !== n && o.startsWith(n)));
  const status = changes.find((c) => c.field === "status");
  const bad = !!status && BAD_STATUSES.has(status.values[status.values.length - 1]);
  const stepLine = steps.length > 1 ? steps.map(stepLabel).join("; ") : null;
  const base = { title: tidied.title, bad, changes };

  const place = ["school", "room", "manager"]
    .map((field) => changes.find((c) => c.field === field))
    .filter((c): c is { field: string; values: string[] } => !!c && c.values[c.values.length - 1] !== "—")
    .map((c) => (c.field === "manager" ? `Người quản lý: ${c.values[c.values.length - 1]}` : fromTo(c.values)));
  if (place.length) {
    return { ...base, result: place.join(" · "), steps: stepLine ?? (notes.join("; ") || null) };
  }

  return { ...base, result: notes.join(" · ") || null, steps: stepLine };
}
