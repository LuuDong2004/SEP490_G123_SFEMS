/* eslint-disable @typescript-eslint/no-explicit-any */

/** Thiết bị của phiếu nguồn (`GET /equipment_intakes/{id}/source-lines`): đề xuất trong kế hoạch, hoặc biên bản kiểm kê. */
export type SourceLine = {
  catalogId: number;
  catalogCode: string | null;
  name: string;
  unitName: string | null;
  trackingType: string | null;
  assetCategory: string | null;
  physicalOrDigital: string | null;
  /** Số phiếu nguồn cho ghi tăng. */
  planned: number;
  /** Phần phiếu ghi tăng KHÁC đã nhận. */
  others: number;
  /** `planned` trừ `others` — trần của phiếu này, tính trên mọi hoá đơn. */
  left: number;
};

export type SourcePick = { source: SourceLine; quantity: number };

const qty = (l: any) => Number(l?.receivedQuantity ?? 0);
const of = (l: any, catalogId: number) => Number(l?.catalog?.id) === catalogId;

/** Một thiết bị của phiếu nguồn đang nằm đâu: chưa xếp hoá đơn nào, ở hoá đơn này, ở hoá đơn khác; `max` = lấy thêm được. */
export function sourceUsage(lines: any[], source: SourceLine, key: string | null) {
  const mine = lines.filter((l) => of(l, source.catalogId));
  const total = mine.reduce((s, l) => s + qty(l), 0);
  const here = mine.filter((l) => l?.docKey === key).reduce((s, l) => s + qty(l), 0);
  const unplaced = Math.max(0, source.left - total);
  const elsewhere = total - here;
  return { unplaced, here, elsewhere, max: unplaced + elsewhere };
}

const padded = <T,>(list: T[] | undefined, n: number, blank: T): T[] => Array.from({ length: n }, (_, i) => list?.[i] ?? blank);
const serials = (l: any) => String(l?.serialText ?? "").split(/\r?\n/);
const joined = (list: string[]) => list.join("\n").replace(/\s+$/, "");

/** Phần [from, to) của một dòng, dữ liệu từng cái (serial, nơi nhận, thông tin riêng) đi theo đúng cái đó. */
function slice(l: any, from: number, to: number, bulk: boolean): any {
  const count = to - from;
  if (bulk) return { ...l, receivedQuantity: count };
  const n = qty(l);
  return {
    ...l,
    receivedQuantity: count,
    serialText: joined(padded(serials(l), n, "").slice(from, to)),
    unitRooms: l?.unitRooms?.length ? padded<number | null>(l.unitRooms, n, null).slice(from, to) : [],
    units: l?.units?.length ? padded<any>(l.units, n, {}).slice(from, to) : [],
  };
}

const SAME_KEYS = ["model", "manufacturer", "otherInfo", "warrantyMonths"] as const;
const text = (v: unknown) => (v == null ? "" : String(v).trim());
/** Đơn giá chưa nhập ("" / null / 0) đi được với mọi giá — cùng thiết bị, cùng hoá đơn thì là một dòng. */
const priceOf = (l: any) => Number(l?.unitPrice ?? 0) || null;
/** Nơi nhận để trống = kho của trường. */
const sameInfo = (a: any, b: any, storeId: number | null) =>
  !a?.differs && !b?.differs && SAME_KEYS.every((k) => text(a?.[k]) === text(b?.[k]))
  && (priceOf(a) == null || priceOf(b) == null || priceOf(a) === priceOf(b))
  && text(a?.room?.id ?? storeId) === text(b?.room?.id ?? storeId);

function merge(a: any, b: any, bulk: boolean): any {
  const total = qty(a) + qty(b);
  const base = { ...a, receivedQuantity: total, documentQuantity: total, unitPrice: priceOf(a) ?? priceOf(b) };
  if (bulk) return base;
  return {
    ...base,
    serialText: joined([...padded(serials(a), qty(a), ""), ...padded(serials(b), qty(b), "")]),
    unitRooms: a?.unitRooms?.length || b?.unitRooms?.length
      ? [...padded<number | null>(a.unitRooms, qty(a), null), ...padded<number | null>(b.unitRooms, qty(b), null)] : [],
    units: a?.units?.length || b?.units?.length ? [...padded<any>(a.units, qty(a), {}), ...padded<any>(b.units, qty(b), {})] : [],
  };
}

