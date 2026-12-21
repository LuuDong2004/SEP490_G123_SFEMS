import { Award, Banknote, Tags } from "lucide-react";

/**
 * Danh mục cố định, chỉ đọc. Giá trị nằm trong code backend (`domain/catalog/enums`).
 * `resource` trùng đoạn đường dẫn `/api/enum_catalogs/{resource}`.
 */
export type EnumCatalogConfig = {
  resource: string;
  path: string;
  group: string;
  icon: import("lucide-react").LucideIcon;
  label: string;
  /** Hiện thành tab trong nhóm của nó. */
  visible?: boolean;
};

export const ENUM_CATALOGS: EnumCatalogConfig[] = [
  {
    resource: "asset_categories",
    path: "/asset-categories",
    group: "catalog_equip",
    icon: Tags,
    label: "Phân loại kế toán",
  },
  {
    resource: "funding_sources",
    path: "/funding-sources",
    group: "catalog_finance",
    icon: Banknote,
    label: "Nguồn kinh phí",
    visible: true,
  },
  {
    resource: "staff_positions",
    path: "/staff-positions",
    group: "catalog_system",
    icon: Award,
    label: "Chức vụ",
  },
];
