/** Trường học, khớp với `SchoolResponse` ở backend. */
export type School = {
  id: number;
  code: string;
  /** Mã định danh của Bộ GD&ĐT, duy nhất toàn quốc. Dùng để liên thông dữ liệu ngành. */
  moetCode: string | null;

  /** Mã hai ký tự của trường, dùng khi sinh mã thiết bị. Không phải mã của Bộ. */
  shortCode: string | null;
  /** Trường đã có thiết bị thì mã hai ký tự bị khoá, chỉ có khi mở một trường. */
  shortCodeLocked?: boolean | null;
  name: string;
  departmentOfEducation: {
    id: number;
    code: string;
    name: string;
  } | null;
  /** Cách xác định cơ quan quản lý, chỉ đọc. Rỗng là người dùng tự chọn hoặc chưa có cơ quan. */
  departmentSource: DepartmentSource | null;
  educationLevel: {
    id: number;
    code: string;
    name: string;
    shortName: string | null;
  } | null;
  /** Phường/xã lấy từ danh mục để tổng hợp số liệu theo địa bàn. */
  ward: WardSummary | null;

  /** Địa bàn gõ tay từ trước khi có danh mục, chỉ đọc. Có giá trị mà `ward` rỗng nghĩa là chưa chuẩn hoá. */
  wardText: string | null;
  address: string | null;
  primaryColor: string | null;
  status: SchoolStatus;
  createdAt: string;
  updatedAt: string | null;
};

/** Phường/xã rút gọn, khớp với `SchoolResponse.WardSummary`. */
export type WardSummary = {
  id: number;
  code: string;
  name: string;
};

/** Khớp với `OrgStatus` ở backend. */
export type SchoolStatus = "active" | "inactive";

/**
 * Cách xác định cơ quan quản lý, xếp theo độ tin cậy giảm dần. Nhiều trường được gán bằng suy luận từ địa chỉ,
 * nên phải ghi lại để phân biệt với dữ liệu chắc chắn.
 */
export type DepartmentSource =
  | "phan_cap"
  | "nguon"
  | "nq_1685"
  | "nhieu_chang"
  | "phuong_chia"
  | "quan_cu";

export const DEPARTMENT_SOURCE_LABELS: Record<DepartmentSource, string> = {
  phan_cap: "Theo phân cấp quản lý",
  nguon: "Theo dữ liệu nguồn",
  nq_1685: "Suy từ địa chỉ (NQ 1685)",
  nhieu_chang: "Suy từ địa chỉ, qua nhiều đợt sắp xếp",
  phuong_chia: "Phường cũ đã chia cho nhiều phường mới, hệ thống tạm chọn một phường.",
  quan_cu: "Hồ sơ trường chỉ ghi quận cũ, hệ thống tạm gán về một phường của quận đó.",
};

/** Hai cách gán chỉ là phỏng đoán, màn hình đánh dấu để đối chiếu lại với Sở. */
export const DEPARTMENT_SOURCE_UNCERTAIN: DepartmentSource[] = ["phuong_chia", "quan_cu"];

export const STATUS_LABELS: Record<SchoolStatus, string> = {
  active: "Đang hoạt động",
  inactive: "Đã ngưng",
};



export const STATUS_OPTIONS: { label: string; value: SchoolStatus }[] = [
  { label: "Đang hoạt động", value: "active" },
  { label: "Đã ngưng", value: "inactive" },
];
