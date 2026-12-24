import { useEffect, useRef, useState } from "react";
import { useSearchParams } from "react-router";


/** Cỡ màn điện thoại (CSS px) của iPhone 13, 14, 15. */
const PHONE = { width: 390, height: 844 };

/** Phần viền máy cộng vào cỡ màn: hai bên 20, trên dưới 44. */
const BEZEL_X = 20;
const BEZEL_Y = 44;

/** Chỉ nhận đường dẫn trong hệ thống ("/..."), không nhận "//host" hay địa chỉ ngoài, tránh bị dùng để chuyển hướng. */
function safePath(raw: string | null) {
  if (!raw || !raw.startsWith("/") || raw.startsWith("//") || raw.includes("\\")) return null;
  return raw;
}

/**
 * Xem một màn của hệ thống trong khung điện thoại ngay trên máy tính, dùng khi chạy ở localhost mà điện thoại không
 * quét QR vào được.
 * Khung là `iframe` cùng địa chỉ nên dùng chung phiên đăng nhập.
 */
export function MobilePreview() {
  const [params] = useSearchParams();
  const path = safePath(params.get("path"));
  const frame = useRef<HTMLIFrameElement>(null);
  const phone = PHONE;
  // Cửa sổ nhỏ hơn máy thì thu nhỏ cả máy theo tỉ lệ.
  const [scale, setScale] = useState(1);
  useEffect(() => {
    const fit = () => setScale(Math.min(1, (window.innerHeight - 24) / (phone.height + BEZEL_Y), (window.innerWidth - 32) / (phone.width + BEZEL_X)));
    fit();
    window.addEventListener("resize", fit);
    return () => window.removeEventListener("resize", fit);
  }, [phone.height, phone.width]);

  return (
    <div className="bg-muted/60 flex min-h-svh items-start justify-center px-4 py-3">
      {path ? (
        // Vỏ máy.
        <div style={{ width: (phone.width + BEZEL_X) * scale, height: (phone.height + BEZEL_Y) * scale }}>
          <div className="relative origin-top-left rounded-[2.75rem] border-[10px] border-neutral-900 bg-neutral-900 pt-6 shadow-2xl"
            style={{ width: phone.width + BEZEL_X, height: phone.height + BEZEL_Y, transform: `scale(${scale})` }}>
            <span aria-hidden className="absolute top-1 left-1/2 z-10 h-4 w-24 -translate-x-1/2 rounded-full bg-neutral-900" />
            <iframe
              ref={frame}
              title="Giao diện điện thoại"
              src={path}
              className="block rounded-t-xl rounded-b-[2.1rem] bg-white"
              style={{ width: phone.width, height: phone.height }}
            />
          </div>
        </div>
      ) : (
        <p className="text-muted-foreground text-sm">Thiếu đường dẫn màn cần xem.</p>
      )}
    </div>
  );
}
