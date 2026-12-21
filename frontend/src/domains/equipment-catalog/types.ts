/** Cách quản lý của một thiết bị trong danh mục. */

export const TRACKING_TYPE_LABELS: Record<string, string> = {
  serial: "Từng cái",
  bulk: "Theo lô",
};

/** Nguồn gốc của thiết bị riêng của trường. Thiết bị trong danh mục của Sở không có giá trị này. */
export const CATALOG_ORIGIN_LABELS: Record<string, string> = {
  SELF_MADE: "Tự làm",
  DONATED: "Được tài trợ, tặng",
  OUTSIDE_PURCHASE: "Mua ngoài danh mục",
};

/** Thiết bị được chọn trong ô chọn danh mục, đủ dữ liệu để dựng một dòng phiếu. */
export type PickedCatalog = {
  id: number;
  code: string;
  name: string;
  trackingType?: string;
  assetCategory?: string | null;
  physicalOrDigital?: string | null;
  unit?: { id: number; name: string } | null;
  equipmentType?: { id: number; name: string } | null;
  subject?: { id: number; name: string } | null;
  /** Có giá trị khi đây là thiết bị riêng của một trường, ngoài danh mục của Sở. */
  ownerSchool?: { id: number; name: string } | null;
  origin?: string | null;
};
