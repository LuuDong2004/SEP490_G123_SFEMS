import type { ReactNode } from "react";

import { cn } from "@/shared/lib/utils";

/** Một ô chỉ xem có dáng như ô nhập của form, để hộp xem và hộp sửa giống nhau. */
export function ReadField({ label, children, className }: { label: string; children?: ReactNode; className?: string }) {
  return (
    <div className={cn("grid min-w-0 gap-2", className)}>
      {/* Cùng chiều cao dòng với `FormLabel` để đứng thẳng hàng với ô nhập bên cạnh. */}
      <span className="flex items-center gap-2 text-sm leading-none font-medium">{label}</span>
      <div className="bg-surface-subtle flex min-h-9 items-center rounded-full border px-3.5 py-1 text-sm break-words">
        {children ?? <span className="text-muted-foreground">Chưa khai</span>}
      </div>
    </div>
  );
}
