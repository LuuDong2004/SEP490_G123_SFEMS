/** Cơ quan quản lý, khớp với `DepartmentOfEducationResponse` ở backend. */
export type DepartmentOfEducation = {
  id: number;
  code: string;
  name: string;
  province: string | null;
  address: string | null;
  type: ManagingBodyType;
  status: OrgStatus;
  createdAt: string;
  updatedAt: string | null;
};

/** Loại cơ quan quản lý, khớp với `ManagingBodyType` ở backend. */
export type ManagingBodyType = "so" | "khac";

export const MANAGING_BODY_TYPE_LABELS: Record<ManagingBodyType, string> = {
  so: "Sở Giáo dục và Đào tạo",
  khac: "Cơ quan quản lý khác",
};

/** Nhãn ngắn cho cột bảng và chip. */
export const MANAGING_BODY_TYPE_SHORT_LABELS: Record<ManagingBodyType, string> = {
  so: "Sở",
  khac: "Khác",
};

export const MANAGING_BODY_TYPE_OPTIONS: { label: string; value: ManagingBodyType }[] = [
  { label: "Sở Giáo dục và Đào tạo", value: "so" },
  { label: "Cơ quan quản lý khác", value: "khac" },
];

/** Khớp với `OrgStatus` ở backend. */
export type OrgStatus = "active" | "inactive";

export const STATUS_LABELS: Record<OrgStatus, string> = {
  active: "Đang hoạt động",
  inactive: "Đã ngưng",
};



export const STATUS_OPTIONS: { label: string; value: OrgStatus }[] = [
  { label: "Đang hoạt động", value: "active" },
  { label: "Đã ngưng", value: "inactive" },
];
