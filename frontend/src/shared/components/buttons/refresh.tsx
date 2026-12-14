"use client";

import React from "react";
import { type BaseKey, useRefreshButton } from "@refinedev/core";
import { RefreshCcw } from "lucide-react";
import { Button } from "@/shared/ui/button";
import { cn } from "@/shared/lib/utils";

type RefreshButtonProps = {
  /** Tên resource, mặc định lấy theo route. */
  resource?: string;
  /** Id bản ghi, mặc định lấy `:id` trên URL. */
  recordItemId?: BaseKey;
  /** Tên data provider, mặc định là `"default"`. */
  dataProviderName?: string;
  meta?: Record<string, unknown>;
} & React.ComponentProps<typeof Button>;

export const RefreshButton = React.forwardRef<
  React.ComponentRef<typeof Button>,
  RefreshButtonProps
>(
  (
    { resource, recordItemId, dataProviderName, meta, children, ...rest },
    ref
  ) => {
    const {
      onClick: refresh,
      loading,
      label,
    } = useRefreshButton({
      resource,
      id: recordItemId,
      dataProviderName,
      meta,
    });

    const isDisabled = rest.disabled || loading;

    return (
      <Button
        onClick={(e: React.PointerEvent<HTMLButtonElement>) => {
          if (isDisabled) {
            e.preventDefault();
            return;
          }
          refresh();
        }}
        {...rest}
        ref={ref}
        disabled={isDisabled}
      >
        {children ?? (
          <div className="flex items-center gap-2">
            <RefreshCcw
              className={cn("h-4 w-4", {
                "animate-spin": loading,
              })}
            />
            <span>{label ?? "Tải lại"}</span>
          </div>
        )}
      </Button>
    );
  }
);

RefreshButton.displayName = "RefreshButton";
