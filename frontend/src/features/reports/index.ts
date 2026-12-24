import { lazyNamed } from "@/shared/lib/lazy-named";

// Màn hình chỉ tải khi mở tới, xem `lazyNamed`.
export const ReportSnapshotList = lazyNamed(() => import("./snapshots"), "ReportSnapshotList");
export const ReportSnapshotShow = lazyNamed(() => import("./snapshots"), "ReportSnapshotShow");
export const Reports = lazyNamed(() => import("./reports"), "Reports");
