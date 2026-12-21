import { useEffect, useLayoutEffect, useRef } from "react";

import { isMotionReduced } from "@/shared/lib/theme";

type Spot = { l: number; t: number; w: number; h: number };
/** Vị trí cuối của nền theo `memory`, để dải tab dựng lại khi đổi màn vẫn trượt từ tab cũ sang. */
const spots = new Map<string, Spot>();

/**
 * Nền trượt cho một dải tab. Gắn `boxRef` vào khung dải tab (`position: relative`), `indRef` vào một `<span>` nền
 * (`position: absolute`). Khi `key` đổi thì nền trượt sang tab mới, lần đặt đầu và lúc đổi cỡ thì đặt thẳng.
 * Người dùng bật giảm chuyển động thì không chạy hiệu ứng.
 */
export function useLiquid<B extends HTMLElement = HTMLElement>(key: unknown, { selector = '[aria-current="page"]', memory }: {
  selector?: string;
  /** Tên dải tab, để nhớ vị trí cũ qua các lần dựng lại. */
  memory?: string;
} = {}) {
  const boxRef = useRef<B>(null);
  const indRef = useRef<HTMLSpanElement>(null);
  const last = useRef<Spot | null>(memory ? spots.get(memory) ?? null : null);
  const first = useRef(true);

  const place = (animate: boolean) => {
    const box = boxRef.current;
    const ind = indRef.current;
    if (!box || !ind) return;
    const tab = box.querySelector<HTMLElement>(selector);
    if (!tab || !tab.offsetWidth) {
      // Khối còn ẩn nên chưa đo được, đặt khi đo được.
      ind.style.opacity = "0";
      return;
    }
    const l = tab.offsetLeft;
    const t = tab.offsetTop;
    const w = tab.offsetWidth;
    const h = tab.offsetHeight;
    const prev = last.current;
    // Nền đã đúng chỗ thì không đặt lại, vì sẽ cắt ngang hiệu ứng đang chạy. Vẫn phải bật hiện,
    // vì nền có thể vừa bị ẩn lúc tab chưa đo được.
    if (!first.current && prev && prev.l === l && prev.t === t && prev.w === w && prev.h === h) {
      ind.style.opacity = "1";
      return;
    }
    const dir = !prev ? 0 : Math.sign(l - prev.l) || Math.sign(t - prev.t);
    const reduced = isMotionReduced();
    // Lần đặt đầu sau khi dựng lại mà có vị trí cũ thì cũng chạy hiệu ứng.
    const moving = (animate || first.current) && dir !== 0 && !reduced;
    // Hơi vượt đà rồi dừng, bề rộng đổi dần theo tab mới.
    const MOVE = "left .34s cubic-bezier(.3, 1.35, .5, 1), width .45s cubic-bezier(.5, 0, .2, 1), top .3s ease, height .3s ease, opacity .2s";
    const put = (x: Spot) => Object.assign(ind.style, { left: `${x.l}px`, top: `${x.t}px`, width: `${x.w}px`, height: `${x.h}px`, right: "", bottom: "" });
    if (moving && prev && first.current) {
      // Vừa dựng lại: đặt nền ở chỗ cũ, ép trình duyệt vẽ, rồi mới cho trượt sang chỗ mới.
      ind.style.transition = "none";
      put(prev);
      void ind.offsetWidth;
    }
    ind.style.transition = moving ? MOVE : "opacity .2s";
    ind.style.opacity = "1";
    put({ l, t, w, h });
    first.current = false;
    last.current = { l, t, w, h };
    if (memory) spots.set(memory, last.current);
  };
  const placeRef = useRef(place);
  placeRef.current = place;

  useLayoutEffect(() => {
    placeRef.current(true);
  }, [key]);

  // Nội dung tab đổi mà khung không đổi cỡ (số đếm trên tab) thì phải đo lại sau mỗi lần vẽ.
  useLayoutEffect(() => {
    if (!first.current) placeRef.current(false);
  });

  // Phông tải xong hoặc khung đổi cỡ thì đặt lại, không chạy hiệu ứng.
  useEffect(() => {
    const box = boxRef.current;
    if (!box) return;
    const ro = new ResizeObserver(() => placeRef.current(false));
    ro.observe(box);
    box.querySelectorAll(":scope > *").forEach((c) => ro.observe(c));
    let alive = true;
    void document.fonts?.ready.then(() => alive && placeRef.current(false));
    return () => {
      alive = false;
      ro.disconnect();
    };
  }, []);

  return [boxRef, indRef] as const;
}
