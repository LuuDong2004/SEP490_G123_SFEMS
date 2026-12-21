import { cn } from "@/shared/lib/utils";

/** Đường kính vòng xoay (px). Màu lấy từ token nên đổi theo bộ màu và chế độ sáng, tối. */

const SIZES = {
  sm: 16,
  md: 24,
  lg: 40,
  xl: 56,
  /** Vòng quanh logo ở màn chờ toàn trang. */
  "2xl": 112,
} as const;

export type SpinnerSize = keyof typeof SIZES;

export function Spinner({
  size = "md",
  className,
  label = "Đang tải",
}: {
  size?: SpinnerSize;
  className?: string;
  /** Nhãn cho trình đọc màn hình, không hiển thị. */
  label?: string;
}) {
  const px = SIZES[size];
  // Độ dày nét khoảng 1/16 đường kính, tối thiểu 1.5px.
  const stroke = Math.max(1.5, Math.round((px / 16) * 2) / 2);
  // Mặt nạ khoét giữa hình tròn để thành vòng.
  const ring = `radial-gradient(farthest-side, transparent calc(100% - ${stroke}px), #000 calc(100% - ${stroke - 0.5}px))`;
  return (
    <span role="status" aria-label={label} className={cn("relative inline-flex shrink-0", className)} style={{ width: px, height: px }}>
      {px >= 40 ? <span aria-hidden className="bg-primary/20 animate-breathe absolute -inset-2 rounded-full blur-md" /> : null}
      <span aria-hidden className="bg-muted/70 absolute inset-0 rounded-full" style={{ mask: ring, WebkitMask: ring }} />
      <span aria-hidden className="animate-orbit absolute inset-0 rounded-full"
        style={{
          background: "conic-gradient(from 0deg, transparent 0deg, color-mix(in srgb, var(--primary) 15%, transparent) 90deg, var(--primary) 340deg, transparent 341deg)",
          mask: ring,
          WebkitMask: ring,
        }} />
    </span>
  );
}

/** Vòng xoay giữa màn hình, dùng khi khung ứng dụng chưa dựng xong (đang kiểm tra phiên, đọc quyền). */
export function FullPageSpinner({ label = "Đang tải" }: { label?: string }) {
  return (
    // Chờ quá 0.4 giây mới hiện logo và vòng quay, để lần chờ ngắn không bị nháy.
    <div className="bg-background flex h-screen w-full flex-col items-center justify-center gap-5 [&>*]:[animation:hello-fade_.3s_ease-out_.4s_both]">
      {/* Khung cùng cỡ px với vòng quay `2xl` (112px). Dùng rem thì khung co theo cỡ chữ, vòng tràn ra và logo lệch tâm. */}
      <div className="relative flex size-[112px] items-center justify-center">
        <Spinner size="2xl" label={label} className="absolute inset-0" />
        <img src="/logo-so-gddt-hcm.png" alt="" className="relative size-[4.5rem] rounded-full bg-white object-contain p-1 shadow-e2" />
      </div>
      <p className="text-muted-foreground animate-pulse text-sm font-medium tracking-wide">{label}…</p>
    </div>
  );
}

/** Chữ "Đang tải…" kèm vòng quay nhỏ, dùng cho mọi chỗ báo đang tải trong màn. */
export function LoadingText({ className, label = "Đang tải…" }: { className?: string; label?: string }) {
  return (
    <span className={cn("text-muted-foreground inline-flex items-center gap-2 text-sm", className)}>
      <Spinner size="sm" />
      {label}
    </span>
  );
}
