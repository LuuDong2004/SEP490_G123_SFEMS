import type { ComponentProps } from "react";

import type { Badge } from "@/shared/ui/badge";

/** Màu nhãn của các trạng thái, đặt ở đây vì `domains/` không phụ thuộc giao diện. */
type BadgeVariant = NonNullable<ComponentProps<typeof Badge>["variant"]>;

/** Trạng thái của Sở và trường (`OrgStatus`). */
export const ORG_STATUS_VARIANTS: Record<"active" | "inactive", BadgeVariant> = {
  active: "success",
  inactive: "neutral",
};

/** Trạng thái tài khoản. Khoá dùng màu đỏ để dễ nhận ra trong danh sách. */
export const USER_STATUS_VARIANTS: Record<"active" | "inactive" | "locked", BadgeVariant> = {
  active: "success",
  inactive: "neutral",
  locked: "destructive",
};

/** Trạng thái phiếu: chờ duyệt màu cảnh báo, bị từ chối màu đỏ, đã huỷ màu trung tính. */
/** Hiện trạng khối nhà và phòng. */
export const FACILITY_CONDITION_VARIANTS: Record<string, BadgeVariant> = {
  TOT: "success",
  BINH_THUONG: "neutral",
  CAN_SUA_CHUA: "warning",
  XUONG_CAP: "warning",
  HU_HONG_NANG: "destructive",
};

/** Tình trạng sử dụng phòng. */
export const ROOM_USAGE_VARIANTS: Record<string, BadgeVariant> = {
  DANG_SU_DUNG: "success",
  BO_TRONG: "neutral",
  DANG_SUA_CHUA: "warning",
  NGUNG_SU_DUNG: "neutral",
};

export const VOUCHER_STATUS_VARIANTS: Record<
  "DRAFT" | "PENDING" | "APPROVED" | "COMPLETED" | "REJECTED" | "CANCELLED",
  BadgeVariant
> = {
  DRAFT: "neutral",
  PENDING: "warning",
  APPROVED: "info",
  COMPLETED: "success",
  REJECTED: "destructive",
  CANCELLED: "neutral",
};

/** Trạng thái của thiết bị (`AssetStatus`). */
export const ASSET_STATUS_VARIANTS: Record<string, BadgeVariant> = {
  IN_STOCK: "neutral",
  IN_USE: "success",
  LOST: "destructive",
};

/** Kết quả đánh giá chuẩn CSVC, `NONE` là chưa có quy tắc. */
export const STANDARD_STATUS_VARIANTS: Record<"PASS" | "FAIL" | "NONE", BadgeVariant> = {
  PASS: "success",
  FAIL: "destructive",
  NONE: "neutral",
};

/** Loại cơ sở, nhãn lấy từ `campusKindLabel` trong `domains/facility/types.ts`. */
export const CAMPUS_KIND_VARIANTS: Record<"main" | "branch" | "site", BadgeVariant> = {
  main: "info",
  branch: "neutral",
  site: "neutral",
};

/** Dòng danh mục tối thiểu có được điều chỉnh hay không. */
export const NORM_ADJUSTABLE_VARIANTS: Record<"allowed" | "denied", BadgeVariant> = {
  allowed: "success",
  denied: "neutral",
};

/** Hiệu lực của dòng danh mục tối thiểu. */
export const NORM_VALIDITY_VARIANTS: Record<"active" | "stopped" | "expired", BadgeVariant> = {
  active: "success",
  stopped: "destructive",
  expired: "destructive",
};

/** Hồ sơ năm học. */
export const PROFILE_STATUS_VARIANTS: Record<"DRAFT" | "CONFIRMED", BadgeVariant> = {
  DRAFT: "neutral",
  CONFIRMED: "success",
};

/** Kiểu điều chỉnh trường áp dụng cho danh mục tối thiểu. */
export const ADJUST_KIND_VARIANTS: Record<"REDUCE" | "SUBSTITUTE" | "SHARED" | "CHOOSE_IN_GROUP" | "OUTSIDE", BadgeVariant> = {
  REDUCE: "warning",
  SUBSTITUTE: "info",
  SHARED: "success",
  CHOOSE_IN_GROUP: "secondary",
  OUTSIDE: "neutral",
};

/** Giới tính học sinh (`StudentGender`). */
export const GENDER_VARIANTS: Record<"MALE" | "FEMALE", BadgeVariant> = {
  MALE: "info",
  FEMALE: "returned",
};

/** Đợt kiểm kê. */
export const CAMPAIGN_STATE_VARIANTS: Record<"upcoming" | "active" | "ended", BadgeVariant> = {
  upcoming: "neutral",
  active: "info",
  ended: "neutral",
};
