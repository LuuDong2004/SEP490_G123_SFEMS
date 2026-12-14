/** Cấp học, khớp với `EducationLevelResponse` ở backend. */
export type EducationLevel = {
  id: number;
  code: string;
  name: string;
  shortName: string | null;
  sortOrder: number | null;
  active: boolean;
  note: string | null;
  createdAt: string;
  updatedAt: string | null;
};

/** Nhãn của cờ `active`. */
export const ACTIVE_LABELS: Record<"true" | "false", string> = {
  true: "Đang hoạt động",
  false: "Ngừng hoạt động",
};
