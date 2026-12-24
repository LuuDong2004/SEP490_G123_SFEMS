"use client";

import { CircleAlert, CircleCheck, Info, Loader2, TriangleAlert, X } from "lucide-react";
import { useEffect, useState } from "react";
import { Toaster as Sonner, type ToasterProps } from "sonner";
import { useTheme } from "@/shared/components/theme/theme-provider";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";

/** Nội dung đầy đủ của một toast bị cắt chữ, mở khi bấm vào toast. */
type ToastDetail = { title: string; description: string };

/** Phần tử bị cắt chữ: nội dung cao hơn khung đang hiện. */
const clipped = (el: Element | null) => !!el && el.scrollHeight > el.clientHeight + 1;

/** Toast có tiêu đề hoặc mô tả bị cắt thì bấm vào để xem đầy đủ. Toast tự vẽ (nút, hoàn tác) thì bỏ qua. */
function truncatedToast(target: EventTarget | null) {
  if (!(target instanceof Element) || target.closest("button, a, [data-button], [data-close-button]")) return null;
  const toast = target.closest("[data-sonner-toast]");
  if (!toast) return null;
  const title = toast.querySelector("[data-title]");
  const description = toast.querySelector("[data-description]");
  if (!clipped(title) && !clipped(description)) return null;
  return { toast, title: title?.textContent?.trim() ?? "", description: description?.textContent?.trim() ?? "" };
}

/**
 * Thông báo nổi của cả ứng dụng, gồm mọi `toast.*` của sonner và thông báo của Refine. Màu chỉ đặt ở biểu
 * tượng.
 */
export function Toaster({ ...props }: ToasterProps) {
  const { theme = "system" } = useTheme();
  const [detail, setDetail] = useState<ToastDetail | null>(null);

  // Sonner không có sự kiện bấm vào toast nên nghe ở cả trang. Rê chuột lên toast bị cắt chữ thì đổi con trỏ và hiện
  // gợi ý, bấm thì mở hộp chi tiết.
  useEffect(() => {
    const onOver = (e: PointerEvent) => {
      const hit = truncatedToast(e.target);
      if (hit && !hit.toast.hasAttribute("data-truncated")) {
        hit.toast.setAttribute("data-truncated", "");
        hit.toast.setAttribute("title", "Bấm để xem đầy đủ");
      }
    };
    const onClick = (e: MouseEvent) => {
      const hit = truncatedToast(e.target);
      if (hit) setDetail({ title: hit.title, description: hit.description });
    };
    document.addEventListener("pointerover", onOver);
    document.addEventListener("click", onClick);
    return () => {
      document.removeEventListener("pointerover", onOver);
      document.removeEventListener("click", onClick);
    };
  }, []);

  const icon = (cls: string, Icon: typeof Info, spin = false) => (
    <span className={`flex size-7 items-center justify-center rounded-full ${cls}`}>
      <Icon className={`size-4${spin ? " animate-spin" : ""}`} />
    </span>
  );

  return (
    <>
    <Sonner
      theme={theme as ToasterProps["theme"]}
      className="toaster group"
      // Góc trên bên phải, ngay dưới thanh đầu trang.
      position="top-right"
      offset={{ top: 80, right: 24 }}
      mobileOffset={{ top: 64, left: 16, right: 16 }}
      gap={10}
      visibleToasts={4}
      closeButton
      icons={{
        success: icon("bg-success-subtle text-success-text", CircleCheck),
        error: icon("bg-destructive-subtle text-destructive-text", CircleAlert),
        warning: icon("bg-warning-subtle text-warning-text", TriangleAlert),
        info: icon("bg-info-subtle text-info-text", Info),
        loading: icon("bg-muted text-muted-foreground", Loader2, true),
        close: <X className="size-3.5" />,
      }}
      toastOptions={{
        classNames: {
          // Cùng kiểu viền và bóng với popover.
          toast:
            "data-[truncated]:cursor-pointer !w-[22rem] !max-w-[calc(100vw-2rem)] !items-start !gap-3 !rounded-xl !border !border-border/80" +
            " !bg-popover !py-3 !pl-3 !pr-11 !text-sm !text-popover-foreground !shadow-e4 !ring-1 !ring-black/[0.03]" +
            " dark:!ring-white/5",
          icon: "!m-0 !size-7 !shrink-0",
          content: "!min-w-0 !gap-0.5 !pt-0.5",
          title: "!line-clamp-2 !font-semibold !leading-snug !text-foreground",
          description: "!line-clamp-3 !text-[0.8125rem] !leading-relaxed !text-muted-foreground",
          actionButton:
            "!ml-auto !h-7 !shrink-0 !self-center !rounded-md !bg-primary !px-2.5 !text-xs !font-medium !text-primary-foreground",
          cancelButton: "!h-7 !rounded-md !px-2.5 !text-xs",
          // Nút X ở góc trên bên phải, sonner mặc định đặt ở góc trái ngoài viền.
          closeButton:
            "!left-auto !right-2.5 !top-2.5 !size-6 !transform-none !translate-none !border-0 !bg-transparent" +
            " !text-muted-foreground hover:!bg-muted hover:!text-foreground",
        },
      }}
      style={
        {
          "--normal-bg": "var(--popover)",
          "--normal-text": "var(--popover-foreground)",
          "--normal-border": "var(--border)",
        } as React.CSSProperties
      }
      {...props}
    />
    <Dialog open={detail != null} onOpenChange={(open) => (open ? null : setDetail(null))}>
      <DialogContent size="sm">
        <DialogHeader>
          <DialogTitle className="pr-8 leading-snug break-words">{detail?.title || "Thông báo"}</DialogTitle>
          <DialogDescription className="text-foreground/80 max-h-[60dvh] overflow-y-auto break-words whitespace-pre-line">
            {detail?.description}
          </DialogDescription>
        </DialogHeader>
      </DialogContent>
    </Dialog>
    </>
  );
}
