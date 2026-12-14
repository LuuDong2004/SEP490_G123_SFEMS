"use client";

import { useState } from "react";
import { useTranslate } from "@refinedev/core";
import { Link } from "react-router";
import {
  AlertTriangleIcon,
  BellIcon,
  CheckCheckIcon,
  CircleAlertIcon,
  CircleCheckIcon,
  InfoIcon,
} from "lucide-react";

import { useNotifications, type Notification } from "@/shared/hooks/use-notifications";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from "@/shared/ui/popover";
import { Separator } from "@/shared/ui/separator";
import { Skeleton } from "@/shared/ui/skeleton";
import { cn } from "@/shared/lib/utils";

/**
 * Chuông ở đầu trang: số chưa đọc và các thông báo mới nhất. Tài khoản không có `notifications:read` thì
 * không hiện.
 */
export function NotificationBell() {
  const [open, setOpen] = useState(false);
  const { enabled, notifications, unreadCount, isLoading, markRead, markAllRead } =
    useNotifications({ live: true });
  const t = useTranslate();

  if (!enabled) return null;

  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>
        <Button
          variant="ghost"
          size="icon"
          className="relative size-9 rounded-lg text-muted-foreground hover:text-foreground"
          aria-label={
            unreadCount > 0
              ? t("notifications.unread", { count: unreadCount }, `Notifications, ${unreadCount} unread`)
              : t("notifications.notifications", "Notifications")
          }
        >
          <BellIcon className="size-[1.125rem]" />
          {unreadCount > 0 && (
            <Badge
              className={cn(
                "absolute -end-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center",
                "rounded-full px-1 text-[0.625rem] font-semibold tabular-nums",
                "bg-destructive text-destructive-foreground"
              )}
            >
              {unreadCount > 99 ? "99+" : unreadCount}
            </Badge>
          )}
        </Button>
      </PopoverTrigger>

      <PopoverContent align="end" className="w-90 p-0">
        <div className="flex items-center justify-between gap-2 px-4 py-3">
          <span className="text-sm font-semibold">{t("notifications.notifications", "Notifications")}</span>
          {unreadCount > 0 && (
            <Button
              variant="ghost"
              size="sm"
              className="h-7 gap-1.5 px-2 text-xs text-muted-foreground"
              onClick={() => void markAllRead()}
            >
              <CheckCheckIcon className="size-3.5" />
              {t("notifications.markAllRead", "Mark all read")}
            </Button>
          )}
        </div>
        <Separator />

        {isLoading ? (
          <div className="flex flex-col gap-3 p-4">
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : notifications.length === 0 ? (
          <p className="px-4 py-10 text-center text-sm text-muted-foreground">
            {t("notifications.empty", "Nothing to catch up on.")}
          </p>
        ) : (
          // Không dùng ScrollArea: Radix đặt `max-h` lên gốc chứ không lên viewport nên danh sách dài tràn ra
          // ngoài khung.
          <div className="max-h-[min(24rem,60vh)] overflow-y-auto overscroll-contain border-t">
            <ul className="flex flex-col">
              {notifications.map((notification) => (
                <NotificationRow
                  key={notification.id}
                  notification={notification}
                  onOpen={() => {
                    if (!notification.read) void markRead(notification.id);
                    setOpen(false);
                  }}
                />
              ))}
            </ul>
          </div>
        )}

        <Separator />
        <Link
          to="/notifications"
          onClick={() => setOpen(false)}
          className="block px-4 py-2.5 text-center text-xs font-medium text-muted-foreground hover:text-foreground"
        >
          {t("notifications.seeAll", "See all notifications")}
        </Link>
      </PopoverContent>
    </Popover>
  );
}

const LEVEL_ICON = {
  INFO: InfoIcon,
  SUCCESS: CircleCheckIcon,
  WARNING: AlertTriangleIcon,
  ERROR: CircleAlertIcon,
} as const;

// Dùng màu theo token để đổi theo theme.
const LEVEL_TONE = {
  INFO: "text-info",
  SUCCESS: "text-success",
  WARNING: "text-warning",
  ERROR: "text-destructive",
} as const;

function NotificationRow({
  notification,
  onOpen,
}: {
  notification: Notification;
  onOpen: () => void;
}) {
  const t = useTranslate();
  const Icon = LEVEL_ICON[notification.level] ?? InfoIcon;

  const content = (
    <>
      <Icon className={cn("mt-0.5 size-4 shrink-0", LEVEL_TONE[notification.level])} />
      <span className="flex min-w-0 flex-col gap-0.5">
        <span
          className={cn(
            "truncate text-sm",
            notification.read ? "font-normal" : "font-semibold"
          )}
        >
          {notification.title}
        </span>
        {notification.body && (
          <span className="line-clamp-2 text-xs text-muted-foreground">
            {notification.body}
          </span>
        )}
        <span className="text-[0.6875rem] text-muted-foreground">
          {relativeTime(notification.createdAt, t)}
        </span>
      </span>
      {!notification.read && (
        <span className="mt-1.5 size-2 shrink-0 rounded-full bg-primary" />
      )}
    </>
  );

  const className = cn(
    "flex w-full items-start gap-3 px-4 py-3 text-start transition-colors hover:bg-accent",
    !notification.read && "bg-primary/[0.04]"
  );

  return (
    <li className="border-b border-border last:border-b-0">
      {/* Thông báo có liên kết thì là liên kết, không có thì là nút chỉ đánh dấu đã đọc. */}
      {notification.link ? (
        <Link to={notification.link} onClick={onOpen} className={className}>
          {content}
        </Link>
      ) : (
        <button type="button" onClick={onOpen} className={className}>
          {content}
        </button>
      )}
    </li>
  );
}

/** Thời gian dạng ngắn: vừa xong, số phút, số giờ, số ngày, lâu hơn thì hiện ngày. */
function relativeTime(iso: string, t: (key: string, options?: Record<string, unknown> | string, defaultMessage?: string) => string): string {
  const then = new Date(iso).getTime();
  const seconds = Math.max(0, Math.round((Date.now() - then) / 1000));

  if (seconds < 60) return t("notifications.justNow", "just now");
  if (seconds < 3600) {
    const count = Math.floor(seconds / 60);
    return t("notifications.minutesAgo", { count }, `${count}m ago`);
  }
  if (seconds < 86_400) {
    const count = Math.floor(seconds / 3600);
    return t("notifications.hoursAgo", { count }, `${count}h ago`);
  }
  if (seconds < 604_800) {
    const count = Math.floor(seconds / 86_400);
    return t("notifications.daysAgo", { count }, `${count}d ago`);
  }
  return new Date(iso).toLocaleDateString("vi-VN");
}
