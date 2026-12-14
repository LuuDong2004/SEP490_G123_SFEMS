import { useCallback, useEffect, useState } from "react";

/**
 * Chiều cao để một khối lấp phần còn lại của cửa sổ, tính từ mép trên của nó. Phải đo vì phần phía trên cao
 * khác nhau theo màn và mật độ hiển thị. Chỉ áp từ `minWidth` trở lên, màn hẹp thì cao theo nội dung.
 */
export function useFillHeight(bottomGap = 16, minWidth = 1024, minHeight = 420) {
  const [node, setNode] = useState<HTMLElement | null>(null);
  const [height, setHeight] = useState<number | undefined>(undefined);
  const ref = useCallback((el: HTMLElement | null) => setNode(el), []);

  useEffect(() => {
    if (!node) return;
    const measure = () => {
      if (window.innerWidth < minWidth) {
        setHeight(undefined);
        return;
      }
      const top = node.getBoundingClientRect().top + window.scrollY;
      setHeight(Math.max(minHeight, Math.floor(window.innerHeight - top - bottomGap)));
    };
    measure();
    window.addEventListener("resize", measure);
    // Phần phía trên có thể đổi chiều cao sau lần vẽ đầu.
    const observer = new ResizeObserver(measure);
    if (node.parentElement) observer.observe(node.parentElement);
    // Đo lại khi một hiệu ứng vừa chạy xong, vì lúc đang trượt vị trí đo bị lệch.
    document.addEventListener("animationend", measure);
    return () => {
      document.removeEventListener("animationend", measure);
      window.removeEventListener("resize", measure);
      observer.disconnect();
    };
  }, [node, bottomGap, minWidth, minHeight]);

  return { ref, height };
}
