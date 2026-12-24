import { useEffect, useId, useMemo, useRef, useState, type ReactNode } from "react";
/* eslint-disable @typescript-eslint/no-explicit-any */
import { Link } from "react-router";
import { Area, AreaChart, Bar, BarChart, CartesianGrid, Cell, Pie, PieChart, Rectangle, Sector, XAxis, YAxis } from "recharts";

import { count, seriesColor, seriesGradient, seriesLight } from "@/shared/lib/chart-palette";
import { isMotionReduced } from "@/shared/lib/theme";
import { cn } from "@/shared/lib/utils";
import { Card } from "@/shared/ui/card";
import {
  ChartContainer,
  ChartLegend,
  ChartLegendContent,
  ChartTooltip,
  ChartTooltipContent,
  type ChartConfig,
} from "@/shared/ui/chart";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/shared/ui/select";
import { HelpHint } from "@/shared/components/form/help-hint";

/** Khung của một biểu đồ: tiêu đề bên trái, bộ chọn kỳ bên phải. Dùng chung cho trang chủ và báo cáo. */
export function ChartCard({
  title,
  description,
  action,
  children,
  className,
  bare,
}: {
  title: ReactNode;
  description?: ReactNode;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
  /** Bỏ viền thẻ, dùng khi biểu đồ nằm chung khung với nội dung khác. */
  bare?: boolean;
}) {
  const Frame = bare ? "section" : Card;
  return (
    <Frame className={cn("flex flex-col gap-0 py-0", className)}>
      <div className="flex min-h-14 items-center justify-between gap-3 border-b px-5 py-2.5">
        <div className="min-w-0 text-left">
          <h3 className="truncate text-sm font-semibold">{title}</h3>
          {description ? <p className="text-muted-foreground truncate text-xs">{description}</p> : null}
        </div>
        {action}
      </div>
      <div className="flex flex-1 flex-col px-5 py-4">{children}</div>
    </Frame>
  );
}

