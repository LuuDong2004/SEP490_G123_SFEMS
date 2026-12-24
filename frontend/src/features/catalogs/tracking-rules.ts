/** DR-06, cùng `EquipmentCatalogService.requireTrackingFitsCategory`: theo lô chỉ cho vật tư, hoá chất. */
export const TRACKING_RULES = {
  validate: (v: unknown, values: { assetCategory?: string | null } | undefined) =>
    v !== "bulk" || ["SUPPLY", "CHEMICAL"].includes(values?.assetCategory ?? "") ||
    "Chỉ vật tư, hoá chất mới quản lý theo lô; thiết bị khác quản lý từng cái, mỗi cái một mã",
};

/** Đổi phân loại thì kiểm lại cách quản lý. */
export const CATEGORY_RULES = { deps: ["trackingType"] };
