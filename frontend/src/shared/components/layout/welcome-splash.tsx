import { useGetIdentity } from "@refinedev/core";
import { useIsFetching } from "@tanstack/react-query";
import { useEffect, useState } from "react";

import { withoutDemoTag } from "@/shared/lib/format";
import { cn } from "@/shared/lib/utils";

const KEY = "sfems.welcomed";
/** Thời gian tối thiểu để đọc hết lời chào (ms). */
const MIN_MS = 2300;
/** Quá thời gian này thì tắt màn chào dù dữ liệu chưa tải xong (ms). */
const MAX_MS = 5500;
const EXIT_MS = 650;

function firstVisit() {
  try {
    return window.sessionStorage.getItem(KEY) !== "1";
  } catch {
    return false;
  }
}

/**
 * Màn chào lúc vừa vào ứng dụng, trong lúc đó màn Tổng hợp tải dữ liệu phía sau. Tắt khi không còn truy vấn
 * nào đang chạy và đã đủ thời gian đọc. Mỗi phiên chỉ hiện một lần (sessionStorage, đăng xuất sẽ xoá).
 */
export function WelcomeSplash() {
  const [phase, setPhase] = useState<"in" | "out" | "gone">(() => (firstVisit() ? "in" : "gone"));
  const [ready, setReady] = useState(false);
  const fetching = useIsFetching();
  const { data: user } = useGetIdentity<{ fullName?: string; username?: string }>();
  const name = withoutDemoTag(user?.fullName || user?.username || "");

  useEffect(() => {
    if (phase === "gone") return;
    try {
      window.sessionStorage.setItem(KEY, "1");
    } catch {
      /* không lưu được thì lần sau chào lại */
    }
    const min = setTimeout(() => setReady(true), MIN_MS);
    const max = setTimeout(() => setPhase((p) => (p === "in" ? "out" : p)), MAX_MS);
    return () => {
      clearTimeout(min);
      clearTimeout(max);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (phase === "in" && ready && fetching === 0) setPhase("out");
  }, [phase, ready, fetching]);

  // Nhấn phím bất kỳ để bỏ qua. Chạm hoặc bấm chuột xử lý ở `onPointerDown` của khung.
  useEffect(() => {
    if (phase !== "in") return;
    const skip = () => setPhase("out");
    window.addEventListener("keydown", skip);
    return () => window.removeEventListener("keydown", skip);
  }, [phase]);

  useEffect(() => {
    if (phase !== "out") return;
    const t = setTimeout(() => setPhase("gone"), EXIT_MS);
    return () => clearTimeout(t);
  }, [phase]);

  if (phase === "gone") return null;
  const words = ["Xin", "chào"];
  return (
    <div role="status" aria-live="polite" aria-label={`Xin chào ${name}`}
      onPointerDown={() => setPhase((p) => (p === "in" ? "out" : p))}
      className={cn(
        "bg-background fixed inset-0 cursor-pointer select-none z-[100] flex flex-col items-center justify-center gap-5 px-6 pb-[12vh] text-center",
        "transition-[opacity,filter,scale] duration-[650ms] ease-[cubic-bezier(.4,0,.2,1)]",
        phase === "out" && "pointer-events-none scale-[1.04] opacity-0 blur-sm",
      )}>
      <div aria-hidden className="bg-brand-gradient pointer-events-none absolute top-1/2 left-1/2 size-[48rem] -translate-1/2 rounded-full opacity-[0.13] blur-[140px]" />

      <div className="animate-hello-logo relative mb-4 flex flex-col items-center gap-5">
        <div className="relative">
          <span aria-hidden className="bg-primary/25 absolute -inset-3 rounded-full blur-xl" />
          <span aria-hidden className="ring-primary/15 absolute -inset-2.5 rounded-full ring-1" />
          <img src="/logo-so-gddt-hcm.png" alt="Sở GD&ĐT TP.HCM"
            className="relative size-32 rounded-full bg-white object-contain p-1.5 shadow-[0_18px_40px_-12px_color-mix(in_srgb,var(--primary)_45%,transparent)] sm:size-40" />
        </div>
        <div className="flex items-center gap-3">
          <span aria-hidden className="to-primary/50 h-px w-10 bg-gradient-to-r from-transparent sm:w-16" />
          <span className="text-primary text-sm font-semibold tracking-[0.2em] uppercase sm:text-base">
            Sở Giáo dục và Đào tạo TP. Hồ Chí Minh
          </span>
          <span aria-hidden className="to-primary/50 h-px w-10 bg-gradient-to-l from-transparent sm:w-16" />
        </div>
      </div>

      <h1 className="relative text-7xl leading-none font-bold tracking-tight sm:text-[8.5rem]">
        {words.map((w, wi) => (
          <span key={w} className="inline-block whitespace-nowrap">
            {[...w].map((ch, ci) => (
              <span key={ci}
                className="bg-brand-gradient animate-hello-in inline-block bg-clip-text pb-[0.14em] text-transparent"
                style={{ animationDelay: `${300 + (wi * 3 + ci) * 70}ms` }}>
                {ch}
              </span>
            ))}
            {wi < words.length - 1 ? " " : null}
          </span>
        ))}
      </h1>
      <p className={cn("text-foreground/80 animate-hello-sub relative text-2xl font-semibold sm:text-3xl", !name && "invisible")}>
        {name || " "}
      </p>

      <p className="animate-hello-sub text-muted-foreground absolute inset-x-0 bottom-8 text-sm" style={{ animationDelay: "1.4s" }}>
        Chạm để bỏ qua
      </p>
    </div>
  );
}
