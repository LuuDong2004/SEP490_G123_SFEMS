import { forwardRef, useLayoutEffect, useRef, type ComponentProps } from "react";

import { Input } from "@/shared/ui/input";
import { cn } from "@/shared/lib/utils";

/** Tiền đồng không có phần lẻ, ngăn hàng nghìn bằng dấu chấm: 1500000 thành "1.500.000". */
const GROUPS = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 });

/** Giá trị của form thành chữ trong ô. Nhận cả số lẫn chuỗi số. */
function formatMoney(value: unknown): string {
  if (value === null || value === undefined || value === "") {
    return "";
  }
  const n = typeof value === "number" ? value : Number(value);
  return Number.isFinite(n) ? GROUPS.format(Math.trunc(n)) : "";
}

type Props = Omit<ComponentProps<typeof Input>, "value" | "onChange" | "type"> & {
  value: unknown;
  /** Số đồng, hoặc `null` khi ô trống. */
  onChange: (value: number | null) => void;
  /**
   * Số lớn nhất nhận được, gõ vượt thì phím không có tác dụng. Nên truyền `numberMax("UNIT_PRICE")`.
   * Mặc định 15 chữ số vì JavaScript chỉ giữ chính xác số nguyên tới mức đó.
   */
  maxValue?: number;
};

const SAFE_MAX = 999_999_999_999_999;

/**
 * Ô nhập số tiền: tự thêm dấu chấm hàng nghìn khi gõ, giá trị của form vẫn là số. Chỉ nhận chữ số.
 * Con trỏ được đặt lại theo số chữ số đứng trước nó, nếu không gõ vào giữa là con trỏ nhảy về cuối.
 */
export const MoneyInput = forwardRef<HTMLInputElement, Props>(function MoneyInput(
  { value, onChange, placeholder = "Nhập số tiền", maxValue = SAFE_MAX, ...rest },
  forwarded,
) {
  const inner = useRef<HTMLInputElement | null>(null);
  const caretDigits = useRef<number | null>(null);
  const text = formatMoney(value);

  useLayoutEffect(() => {
    const el = inner.current;
    const digits = caretDigits.current;
    if (!el || digits === null || document.activeElement !== el) {
      return;
    }
    caretDigits.current = null;
    let pos = 0;
    for (let seen = 0; pos < text.length && seen < digits; pos++) {
      if (/\d/.test(text[pos])) {
        seen++;
      }
    }
    el.setSelectionRange(pos, pos);
  }, [text]);

  return (
    <Input
      {...rest}
      ref={(el) => {
        inner.current = el;
        if (typeof forwarded === "function") {
          forwarded(el);
        } else if (forwarded) {
          forwarded.current = el;
        }
      }}
      type="text"
      inputMode="numeric"
      autoComplete="off"
      placeholder={placeholder}
      className={cn("tabular-nums", rest.className)}
      value={text}
      onChange={(e) => {
        const raw = e.target.value;
        const caret = e.target.selectionStart ?? raw.length;
        const digits = raw.replace(/\D/g, "").replace(/^0+(?=\d)/, "");
        // Vượt mức thì giữ nguyên số cũ, không cắt bớt số vừa dán.
        if (digits !== "" && Number(digits) > maxValue) return;
        caretDigits.current = Math.min(raw.slice(0, caret).replace(/\D/g, "").length, digits.length);
        onChange(digits === "" ? null : Number(digits));
      }}
    />
  );
});
