/** Bộ tiêu chuẩn thiết bị và Danh mục thiết bị dạy học tối thiểu. */

export const DOCUMENT_ROLE_LABELS: Record<string, string> = {
  main: "Căn cứ chính",
  amendment: "Sửa đổi, bổ sung",
  guidance: "Hướng dẫn thực hiện",
  replacement: "Thay thế",
  correction: "Đính chính",
  reference: "Văn bản hợp nhất / tham khảo",
};

/** Loại của một lần sửa danh mục. */
export const REVISION_KIND_LABELS: Record<string, string> = {
  AMENDMENT: "Sửa đổi, bổ sung",
  CORRECTION: "Đính chính",
};

/** Căn cứ tính số lượng, theo cột "Số lượng" của phụ lục thông tư. */
export const NORM_BASIS_LABELS: Record<string, string> = {
  per_class: "Theo lớp",
  per_student: "Theo nhóm học sinh",
  per_teacher: "Theo giáo viên",
  per_room: "Theo phòng học bộ môn",
  per_room_student: "Theo học sinh trong phòng bộ môn",
  per_school: "Theo trường",
};

type Ref = { id: number; code: string; name: string } | null;

/** Một dòng của Danh mục thiết bị dạy học tối thiểu, ứng với một dòng phụ lục thông tư. */
export type EquipmentNorm = {
  id: number;
  code: string;
  name: string;
  sortOrder: number | null;
  active: boolean;
  note: string | null;
  standard: Ref;
  catalog: Ref;
  equipmentType: Ref;
  subject: Ref;
  unit: Ref;
  roomType: Ref;
  minQuantity: number | null;
  normBasis: string;
  basisSize: number | null;
  quantityText: string | null;
  unitText: string | null;
  gradeLevels: string | null;
  itemNo: string | null;
  sectionName: string | null;
  topic: string | null;
  purpose: string | null;
  description: string | null;
  forTeacher: boolean;
  forStudent: boolean;
  /** Nhóm tự chọn (phương án thay thế, môn thể thao tự chọn), không tính đủ hay thiếu. */
  optional: boolean;
  sourceDocument: { id: number; documentNo: string; documentName: string | null } | null;
  /** Áp dụng từ ngày. */
  effectiveFrom: string;
  /** Thôi áp dụng từ ngày này. Null là còn áp dụng. */
  effectiveTo: string | null;
  /** Dòng bị dòng này thay thế. */
  replacesId: number | null;
  /** Dòng thay thế dòng này. Không có nghĩa là dòng bị bỏ hẳn. */
  replacedById: number | null;
  /** Văn bản căn cứ khi bỏ hoặc thay dòng. */
  endDocument: { id: number; documentNo: string; documentName: string | null } | null;
  adjustment: NormAdjustment;
  createdAt: string;
  updatedAt: string | null;
};

/** Kiểu điều chỉnh của một dòng danh mục tối thiểu, do Sở khai. */
export type AdjustKind = "NONE" | "REDUCE" | "SUBSTITUTE" | "SHARED" | "CHOOSE_IN_GROUP";

export const ADJUST_KIND_LABELS: Record<AdjustKind, string> = {
  NONE: "Không được phép",
  REDUCE: "Giảm",
  SUBSTITUTE: "Thay thế",
  SHARED: "Dùng chung",
  CHOOSE_IN_GROUP: "Chọn trong nhóm",
};

/** Đối tượng tính của mức sau khi giảm, cùng bộ giá trị với `normBasis`. */
export const ADJUST_BASIS_LABELS: Record<string, string> = {
  per_student: "Học sinh",
  per_class: "Lớp",
  per_teacher: "Giáo viên",
  per_room: "Phòng bộ môn",
  per_room_student: "Học sinh trong phòng bộ môn",
  per_school: "Trường",
};

type CatalogRef = { id: number; code: string | null; name: string };

export type NormAdjustment = {
  kind: AdjustKind;
  /** Kiểu Giảm: còn bao nhiêu, theo đối tượng nào, mỗi bao nhiêu đối tượng, với điều kiện gì. */
  quantity: number | null;
  basis: string | null;
  basisSize: number | null;
  condition: string | null;
  /** Kiểu Thay thế: thay bằng thiết bị trong danh mục hoặc hình thức khác. */
  substituteCatalog: CatalogRef | null;
  substituteText: string | null;
  /** Trường đã có thứ thay thế thì không tính thiết bị này nữa. */
  substituteRequired: boolean;
  /** Kiểu Chọn trong nhóm. */
  group: string | null;
  groupPick: number | null;
  /** Câu căn cứ trong thông tư. */
  basisText: string | null;
  /** Kiểu Dùng chung: dùng chung với các thiết bị nào. */
  shared: CatalogRef[];
};

