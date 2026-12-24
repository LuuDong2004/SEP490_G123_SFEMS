import * as React from "react";
import { Slot } from "@radix-ui/react-slot";
import { cva, type VariantProps } from "class-variance-authority";

import { cn } from "@/shared/lib/utils";

/**
 * Nhãn trạng thái. Nhóm nền nhạt (`success`, `warning`, `info`, `destructive`, `neutral`, `gold`) dùng cho
 * cột trạng thái của bảng, `default` nền đậm chỉ dùng khi cần nổi bật. `dot` thêm một chấm tròn cùng màu
 * phía trước.
 */
const badgeVariants = cva(
  [
    "inline-flex w-fit shrink-0 items-center justify-center gap-1.5",
    "rounded-full border font-medium whitespace-nowrap",
    "[&>svg]:pointer-events-none [&>svg]:size-3",
    "transition-colors overflow-hidden",
    "focus-visible:border-ring focus-visible:ring-ring/50 focus-visible:ring-[3px]",
    "aria-invalid:ring-destructive/20 dark:aria-invalid:ring-destructive/40 aria-invalid:border-destructive",
  ],
  {
    variants: {
      variant: {
        default:
          "border-transparent bg-primary text-primary-foreground [a&]:hover:bg-primary-hover",
        secondary:
          "border-transparent bg-neutral-subtle text-neutral-text [a&]:hover:bg-neutral-subtle/70",
        neutral:
          "border-transparent bg-neutral-subtle text-neutral-text [a&]:hover:bg-neutral-subtle/70",
        success:
          "border-transparent bg-success-subtle text-success-text [a&]:hover:bg-success-subtle/70",
        warning:
          "border-transparent bg-warning-subtle text-warning-text [a&]:hover:bg-warning-subtle/70",
        info: "border-transparent bg-info-subtle text-info-text [a&]:hover:bg-info-subtle/70",
        // Phiếu bị người duyệt trả về.
        returned: "border-transparent bg-returned-subtle text-returned-text [a&]:hover:bg-returned-subtle/70",
        destructive:
          "border-transparent bg-destructive-subtle text-destructive-text [a&]:hover:bg-destructive-subtle/70",
        // Đỏ đậm cho số đếm cần chú ý, ví dụ số chưa đọc trên chuông.
        solidDestructive:
          "border-transparent bg-destructive text-destructive-foreground",
        gold: "border-transparent bg-gold-subtle text-gold-text",
        outline:
          "border-border text-foreground [a&]:hover:bg-accent [a&]:hover:text-accent-foreground",
      },
      size: {
        sm: "px-2 py-0.5 text-[0.625rem] leading-4",
        default: "px-2.5 py-0.5 text-xs leading-5",
      },
    },
    defaultVariants: {
      variant: "default",
      size: "default",
    },
  }
);

/** Màu của chấm tròn theo từng kiểu. */
const DOT_COLOR: Record<string, string> = {
  default: "bg-primary-foreground",
  secondary: "bg-neutral",
  neutral: "bg-neutral",
  success: "bg-success",
  warning: "bg-warning",
  info: "bg-info",
  destructive: "bg-destructive",
  solidDestructive: "bg-destructive-foreground",
  gold: "bg-gold-500",
  outline: "bg-muted-foreground",
};

function Badge({
  className,
  variant,
  size,
  dot,
  asChild = false,
  children,
  ...props
}: React.ComponentProps<"span"> &
  VariantProps<typeof badgeVariants> & {
    asChild?: boolean;
    /** Thêm chấm tròn cùng màu phía trước. */
    dot?: boolean;
  }) {
  const Comp = asChild ? Slot : "span";

  return (
    <Comp
      data-slot="badge"
      className={cn(badgeVariants({ variant, size }), className)}
      {...props}
    >
      {/* `asChild` chỉ nhận một phần tử con nên không thêm được chấm tròn. */}
      {dot && !asChild && (
        <span
          aria-hidden
          className={cn(
            "size-1.5 shrink-0 rounded-full",
            DOT_COLOR[variant ?? "default"]
          )}
        />
      )}
      {children}
    </Comp>
  );
}

export { Badge, badgeVariants };
