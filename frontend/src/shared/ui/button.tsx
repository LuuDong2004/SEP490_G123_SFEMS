import * as React from "react";
import { Slot } from "@radix-ui/react-slot";
import { cva, type VariantProps } from "class-variance-authority";

import { cn } from "@/shared/lib/utils";

/**
 * Nút bấm. Mỗi màn một nút `default`, còn lại dùng `outline`, `ghost` cho nút biểu tượng, `destructive` cho nút xoá.
 * Màu khi rê chuột là màu riêng, không dùng độ trong suốt vì sẽ đổi theo nền phía sau.
 */
const buttonVariants = cva(
  [
    "inline-flex shrink-0 items-center justify-center gap-2 whitespace-nowrap",
    // Bo tròn hẳn như thanh tab, hơi lún khi nhấn.
    "rounded-full text-sm font-medium",
    "transition-[color,background-color,border-color,box-shadow,scale] duration-200 active:scale-[0.97]",
    "disabled:pointer-events-none disabled:opacity-50",
    "[&_svg]:pointer-events-none [&_svg]:shrink-0 [&_svg:not([class*='size-'])]:size-4",
    // Tắt outline chung của `:focus-visible` (`styles/index.css`) vì nút đã có viền focus riêng.
    "outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50",
    "aria-invalid:ring-destructive/20 dark:aria-invalid:ring-destructive/40 aria-invalid:border-destructive",
  ],
  {
    variants: {
      variant: {
        default:
          "bg-primary text-primary-foreground shadow-e1 hover:bg-primary-hover",
        destructive:
          "bg-destructive text-destructive-foreground shadow-e1 hover:bg-destructive/90 focus-visible:ring-destructive/40",
        success:
          "bg-success text-success-foreground shadow-e1 hover:bg-success/90",
        outline:
          "border border-input bg-field text-foreground shadow-e1 hover:bg-accent hover:text-accent-foreground",
        secondary:
          "bg-secondary text-secondary-foreground shadow-e1 hover:bg-accent",
        /** Nền nhạt màu thương hiệu, cho thao tác lặp lại trong một khung. */
        subtle:
          "bg-accent text-accent-foreground hover:bg-accent/70 dark:bg-accent/60 dark:hover:bg-accent",
        ghost:
          "text-foreground hover:bg-accent hover:text-accent-foreground dark:hover:bg-accent/60",
        link: "text-primary underline-offset-4 hover:underline",
      },
      size: {
        default: "h-9 px-4 py-2 has-[>svg]:px-3",
        sm: "h-8 gap-1.5 px-3 text-xs has-[>svg]:px-2.5",
        lg: "h-10 px-6 has-[>svg]:px-4",
        icon: "size-9",
        // Nút vuông chỉ có biểu tượng, cao bằng nút chữ `sm`, `lg`.
        "icon-sm": "size-8",
        "icon-lg": "size-10",
      },
    },
    defaultVariants: {
      variant: "default",
      size: "default",
    },
  }
);

function Button({
  className,
  variant,
  size,
  asChild = false,
  ...props
}: React.ComponentProps<"button"> &
  VariantProps<typeof buttonVariants> & {
    asChild?: boolean;
  }) {
  const Comp = asChild ? Slot : "button";

  return (
    <Comp
      data-slot="button"
      className={cn(buttonVariants({ variant, size, className }))}
      {...props}
    />
  );
}

export { Button, buttonVariants };