/**
 * Gợi ý điều chỉnh đọc từ ghi chú (`GET /equipment_norms/adjustment-suggestion`). `kind` trống là không có
 * gợi ý.
 */
export type AdjustmentSuggestion = Partial<Omit<NormAdjustment, "kind" | "substituteCatalog" | "shared">> & { kind: AdjustKind | null };

/** Một nhóm của kiểu Chọn trong nhóm (`GET /equipment_norms/adjust-groups`). */
export type AdjustGroup = { name: string; pick: number | null; items: { id: number; name: string }[] };

/** Lọc hiệu lực của màn danh mục tối thiểu. */
export type NormValidity = "active" | "stopped" | "expired" | "all";

export const NORM_VALIDITY_LABELS: Record<NormValidity, string> = {
  active: "Đang hiệu lực",
  stopped: "Ngừng hiệu lực",
  expired: "Hết hiệu lực",
  all: "Tất cả",
};

/** Viết một mức định mức, ví dụ "1 Bộ / 2 học sinh". */
export function ratioLabel(quantity: number | null | undefined, unit: string | null | undefined, size: number | null | undefined,
  basis: string | null | undefined): string {
  if (quantity == null) return "—";
  const per = basis ? ADJUST_BASIS_LABELS[basis]?.toLowerCase() : undefined;
  return `${quantity}${unit ? ` ${unit}` : ""} / ${size && size > 1 ? size : 1}${per ? ` ${per}` : ""}`;
}

/** Số dòng của một môn (`GET /equipment_norms/groups`). */
export type NormSubjectGroup = {
  subjectId: number | null;
  subjectCode: string | null;
  subjectName: string | null;
  /** Số dòng phụ lục. */
  count: number;
  /** Số thiết bị khác nhau. Một thiết bị có thể ghi ở nhiều chủ đề, nhiều lớp. */
  catalogs: number;
};

/** Một lựa chọn của ô lọc Chủ đề (`GET /equipment_norms/topics`). */
export type TopicOption = { subjectId: number | null; subjectName: string | null; kind: "topic" | "section"; value: string; count: number };

/** Các lớp của từng cấp học. */
export const LEVEL_GRADES: Record<string, number[]> = {
  TH: [1, 2, 3, 4, 5],
  THCS: [6, 7, 8, 9],
  THPT: [10, 11, 12],
};

/** "6,7,8,9" thành "Lớp 6–9", "6,8" thành "Lớp 6, 8", trống hoặc đủ cả cấp thành "Mọi lớp". */
export function gradesLabel(gradeLevels: string | null | undefined, level?: string | null): string {
  if (!gradeLevels) return "Mọi lớp";
  const grades = gradeLevels.split(",").map(Number).sort((a, b) => a - b);
  const all = level ? LEVEL_GRADES[level] : undefined;
  if (all && all.length === grades.length && all.every((g) => grades.includes(g))) return "Mọi lớp";
  const contiguous = grades.length > 2 && grades.every((g, i) => i === 0 || g === grades[i - 1] + 1);
  return contiguous ? `Lớp ${grades[0]}–${grades[grades.length - 1]}` : `Lớp ${grades.join(", ")}`;
}

/** Số lượng để hiển thị: lấy nguyên văn của phụ lục, không có thì ghép từ số lượng và căn cứ tính. */
export function quantityLabel(n: Pick<EquipmentNorm, "quantityText" | "minQuantity" | "normBasis" | "basisSize">): string {
  if (n.quantityText) return n.quantityText;
  if (n.minQuantity == null) return "—";
  const per: Record<string, string> = {
    per_class: "lớp",
    per_student: "HS",
    per_teacher: "GV",
    per_room: "PHBM",
    per_room_student: "HS/PHBM",
    per_school: "trường",
  };
  const size = n.basisSize && n.basisSize > 1 ? `${n.basisSize} ` : "";
  return `${n.minQuantity} / ${size}${per[n.normBasis] ?? ""}`.trim();
}
