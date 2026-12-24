import * as React from "react";

import { cn } from "@/shared/lib/utils";

/** Ô nhiều dòng tự cao theo nội dung, tối đa `max-h-40` rồi cuộn trong ô. Cần cao hơn thì truyền `className`. */
function Textarea({ className, ...props }: React.ComponentProps<"textarea">) {
  return (
    <textarea
      data-slot="textarea"
      className={cn(
        "border-input placeholder:text-muted-foreground focus-visible:border-ring aria-invalid:ring-destructive/20 dark:aria-invalid:ring-destructive/40 aria-invalid:border-destructive bg-field focus-visible:bg-card flex field-sizing-content min-h-16 max-h-40 overflow-y-auto w-full rounded-2xl border px-3.5 py-2 text-base shadow-e1 transition-[color,box-shadow] outline-none disabled:cursor-not-allowed disabled:opacity-50 md:text-sm",
        className
      )}
      {...props}
    />
  );
}

export { Textarea };
