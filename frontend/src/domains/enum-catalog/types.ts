/**
 * Danh mục cố định, chỉ đọc, giá trị nằm trong code backend (`/api/enum_catalogs/{resource}`).
 * Icon và đường dẫn khai ở `features/catalogs/enum-registry.ts`.
 */
export const ENUM_CATALOG_RESOURCES = [
  "asset_categories",
  "funding_sources",
  "staff_positions",
] as const;