/** Nút chọn kỳ nhỏ ở góc thẻ ("Tháng này", "7 ngày qua"). */
export function RangeSelect({
  value,
  onChange,
  options,
}: {
  value: string;
  onChange: (v: string) => void;
  options: { value: string; label: string }[];
}) {
  return (
    <Select value={value} onValueChange={onChange}>
      <SelectTrigger size="sm" className="text-muted-foreground h-7 w-auto gap-1.5 text-xs">
        <SelectValue />
      </SelectTrigger>
      <SelectContent align="end">
        {options.map((o) => (
          <SelectItem key={o.value} value={o.value} className="text-xs">
            {o.label}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  );
}

export type Slice = { key: string; label: string; count: number };

/** Dải màu SVG cho từng loạt. Phải gọi như hàm vì Recharts chỉ nhận các con trực tiếp mà nó biết. */
function seriesGradients({ id, keys, dir }: { id: string; keys: string[]; dir: "down" | "diag" }) {
  const [x2, y2] = dir === "down" ? ["0", "1"] : ["1", "1"];
  return (
    <defs>
      {keys.map((k) => (
        <linearGradient key={k} id={`${id}-${k}`} x1="0" y1="0" x2={x2} y2={y2}>
          <stop offset="0%" style={{ stopColor: `var(--color-${k})` }} />
          <stop offset="100%" style={{ stopColor: seriesLight(`var(--color-${k})`) }} />
        </linearGradient>
      ))}
    </defs>
  );
}

/** Người dùng bật giảm chuyển động thì biểu đồ hiện ngay, không chạy hiệu ứng. */
const reducedMotion = isMotionReduced;

/** Số chạy dần từ giá trị cũ lên giá trị mới. */
function useCountUp(value: number, ms = 900) {
  const [shown, setShown] = useState(reducedMotion() ? value : 0);
  const from = useRef(shown);
  useEffect(() => {
    if (reducedMotion()) {
      setShown(value);
      return;
    }
    const start = performance.now();
    const a = from.current;
    let raf = 0;
    const tick = (now: number) => {
      const t = Math.min(1, (now - start) / ms);
      const v = a + (value - a) * (1 - Math.pow(1 - t, 3));
      setShown(v);
      from.current = v;
      if (t < 1) raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [value, ms]);
  return Math.round(shown);
}

function CountUp({ value, className }: { value: number; className?: string }) {
  return <span className={className}>{count.format(useCountUp(value))}</span>;
}

/** Ô màu của chú giải, cùng dải màu với loạt. */
function Swatch({ color }: { color: string }) {
  return <span className="size-2.5 shrink-0 rounded-[3px]" style={{ background: seriesGradient(color, 135) }} />;
}

/** Phần trăm của một phần. Dưới 1% thì ghi một số lẻ để không thành 0%. */
const sharePercent = (part: number, total: number) => {
  const share = total ? (part / total) * 100 : 0;
  if (share > 0 && share < 1) return share < 0.1 ? "<0,1" : share.toLocaleString("vi-VN", { maximumFractionDigits: 1 });
  return String(Math.round(share));
};

/**
 * Biểu đồ vòng kèm chú giải (số lượng, phần trăm), tổng nằm giữa vòng.
 * Tối đa 5 phần, nhiều hơn thì nơi gọi phải gộp trước.
 */
export function DonutBreakdown({
  items,
  unit,
  emptyText = "Chưa có dữ liệu",
  spread,
  onPick,
  bars,
}: {
  /** Dùng khi biểu đồ đứng một mình: mỗi dòng chú giải có thêm thanh ngang theo số lượng để lấp bề ngang. */
  bars?: boolean;
  items: Slice[];
  unit: string;
  emptyText?: string;
  /** Bấm một phần của vòng hoặc một dòng chú giải có số lớn hơn 0. */
  onPick?: (slice: Slice) => void;
  /** Dùng cho thẻ rộng: vòng to hơn, vòng và chú giải chia đều bề ngang. */
  spread?: boolean;
}) {
  const total = items.reduce((s, i) => s + i.count, 0);
  const config: ChartConfig = Object.fromEntries(
    items.map((it, i) => [it.key, { label: it.label, color: seriesColor(i) }]),
  );
  const shown = items.filter((i) => i.count > 0);
  const gid = useId().replace(/[^a-zA-Z0-9_-]/g, "");
  const animate = !reducedMotion();
  // Giữ nguyên tham chiếu dữ liệu, mảng mới thì Recharts chạy lại hiệu ứng từ đầu.
  const sig = shown.map((i) => `${i.key}:${i.count}`).join("|");
  const pieData = useMemo(
    () => (total ? shown.map((it) => ({ ...it, fill: `var(--color-${it.key})` })) : [{ key: "__empty", label: emptyText, count: 1 }]),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [sig, total, emptyText],
  );
  // Phần đang được trỏ: phồng ra trên vòng và sáng lên ở chú giải.
  const [active, setActive] = useState<string | null>(null);
  const activeIndex = active ? shown.findIndex((i) => i.key === active) : -1;
  const max = Math.max(0, ...items.map((i) => i.count));
  return (
    <div data-fit={bars || undefined} className={cn("my-auto",
      bars ?"mx-auto grid w-full max-w-6xl items-center gap-x-12 gap-y-4 sm:grid-cols-[auto_minmax(0,1fr)]" : "flex flex-wrap items-center justify-evenly gap-x-8 gap-y-4")}>
      <div className="relative shrink-0">
      <ChartContainer key={sig} config={config}
        className={cn("aspect-square shrink-0", spread ? "size-52" : "size-48", animate && total > 0 && "animate-donut-sweep", onPick && total > 0 && "[&_.recharts-pie-sector]:cursor-pointer")}>
        <PieChart>
          {seriesGradients({ id: gid, keys: items.map((i) => i.key), dir: "diag" })}
          {/* Không dùng tooltip vì chú giải đã hiện số, tooltip chỉ che mất vòng. */}
          <Pie
            data={pieData}
            dataKey="count"
            nameKey="key"
            // Chừa mép để phần phồng ra không bị cắt.
            innerRadius="62%"
            outerRadius="90%"
            paddingAngle={total && shown.length > 1 ? 2 : 0}
            cornerRadius={4}
            startAngle={90}
            endAngle={-270}
            strokeWidth={0}
            // Tắt hiệu ứng của Recharts vì không chạy ổn trong khung tự đo cỡ, vòng vẽ dần bằng mặt nạ CSS ở khối
            // bọc.
            isAnimationActive={false}
            activeIndex={activeIndex >= 0 ? activeIndex : undefined}
            activeShape={(p: any) => (
              <Sector {...p} innerRadius={p.innerRadius - 2} outerRadius={p.outerRadius + 9}
                style={{ filter: "brightness(1.06) drop-shadow(0 6px 10px rgb(0 0 0 / .22))" }} />
            )}
            onMouseEnter={(_, i) => setActive(shown[i]?.key ?? null)}
            onMouseLeave={() => setActive(null)}
            onClick={onPick && total ? (_, i) => shown[i] && onPick(shown[i]) : undefined}
          >
            {total ? (
              shown.map((it) => <Cell key={it.key} fill={`url(#${gid}-${it.key})`} />)
            ) : (
              <Cell fill="var(--muted)" />
            )}
          </Pie>
        </PieChart>
      </ChartContainer>
        {/* Tổng ở giữa là khối riêng đè lên biểu đồ để số chạy không làm vẽ lại cả vòng. */}
        <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center">
          <CountUp value={total} className="text-foreground text-2xl leading-none font-bold tabular-nums" />
          <span className="text-muted-foreground mt-1 text-xs">{unit}</span>
        </div>
      </div>
      {/* Chú giải rộng vừa đủ, khoảng trống còn lại chia đều hai bên. */}
      <ul className={cn("w-full text-sm", bars ? "min-w-0" : "max-w-80 min-w-52 flex-1")}>
        {items.map((it, i) => (
          // Các dòng hiện lần lượt từ trên xuống.
          <li key={it.key} onMouseEnter={() => it.count > 0 && setActive(it.key)} onMouseLeave={() => setActive(null)}
            {...(onPick && it.count > 0 ? {
              role: "button",
              tabIndex: 0,
              "aria-label": `Xem chi tiết ${it.label}`,
              onClick: () => onPick(it),
              onKeyDown: (e: React.KeyboardEvent) => {
                if (e.key === "Enter" || e.key === " ") {
                  e.preventDefault();
                  onPick(it);
                }
              },
            } : {})}
            style={{
              animationDelay: `${200 + i * 70}ms`,
              // Dòng đang chọn có nền và viền theo màu của nhóm.
              ...(active === it.key ? {
                background: `color-mix(in srgb, ${seriesColor(i)} 12%, var(--card))`,
                boxShadow: `0 10px 22px -12px color-mix(in srgb, ${seriesColor(i)} 70%, transparent), 0 0 0 1px color-mix(in srgb, ${seriesColor(i)} 35%, transparent)`,
              } : null),
            }}
            className={cn("animate-skeleton-in relative -mx-2 flex items-center gap-3", onPick && it.count > 0 ? "focus-visible:ring-ring/50 cursor-pointer outline-none focus-visible:ring-2" : "cursor-default", " rounded-lg border-b border-dashed px-2 py-2 last:border-b-0",
              "transition-[background-color,box-shadow,translate,border-color] duration-200 ease-[cubic-bezier(.2,.8,.2,1)]",
              active === it.key && "z-[1] -translate-y-px border-transparent")}>
            <Swatch color={seriesColor(i)} />
            <span className={cn("text-foreground min-w-0 truncate", bars ? "w-[38%] shrink-0" : "flex-1")} title={bars ? it.label : undefined}>{it.label}</span>
            {bars ? (
              // Thanh dài theo số lượng so với nhóm lớn nhất. Nhóm bằng 0 vẫn có rãnh trống.
              <span className="bg-muted relative h-2 min-w-0 flex-1 overflow-hidden rounded-full">
                <span className="absolute inset-y-0 left-0 rounded-full transition-[width] duration-700 ease-out"
                  style={{ width: `${max ? (it.count / max) * 100 : 0}%`, background: seriesGradient(seriesColor(i), 90) }} />
              </span>
            ) : null}
            <span className="text-foreground w-12 text-right font-semibold tabular-nums">{count.format(it.count)}</span>
            <span className="text-muted-foreground w-10 text-right text-xs tabular-nums"
              title={total ? `${count.format(it.count)} / ${count.format(total)} ${unit}` : undefined}>
              {sharePercent(it.count, total)}%
            </span>
          </li>
        ))}
        {total && onPick ? <li className="text-muted-foreground pt-1.5 text-xs">Bấm từng mục để xem chi tiết.</li> : null}
      </ul>
    </div>
  );
}

export type Series = { key: string; label: string };

/** Biểu đồ cột nhóm theo thời gian hoặc danh mục, mỗi loạt một cột, chung một trục Y. */
export function GroupedBars({
  data,
  xKey,
  series,
  xFormatter,
  height = "h-64",
  stacked,
  onPick,
  legend = true,
}: {
  data: Record<string, unknown>[];
  xKey: string;
  series: Series[];
  xFormatter?: (v: string) => string;
  height?: string;
  /** Bấm một cột, nhận dòng dữ liệu của nhóm đó. */
  onPick?: (row: Record<string, any>) => void;
  /** Xếp chồng các loạt trong một cột thay vì đặt cạnh nhau. */
  stacked?: boolean;
  /** Hiện chú giải màu dưới biểu đồ, mặc định có khi nhiều hơn một loạt. */
  legend?: boolean;
}) {
  const config: ChartConfig = Object.fromEntries(
    series.map((s, i) => [s.key, { label: s.label, color: seriesColor(i) }]),
  );
  const gid = useId().replace(/[^a-zA-Z0-9_-]/g, "");
  return (
    <ChartContainer config={config} className={cn("w-full", height)}>
      <BarChart data={data} barGap={2} barCategoryGap={series.length > 2 ? "18%" : "28%"} margin={{ left: -8, right: 4, top: 4 }}>
        {seriesGradients({ id: gid, keys: series.map((s) => s.key), dir: "down" })}
        <CartesianGrid vertical={false} strokeDasharray="3 3" />
        <XAxis dataKey={xKey} tickLine={false} axisLine={false} tickMargin={8} fontSize={11}
          tickFormatter={xFormatter} interval="preserveStartEnd" minTickGap={8} />
        <YAxis allowDecimals={false} tickLine={false} axisLine={false} width={52} fontSize={11} />
        <ChartTooltip cursor={{ fill: "var(--muted)", opacity: 0.5 }}
          content={<ChartTooltipContent labelFormatter={(v) => (xFormatter ? xFormatter(String(v)) : String(v))} />} />
        {legend && series.length > 1 ? <ChartLegend content={<ChartLegendContent />} /> : null}
        {series.map((s, i) => (
          <Bar
            key={s.key}
            dataKey={s.key}
            fill={`var(--color-${s.key})`}
            shape={(props: any) => <Rectangle {...props} fill={`url(#${gid}-${s.key})`} />}
            radius={stacked ? (i === series.length - 1 ? [4, 4, 0, 0] : 0) : [4, 4, 0, 0]}
            stackId={stacked ? "a" : undefined}
            cursor={onPick ? "pointer" : undefined}
            onClick={onPick ? (entry: any) => onPick(entry.payload) : undefined}
            // Ít nhóm thì cho cột rộng hơn để không trông như vạch kẻ.
            maxBarSize={stacked ? 36 : data.length <= 4 ? 40 : 18}
            // Cột mọc từ đáy lên, các loạt lần lượt nối nhau.
            isAnimationActive={!reducedMotion()}
            animationBegin={150 + i * 120}
            animationDuration={900}
            animationEasing="ease-out"
          />
        ))}
      </BarChart>
    </ChartContainer>
  );
}

/** Ô chỉ số: nhãn, số lớn, dòng phụ và biểu tượng. */
export function StatTile({
  icon,
  label,
  value,
  hint,
  tone = "primary",
  href,
  flat,
  info,
}: {
  icon: ReactNode;
  label: ReactNode;
  value: ReactNode;
  hint?: ReactNode;
  /** Lời giải thích cách tính, hiện ở dấu "?" cạnh nhãn. */
  info?: ReactNode;
  tone?: "primary" | "warning" | "destructive" | "success";
  href?: string;
  /** Không có thẻ riêng, dùng khi là một ô trong dải chỉ số. */
  flat?: boolean;
}) {
  const toneClass = {
    primary: "text-primary",
    warning: "text-warning-text",
    destructive: "text-destructive-text",
    success: "text-success-text",
  }[tone];
  // Trong dải chỉ số: biểu tượng nhỏ cạnh nhãn, số to bên dưới, chú thích được xuống dòng.
  const body = flat ? (
    <div className={cn("h-full px-5 py-4", href && "hover:bg-accent/40 transition-colors")}>
      <p className="text-muted-foreground flex items-center gap-1.5 text-sm">
        <span className={cn("flex shrink-0 [&_svg]:size-4", toneClass)}>{icon}</span>
        <span className="truncate">{label}</span>
        {info ? <HelpHint>{info}</HelpHint> : null}
      </p>
      <p className="mt-1.5 text-3xl leading-none font-bold tabular-nums">{value}</p>
      {hint ? <p className="text-muted-foreground mt-1.5 text-xs leading-snug">{hint}</p> : null}
    </div>
  ) : (
    <div className={cn("bg-card rounded-xl border px-5 py-4 shadow-e1", href && "hover:border-primary/40 transition-colors")}>
      <div className="flex h-full items-center gap-3">
        <span className={cn("flex shrink-0 items-center justify-center [&_svg]:size-6", toneClass)}>{icon}</span>
        <div className="min-w-0 flex-1">
          <p className="text-muted-foreground flex items-center gap-1 text-xs">
            <span className="truncate">{label}</span>
            {info ? <HelpHint>{info}</HelpHint> : null}
          </p>
          <p className="text-2xl leading-tight font-bold tabular-nums">{value}</p>
          {hint ? <p className="text-muted-foreground mt-0.5 truncate text-xs">{hint}</p> : null}
        </div>
      </div>
    </div>
  );
  return href ? <Link to={href} className="block">{body}</Link> : body;
}

const compact = new Intl.NumberFormat("vi-VN", { notation: "compact", maximumFractionDigits: 1 });
const shorten = (v: string, max = 14) => (v.length > max ? `${v.slice(0, max - 1)}…` : v);

/** Số trên trục, chỉ rút gọn từ một trăm nghìn trở lên. */
const axisNumber = (v: number) => (Math.abs(v) < 100_000 ? count.format(v) : compact.format(v));

/**
 * Biểu đồ cột dọc theo nhóm (trường, loại thiết bị, phòng), nhiều loạt thì xếp chồng. Nhãn trục rút gọn,
 * tên đầy đủ hiện khi rê chuột. Chỉ vẽ `limit` nhóm đầu, nơi gọi phải sắp xếp trước.
 */
export function ColumnChart({
  rows,
  labelKey,
  series,
  limit = 10,
  height = "h-[var(--chart-h,18rem)]",
  unit,
  onPick,
}: {
  rows: Record<string, unknown>[];
  labelKey: string;
  series: Series[];
  limit?: number;
  /** Bấm một cột, nhận dòng dữ liệu của nhóm đó. */
  onPick?: (row: Record<string, any>) => void;
  height?: string;
  /** Đơn vị hiện trong tooltip khi chỉ có một loạt. */
  unit?: string;
}) {
  const data: Record<string, unknown>[] = rows.slice(0, limit).map((r) => ({ ...r, __label: String(r[labelKey] ?? "Chưa phân loại") }));
  const config: ChartConfig = Object.fromEntries(
    series.map((s, i) => [s.key, { label: unit && series.length === 1 ? `${s.label} (${unit})` : s.label, color: seriesColor(i) }]),
  );
  const gid = useId().replace(/[^a-zA-Z0-9_-]/g, "");
  const tilt = data.length > 5;
  const stacked = series.length > 1;
  // Dữ liệu đổi thì dựng lại biểu đồ, vì Recharts chuyển từ hình cột cũ nên số nhóm khác nhau sẽ lệch cột.
  const sig = data.map((d) => [d.__label, ...series.map((x) => d[x.key])].join(":")).join("|") + series.map((x) => x.key).join(",");
  return (
    <div className="space-y-1.5">
      <ChartContainer key={sig} config={config} className={cn("w-full", height)}>
        <BarChart data={data} barCategoryGap={data.length <= 3 ? "38%" : "22%"} margin={{ left: tilt ? 24 : -4, right: 8, top: 8, bottom: 0 }}>
          {seriesGradients({ id: gid, keys: series.map((s) => s.key), dir: "down" })}
          <CartesianGrid vertical={false} strokeDasharray="3 3" />
          <XAxis dataKey="__label" tickLine={false} axisLine={false} tickMargin={8} fontSize={11} interval={0}
            tickFormatter={(v: string) => shorten(v, tilt ? 16 : data.length === 5 ? 18 : 22)} angle={tilt ? -32 : 0} textAnchor={tilt ? "end" : "middle"}
            height={tilt ? 72 : 28} />
          <YAxis tickLine={false} axisLine={false} width={44} fontSize={11} tickFormatter={axisNumber} />
          <ChartTooltip cursor={{ fill: "var(--muted)", opacity: 0.5 }} content={<ChartTooltipContent />} />
          {stacked ? <ChartLegend content={<ChartLegendContent />} /> : null}
          {series.map((s, i) => (
            <Bar key={s.key} dataKey={s.key} stackId={stacked ? "a" : undefined} fill={`var(--color-${s.key})`}
              cursor={onPick ? "pointer" : undefined}
              onClick={onPick ? (entry: any) => onPick(entry.payload) : undefined}
              shape={(props: any) => <Rectangle {...props} fill={`url(#${gid}-${s.key})`} />}
              radius={!stacked || i === series.length - 1 ? [5, 5, 0, 0] : 0}
              maxBarSize={48}
              isAnimationActive={!reducedMotion()} animationBegin={100 + i * 120} animationDuration={800} animationEasing="ease-out" />
          ))}
        </BarChart>
      </ChartContainer>
      {rows.length > limit ? (
        <p className="text-muted-foreground text-xs">Vẽ {limit} / {count.format(rows.length)} nhóm, xem đủ ở số liệu chi tiết.{onPick ? " Bấm cột để xem chi tiết." : ""}</p>
      ) : onPick ? (
        <p className="text-muted-foreground text-xs">Bấm cột để xem chi tiết.</p>
      ) : null}
    </div>
  );
}

/** Biểu đồ đường theo tháng, mỗi loạt một vùng tô nhạt dưới đường. */
export function TrendArea({
  data,
  xKey,
  series,
  height = "h-[var(--chart-h,18rem)]",
}: {
  data: Record<string, unknown>[];
  xKey: string;
  series: Series[];
  height?: string;
}) {
  const config: ChartConfig = Object.fromEntries(series.map((s, i) => [s.key, { label: s.label, color: seriesColor(i) }]));
  const gid = useId().replace(/[^a-zA-Z0-9_-]/g, "");
  const sig = data.map((d) => [d[xKey], ...series.map((x) => d[x.key])].join(":")).join("|");
  return (
    <ChartContainer key={sig} config={config} className={cn("w-full", height)}>
      <AreaChart data={data} margin={{ left: -4, right: 12, top: 8 }}>
        <defs>
          {series.map((s) => (
            <linearGradient key={s.key} id={`${gid}-${s.key}`} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" style={{ stopColor: `var(--color-${s.key})`, stopOpacity: 0.32 }} />
              <stop offset="100%" style={{ stopColor: `var(--color-${s.key})`, stopOpacity: 0.02 }} />
            </linearGradient>
          ))}
        </defs>
        <CartesianGrid vertical={false} strokeDasharray="3 3" />
        <XAxis dataKey={xKey} tickLine={false} axisLine={false} tickMargin={8} fontSize={11} minTickGap={12} />
        <YAxis allowDecimals={false} tickLine={false} axisLine={false} width={40} fontSize={11} tickFormatter={axisNumber} />
        <ChartTooltip cursor={{ stroke: "var(--border)" }} content={<ChartTooltipContent indicator="line" />} />
        <ChartLegend content={<ChartLegendContent />} />
        {series.map((s, i) => (
          <Area key={s.key} dataKey={s.key} type="monotone" stroke={`var(--color-${s.key})`} strokeWidth={2.25}
            fill={`url(#${gid}-${s.key})`} dot={data.length <= 12 ? { r: 2.5, strokeWidth: 0, fill: `var(--color-${s.key})` } : false}
            activeDot={{ r: 4.5 }} isAnimationActive={!reducedMotion()} animationBegin={i * 120} animationDuration={900} />
        ))}
      </AreaChart>
    </ChartContainer>
  );
}

/** Đồng hồ phần trăm nửa vòng: từ `good` trở lên màu xanh, từ `warn` màu vàng, thấp hơn màu đỏ. */
export function Meter({
  percent,
  label,
  hint,
  good = 80,
  warn = 50,
}: {
  percent: number | null;
  label: ReactNode;
  hint?: ReactNode;
  good?: number;
  warn?: number;
}) {
  const p = percent == null ? 0 : Math.max(0, Math.min(100, percent));
  const shown = useCountUp(p);
  const color = percent == null ? "var(--muted-foreground)"
    : p >= good ? "var(--success)" : p >= warn ? "var(--warning)" : "var(--destructive)";
  // Nửa vòng bán kính 80 nên dài π·80.
  const len = Math.PI * 80;
  return (
    <div className="my-auto flex flex-col items-center gap-1 py-2">
      <svg viewBox="0 0 200 116" className="w-full max-w-64" aria-hidden>
        <path d="M20 100 A80 80 0 0 1 180 100" fill="none" stroke="var(--muted)" strokeWidth="16" strokeLinecap="round" />
        <path d="M20 100 A80 80 0 0 1 180 100" fill="none" stroke={color} strokeWidth="16" strokeLinecap="round"
          strokeDasharray={len} strokeDashoffset={len * (1 - shown / 100)}
          style={{ filter: `drop-shadow(0 4px 8px color-mix(in srgb, ${color} 35%, transparent))` }} />
        <text x="100" y="92" textAnchor="middle" className={percent == null ? "fill-muted-foreground" : "fill-foreground"}
          style={{ fontSize: percent == null ? 18 : 34, fontWeight: percent == null ? 500 : 700 }}>
          {percent == null ? "Chưa có số liệu" : `${shown}%`}
        </text>
      </svg>
      <p className="text-sm font-semibold">{label}</p>
      {hint ? <p className="text-muted-foreground max-w-64 text-center text-xs leading-snug">{hint}</p> : null}
    </div>
  );
}

