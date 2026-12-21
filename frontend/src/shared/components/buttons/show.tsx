"use client";

import React from "react";
import { type BaseKey, useShowButton } from "@refinedev/core";
import { Eye } from "lucide-react";
import { Button } from "@/shared/ui/button";
import { cn } from "@/shared/lib/utils";
import { ROW_ACTION_ITEM, useRowActionsMenu } from "@/shared/components/data-table/row-actions";
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@/shared/ui/tooltip";

type ShowButtonProps = {
  /** Tên resource, mặc định lấy theo route. */
  resource?: string;
  /** Id bản ghi, mặc định lấy `:id` trên URL. */
  recordItemId?: BaseKey;
  /** Cấu hình kiểm tra quyền của nút. */
  accessControl?: {
    enabled?: boolean;
    hideIfUnauthorized?: boolean;
  };
  /** Tham số thêm khi dựng đường dẫn. */
  meta?: Record<string, unknown>;
  /** Nút vuông chỉ có biểu tượng, chữ chuyển sang tooltip và `aria-label`. */
  iconOnly?: boolean;
} & React.ComponentProps<typeof Button>;

export const ShowButton = React.forwardRef<
  React.ComponentRef<typeof Button>,
  ShowButtonProps
>(
  (
    {
      resource,
      recordItemId,
      accessControl,
      meta,
      children,
      onClick,
      iconOnly,
      ...rest
    },
    ref
  ) => {
    const menu = useRowActionsMenu();
    const { hidden, disabled, LinkComponent, to, label } = useShowButton({
      resource,
      id: recordItemId,
      accessControl,
      meta,
    });

    const isDisabled = disabled || rest.disabled;
    const isHidden = hidden || rest.hidden;

    if (isHidden) return null;

    // Trong menu "⋯" thì hiện thành một dòng có chữ, bấm xong menu đóng.
    if (menu) {
      return (
        <Button {...rest} ref={ref} disabled={isDisabled} variant="ghost" size="sm" className={cn(ROW_ACTION_ITEM, rest.className)} asChild>
          <LinkComponent
            to={to}
            replace={false}
            onClick={(e: React.PointerEvent<HTMLButtonElement>) => {
              if (isDisabled) {
                e.preventDefault();
                return;
              }
              menu.close();
              if (onClick) {
                e.preventDefault();
                onClick(e);
              }
            }}
          >
            <Eye />
            {label}
          </LinkComponent>
        </Button>
      );
    }

    const button = (
      <Button
        {...rest}
        ref={ref}
        disabled={isDisabled}
        // Nút chỉ có biểu tượng nằm trên từng dòng của bảng nên mặc định là `ghost` cho đỡ rối.
        variant={rest.variant ?? (iconOnly ? "ghost" : undefined)}
        size={rest.size ?? (iconOnly ? "icon" : undefined)}
        aria-label={rest["aria-label"] ?? (iconOnly ? label : undefined)}
        asChild
      >
        <LinkComponent
          to={to}
          replace={false}
          onClick={(e: React.PointerEvent<HTMLButtonElement>) => {
            if (isDisabled) {
              e.preventDefault();
              return;
            }
            if (onClick) {
              e.preventDefault();
              onClick(e);
            }
          }}
        >
          {children ??
            (iconOnly ? (
              <Eye className="size-4" />
            ) : (
              <div className="flex items-center gap-2 font-semibold">
                <Eye className="h-4 w-4" />
                <span>{label}</span>
              </div>
            ))}
        </LinkComponent>
      </Button>
    );

    if (!iconOnly) return button;

    return (
      <Tooltip>
        <TooltipTrigger asChild>{button}</TooltipTrigger>
        <TooltipContent>{label}</TooltipContent>
      </Tooltip>
    );
  }
);

ShowButton.displayName = "ShowButton";
