/** Loại thông báo, khớp với `NotificationType` ở backend. */
export type NotificationType =
  | "VOUCHER_PENDING"
  | "VOUCHER_RESULT"
  | "INVENTORY_CAMPAIGN"
  | "YEAR_PROFILE"
  | "SYSTEM_ALERT"
  | "ADMIN_MESSAGE";

/** Một loại trên màn cài đặt của người dùng. */
export type NotificationPreference = {
  type: NotificationType;
  label: string;
  emailEnabled: boolean;
  /** Quản trị viên có cho gửi email loại này không. Không thì ô tích bị khoá. */
  emailAllowed: boolean;
};

/** Một loại trên màn cài đặt toàn hệ thống. */
export type NotificationTypeSetting = {
  type: NotificationType;
  label: string;
  inAppEnabled: boolean;
  emailEnabled: boolean;
  /** Có tắt được trên hệ thống không. Cảnh báo vận hành và thông báo của quản trị viên thì không tắt được. */
  inAppOptional: boolean;
};

export type NotificationTypeSettings = { items: NotificationTypeSetting[]; mailConfigured: boolean };
