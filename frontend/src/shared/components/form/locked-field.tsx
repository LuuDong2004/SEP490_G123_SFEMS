import { Lock } from "lucide-react";

import { cn } from "@/shared/lib/utils";
import { Input } from "@/shared/ui/input";
import { Label } from "@/shared/ui/label";

/** Ô hệ thống tự đặt, không sửa được (ngày lập phiếu…): chữ mờ kèm ổ khoá — cùng dáng "Ngày lập phiếu" của phiếu ghi tăng. */
export function LockedField({ label, value, className }: { label: string; value: string; className?: string }) {
  return (
    <div className={cn("grid min-w-0 content-start gap-2", className)}>
      <Label>{label}</Label>
      <div className="relative">
        <Input disabled value={value} aria-label={label} className="pe-8 tabular-nums" />
        <Lock className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 size-3.5 -translate-y-1/2" />
      </div>
    </div>
  );
}
