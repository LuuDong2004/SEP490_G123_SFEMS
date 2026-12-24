import { useLayoutEffect, useRef, useState, type ReactNode } from "react";

import { cn } from "@/shared/lib/utils";

export type DocumentTable = {
  headers: ReactNode[];
  rows: ReactNode[][];
  /** Dòng cuối in đậm (tổng cộng), cùng số ô với `headers`. */
  footer?: ReactNode[];
  /** Chỉ số các cột canh phải (số lượng, tiền). */
  alignRight?: number[];
  /** Chỉ số các cột canh giữa (STT, đơn vị tính). */
  alignCenter?: number[];
  /** Chỉ số cột chữ dài (tên), được rộng nhất. */
  grow?: number;
};

/**
 * Văn bản hành chính dùng Times New Roman. Phông mặc định của `font-serif` là Georgia, vỡ chữ tiếng Việt có
 * dấu.
 */
const DOCUMENT_FONT = '"Times New Roman", Times, "Liberation Serif", "Nimbus Roman", serif';

/** 1 mm tính ra px của CSS (96 px mỗi inch). */
const MM = 96 / 25.4;
/** Chiều cao phần chữ của một tờ A4: trừ lề trên, dưới 20 mm và 8 mm cho dòng "Trang x / y". */
const pageBody = (landscape: boolean) => ((landscape ? 210 : 297) - 40 - 8) * MM;

/** Tờ A4 đứng, lề theo thể thức văn bản hành chính (trái 30, phải 15, trên dưới 20 mm). */
const SHEET = "box-border w-[210mm] bg-white pt-[20mm] pr-[15mm] pb-[20mm] pl-[30mm] text-[13pt] leading-[1.5] text-black";
/** Tờ A4 ngang cho văn bản có bảng nhiều cột (biên bản kiểm kê). */
const SHEET_LANDSCAPE = "box-border w-[297mm] bg-white pt-[20mm] pr-[15mm] pb-[20mm] pl-[25mm] text-[13pt] leading-[1.5] text-black";

type Signer = {
  title: string;
  name?: string | null;
  /** Dòng dưới chức danh, mặc định "(Ký, ghi rõ họ tên)". */
  hint?: string;
  /** Dấu xác nhận trên hệ thống thay cho chữ ký tay, ví dụ "Đã duyệt lúc 16:25 07/10/2026". */
  stamp?: string | null;
};

/** Nội dung của một tờ khi chia trang: có phần đầu không, các dòng bảng nào, các khối cuối nào. */
type Page = { intro: boolean; rows: [number, number] | null; tfoot: boolean; extra: boolean; signers: boolean };

/**
 * Chứng từ trình bày theo thể thức văn bản hành chính trên khổ A4, luôn giấy trắng chữ đen. Trên màn hình,
 * nội dung được đo ở một bản ẩn rồi chia thành nhiều tờ. Bảng sang tờ mới lặp lại dòng tiêu đề và giữ độ
 * rộng cột, khối chữ ký không bị cắt đôi. Khi in thì dùng một bản liền và để trình duyệt tự ngắt trang, lề
 * in bằng lề của tờ trên màn để hai bên ra cùng số trang.
 */
