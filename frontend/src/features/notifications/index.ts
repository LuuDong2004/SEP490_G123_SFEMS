import { lazyNamed } from "@/shared/lib/lazy-named";

// Màn hình chỉ tải khi mở tới, xem `lazyNamed`.
export const NotificationList = lazyNamed(() => import("./list"), "NotificationList");
