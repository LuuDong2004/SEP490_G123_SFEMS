"use client";

import * as React from "react";
import { Loader2 } from "lucide-react";
import { cn } from "@/shared/lib/utils";

interface LoadingOverlayProps extends React.HTMLAttributes<HTMLDivElement> {
  loading?: boolean;
  children: React.ReactNode;
}

export const LoadingOverlay = React.forwardRef<
  HTMLDivElement,
  LoadingOverlayProps
>(({ className, loading = false, children, ...props }, ref) => {
  /*
   * Lớp bọc luôn được vẽ, chỉ bật tắt lớp phủ. Nếu lúc rảnh trả thẳng `children` thì React dựng lại cả cây con
   * mỗi lần đổi trạng thái tải, form mất focus và vị trí cuộn.
   */
  return (
    <div className="relative" ref={ref} {...props}>
      {children}
      {loading ? (
        <div
          className={cn(
            "absolute inset-0 z-50 flex items-center justify-center",
            "bg-background/60",
            className
          )}
        >
          <div className="flex flex-col items-center gap-2">
            <Loader2 className="h-8 w-8 animate-spin text-primary" />
          </div>
        </div>
      ) : null}
    </div>
  );
});

LoadingOverlay.displayName = "LoadingOverlay";