export function DocumentSheet({
  unit,
  parentUnit,
  title,
  number,
  date,
  place,
  facts = [],
  table,
  signers = [],
  children,
  className,
  landscape = false,
}: {
  /** Đơn vị lập chứng từ (tên trường). */
  unit?: string | null;
  /** Cơ quan chủ quản, in trên tên đơn vị. */
  parentUnit?: string | null;
  title: string;
  /** Số chứng từ, chưa có thì để chấm. */
  number?: string | null;
  /** Ngày của chứng từ, dạng `yyyy-mm-dd`. */
  date?: string | null;
  /** Địa danh đứng trước ngày tháng. Không có thì chỉ in ngày. */
  place?: string | null;
  /** Các dòng "Nhãn: giá trị" dưới tiêu đề, dòng không có giá trị thì bỏ. `wide` chiếm cả hàng. */
  facts?: { label: string; value: ReactNode; wide?: boolean }[];
  table?: DocumentTable;
  /** Khối chữ ký ở cuối: chức danh và họ tên người ký. */
  signers?: Signer[];
  children?: ReactNode;
  className?: string;
  /** In khổ A4 ngang. */
  landscape?: boolean;
}) {
  const sheet = landscape ? SHEET_LANDSCAPE : SHEET;
  const PAGE_BODY = pageBody(landscape);
  const day = date ? new Date(`${date}T00:00:00`) : null;
  const dateText = day
    ? `ngày ${String(day.getDate()).padStart(2, "0")} tháng ${String(day.getMonth() + 1).padStart(2, "0")} năm ${day.getFullYear()}`
    : "ngày …… tháng …… năm ………";
  const shown = facts.filter((f) => f.value != null && f.value !== "");
  const measureRef = useRef<HTMLDivElement>(null);
  // Ba mức gọn của bảng, chọn bằng cách đo ở bản ẩn:
  //   0: cỡ chữ thường, cột ngắn (mã, số, tiền) một dòng.
  //   1: cột tên hẹp hơn 35% bề ngang hoặc bảng tràn, chuyển sang chữ 11pt và ô gọn.
  //   2: mức 1 vẫn tràn thì mọi cột được xuống dòng.
  const [density, setDensity] = useState<0 | 1 | 2>(0);
  const dense = density > 0;
  const [layout, setLayout] = useState<{ pages: Page[]; cols: number[] } | null>(null);

  // Đo ở bản ẩn rồi chia tờ. Chạy lại khi nội dung đổi và sau khi phông tải xong.
  useLayoutEffect(() => {
    const run = () => {
      const root = measureRef.current;
      if (!root) return;
      const h = (sel: string) => (root.querySelector(sel) as HTMLElement | null)?.getBoundingClientRect().height ?? 0;
      const intro = h("[data-part=intro]");
      const tablePad = h("[data-part=table-pad]");
      const thead = h("thead");
      const tfoot = h("tfoot");
      const extra = h("[data-part=extra]");
      const sign = h("[data-part=signers]");
      const rows = [...root.querySelectorAll("tbody > tr")].map((r) => r.getBoundingClientRect().height);
      const cols = [...root.querySelectorAll("thead th")].map((c) => c.getBoundingClientRect().width);
      const dataRows = table?.rows.length ?? 0;
      const tableEl = root.querySelector("table");
      const sheetEl = root.firstElementChild as HTMLElement | null;
      if (density < 2 && tableEl && sheetEl && table) {
        // Bề ngang chữ bằng tờ trừ lề trái và phải. Khổ ngang có lề trái 25 mm.
        const room = sheetEl.clientWidth - ((landscape ? 25 : 30) + 15) * MM;
        const overflow = tableEl.getBoundingClientRect().width > room + 1;
        const squeezed = table.grow != null && (cols[table.grow] ?? room) < room * 0.35;
        if (overflow || (density === 0 && squeezed)) {
          setDensity(density === 0 ? 1 : 2);
          return;
        }
      }

      const pages: Page[] = [];
      let cur: Page = { intro: true, rows: null, tfoot: false, extra: false, signers: false };
      let used = intro;
      const next = () => {
        pages.push(cur);
        cur = { intro: false, rows: null, tfoot: false, extra: false, signers: false };
        used = 0;
      };
      if (table) {
        // Hết chỗ thì sang tờ mới và lặp lại dòng tiêu đề. Dòng "Chưa có dòng nào" tính như một dòng thường.
        const count = Math.max(dataRows, 1);
        if (used + tablePad + thead + (rows[0] ?? 0) > PAGE_BODY) next();
        used += tablePad + thead;
        for (let i = 0; i < count; i++) {
          const rh = rows[i] ?? 0;
          if (cur.rows && used + rh > PAGE_BODY) {
            next();
            used = thead;
          }
          cur.rows = cur.rows ? [cur.rows[0], i + 1] : [i, i + 1];
          used += rh;
        }
        if (table.footer) {
          if (used + tfoot > PAGE_BODY) {
            next();
            used = thead;
          }
          cur.tfoot = true;
          used += tfoot;
        }
      }
      if (children) {
        if (used > 0 && used + extra > PAGE_BODY) next();
        cur.extra = true;
        used += extra;
      }
      if (signers.length) {
        // Khối chữ ký không đủ chỗ thì chuyển cả khối sang tờ mới.
        if (used > 0 && used + sign > PAGE_BODY) next();
        cur.signers = true;
        used += sign;
      }
      pages.push(cur);
      setLayout((old) => (old && JSON.stringify(old) === JSON.stringify({ pages, cols }) ? old : { pages, cols }));
    };
    run();
    let alive = true;
    void document.fonts?.ready.then(() => alive && run());
    return () => {
      alive = false;
    };
  });

  const align = (t: DocumentTable, c: number) =>
    t.alignRight?.includes(c) ? "text-right tabular-nums" : t.alignCenter?.includes(c) ? "text-center" : "text-left";
  const cell = cn("border border-black align-middle break-words", dense ? "px-1.5 py-1.5" : "px-2.5 py-2");
  // Cột tên được xuống dòng, cột ngắn giữ một dòng, trừ khi bảng ở mức gọn 2.
  const wrap = (t: DocumentTable, c: number) => (density === 2 || t.grow === c ? undefined : "whitespace-nowrap");

  const introBlock = (
    <div data-part="intro">
      {/* Bên trái là đơn vị và số chứng từ, bên phải là quốc hiệu và ngày tháng. */}
      <header className="grid grid-cols-[minmax(0,5fr)_minmax(0,7fr)] items-start gap-6 text-center leading-snug">
        <div>
          {parentUnit ? <div className="text-[12pt] uppercase">{parentUnit}</div> : null}
          <div className="text-[12pt] font-bold uppercase">{unit ?? ""}</div>
          <div className="mx-auto mt-1.5 h-px w-20 bg-black" />
          <div className="mt-3 text-[12pt]">
            Số: <span className="font-bold">{number || "………………"}</span>
          </div>
        </div>
        <div>
          <div className="text-[12pt] font-bold whitespace-nowrap uppercase">Cộng hoà xã hội chủ nghĩa Việt Nam</div>
          <div className="text-[13pt] font-bold">Độc lập - Tự do - Hạnh phúc</div>
          <div className="mx-auto mt-1.5 h-px w-44 bg-black" />
          <div className="mt-3 text-[13pt] italic first-letter:uppercase">{place ? `${place}, ${dateText}` : dateText}</div>
        </div>
      </header>

      <h2 className="mt-10 text-center text-[15pt] leading-tight font-bold tracking-wide uppercase">{title}</h2>

      {shown.length ? (
        <dl className="mt-7 grid grid-cols-2 gap-x-10 gap-y-1.5">
          {shown.map((f) => (
            <div key={f.label} className={cn("flex items-baseline gap-2", f.wide && "col-span-2")}>
              <dt className="shrink-0">{f.label}:</dt>
              <dd className="min-w-0 font-bold">{f.value}</dd>
            </div>
          ))}
        </dl>
      ) : null}
    </div>
  );

  /** Bảng của một tờ gồm các dòng [from, to). `cols` là độ rộng cột đã đo để các tờ thẳng cột với nhau. */
  const tableBlock = (t: DocumentTable, range: [number, number] | null, withFoot: boolean, cols?: number[]) => (
    <table
      className={cn("w-full border-collapse leading-snug", dense ? "text-[11pt]" : "text-[12pt]", cols && "table-fixed")}
    >
      {cols ? (
        <colgroup>
          {cols.map((w, i) => <col key={i} style={{ width: w }} />)}
        </colgroup>
      ) : null}
      <thead>
        <tr>
          {t.headers.map((hd, i) => (
            <th key={i} className={cn(cell, "text-center font-bold", wrap(t, i), i === t.grow && !cols ? "w-full" : undefined)}>{hd}</th>
          ))}
        </tr>
      </thead>
      <tbody>
        {(range ? t.rows.slice(range[0], range[1]) : t.rows).map((row, r) => (
          <tr key={r}>
            {row.map((v, c) => (
              <td key={c} className={cn(cell, align(t, c), wrap(t, c))}>{v}</td>
            ))}
          </tr>
        ))}
        {t.rows.length === 0 && (!range || range[0] === 0) ? (
          <tr>
            <td colSpan={t.headers.length} className={cn(cell, "py-4 text-center italic")}>Chưa có dòng nào</td>
          </tr>
        ) : null}
      </tbody>
      {t.footer && withFoot ? (
        <tfoot>
          <tr>
            {t.footer.map((v, c) => (
              <td key={c} className={cn(cell, "font-bold", align(t, c), wrap(t, c))}>{v}</td>
            ))}
          </tr>
        </tfoot>
      ) : null}
    </table>
  );

  const signersBlock = signers.length ? (
    // Lưới theo hàng (chức danh, chỗ ký, họ tên) để chức danh dài không làm lệch các cột bên cạnh.
    <div data-part="signers" className="pt-12 break-inside-avoid">
      <footer
        className="grid grid-flow-col gap-x-3 text-center"
        style={{ gridTemplateColumns: `repeat(${signers.length}, minmax(0, 1fr))`, gridTemplateRows: "auto auto 5rem auto" }}
      >
        {signers.map((s) => (
          <div key={s.title} className="contents">
            {/* Chức danh không xuống dòng để các cột thẳng hàng. */}
            <div className="text-[11pt] leading-snug font-bold tracking-tight whitespace-nowrap uppercase">{s.title}</div>
            <div className="text-[10.5pt] italic">{s.hint ?? "(Ký, ghi rõ họ tên)"}</div>
            {/* Người đã xác nhận trên hệ thống thì chỗ ký là dấu xác nhận kèm thời điểm. */}
            <div className="flex items-center justify-center">
              {s.stamp ? (
                <span className="rounded-sm border border-black/70 px-2 py-1 text-[9.5pt] leading-tight">{s.stamp}</span>
              ) : null}
            </div>
            <div className="leading-snug font-bold">{s.name ?? ""}</div>
          </div>
        ))}
      </footer>
    </div>
  ) : null;

  const pages = layout?.pages;
  const total = pages?.length ?? 1;

  return (
    // Màn hẹp hơn tờ giấy thì cuộn ngang, tờ A4 giữ đúng khổ.
    <div className={cn("bg-foreground/10 overflow-x-auto rounded-lg p-4 sm:p-6 print:overflow-visible print:bg-transparent print:p-0", className)}>
      {/* Bản ẩn dùng để đo chiều cao từng phần. */}
      <div ref={measureRef} aria-hidden className="pointer-events-none invisible absolute top-0 left-[-10000px] print:hidden">
        <div style={{ fontFamily: DOCUMENT_FONT }} className={sheet}>
          {introBlock}
          {table ? (
            <>
              <div data-part="table-pad" className="h-6" />
              {tableBlock(table, null, true)}
            </>
          ) : null}
          {children ? <div data-part="extra">{children}</div> : null}
          {signersBlock}
        </div>
      </div>

      {/* Trên màn hình: các tờ A4 rời. */}
      <div className="flex flex-col items-center gap-6 print:hidden">
        {(pages ?? [{ intro: true, rows: null, tfoot: true, extra: true, signers: true }]).map((p, i) => (
          <article
            key={i}
            style={{ fontFamily: DOCUMENT_FONT }}
            className={cn(sheet, "shadow-e2 relative overflow-hidden", landscape ? "h-[210mm]" : "h-[297mm]")}
          >
            {p.intro ? introBlock : null}
            {table && p.rows ? (
              <div className={p.intro ? "mt-6" : undefined}>{tableBlock(table, p.rows, p.tfoot, layout?.cols)}</div>
            ) : null}
            {p.extra ? children : null}
            {p.signers ? signersBlock : null}
            {total > 1 ? (
              <div className="absolute inset-x-0 bottom-[10mm] text-center text-[10.5pt] italic">
                Trang {i + 1} / {total}
              </div>
            ) : null}
          </article>
        ))}
      </div>

      {/* Khi in: một bản liền. Lề dưới 28 mm bằng lề 20 cộng 8 cho số trang, nên số trang in khớp với trên màn. */}
      <style>{`@media print { @page { size: A4 ${landscape ? "landscape" : "portrait"}; margin: 20mm 15mm 28mm ${landscape ? 25 : 30}mm;${
        total > 1 ? ' @bottom-center { content: "Trang " counter(page) " / " counter(pages); font: italic 10.5pt "Times New Roman", serif; }' : ""
      } } }`}</style>
      <article data-print-doc style={{ fontFamily: DOCUMENT_FONT }} className="hidden text-[13pt] leading-[1.5] text-black print:block">
        {introBlock}
        {table ? <div className="mt-6">{tableBlock(table, null, true)}</div> : null}
        {children}
        {signersBlock}
      </article>
    </div>
  );
}