/** Đặt một dòng vào hoá đơn của nó (`docKey`): có dòng cùng thiết bị, cùng thông tin thì cộng vào, không thì chèn cuối hoá đơn. */
function place(lines: any[], piece: any, order: string[], bulk: boolean, storeId: number | null): any[] {
  const next = [...lines];
  const at = next.findIndex((l) => of(l, Number(piece?.catalog?.id)) && l?.docKey === piece.docKey && sameInfo(l, piece, storeId));
  if (at >= 0) {
    next[at] = merge(next[at], piece, bulk);
    return next;
  }
  const rank = (k: unknown) => Math.max(0, order.indexOf(String(k ?? "")));
  let pos = 0;
  next.forEach((l, i) => { if (rank(l?.docKey) <= rank(piece.docKey)) pos = i + 1; });
  next.splice(pos, 0, piece);
  return next;
}

/** Chuyển CẢ một dòng sang hoá đơn `key` — hoá đơn đó đã có thiết bị này thì cộng vào dòng sẵn có. */
export function moveToDocument(lines: any[], index: number, order: string[], key: string, bulk: boolean, storeId: number | null): any[] {
  return place(lines.filter((_, i) => i !== index), { ...lines[index], docKey: key }, order, bulk, storeId);
}

/**
 * Lấy thiết bị của phiếu nguồn vào hoá đơn `key`: phần chưa xếp trước, thiếu thì chuyển từ hoá đơn khác sang (tổng của
 * thiết bị trên phiếu không quá phần phiếu nguồn còn lại). Trả mảng dòng mới, xếp theo thứ tự hoá đơn `order`.
 */
export function takeFromSource(lines: any[], order: string[], key: string, picks: SourcePick[],
  blank: (source: SourceLine) => any, storeId: number | null = null): any[] {
  let next = [...lines];
  for (const { source, quantity } of picks) {
    const bulk = source.trackingType === "bulk";
    const { unplaced, max } = sourceUsage(next, source, key);
    const want = Math.min(Math.max(0, Math.floor(quantity)), max);
    const fresh = Math.min(want, unplaced);
    let rest = want - fresh;
    // Chuyển từ hoá đơn khác, từ dòng cuối lên; dòng nguồn hết số thì bỏ khỏi chỗ cũ.
    const moved: any[] = [];
    for (let i = next.length - 1; i >= 0 && rest > 0; i -= 1) {
      const l = next[i];
      const n = qty(l);
      if (!of(l, source.catalogId) || l?.docKey === key || n === 0) continue;
      const k = Math.min(n, rest);
      rest -= k;
      if (k === n) {
        moved.push({ ...l, docKey: key });
        next = next.filter((_, j) => j !== i);
        continue;
      }
      const { id: _id, lineNo: _lineNo, ...copy } = l;
      void _id; void _lineNo;
      moved.push({ ...slice({ ...copy }, n - k, n, bulk), documentQuantity: k, differs: false, docKey: key });
      next[i] = { ...slice(l, 0, n - k, bulk), documentQuantity: l?.differs ? Math.max(0, Number(l.documentQuantity ?? 0) - k) : n - k };
    }
    for (const piece of moved) next = place(next, piece, order, bulk, storeId);
    if (fresh > 0) {
      const here = next.map((l, i) => (of(l, source.catalogId) && l?.docKey === key ? i : -1)).filter((i) => i >= 0);
      const only = here.length === 1 && !next[here[0]]?.differs ? here[0] : -1;
      const piece = { ...blank(source), receivedQuantity: fresh, documentQuantity: fresh, docKey: key };
      if (only >= 0) next[only] = merge(next[only], piece, bulk);
      else next = place(next, piece, order, bulk, storeId);
    }
  }
  return next;
}
