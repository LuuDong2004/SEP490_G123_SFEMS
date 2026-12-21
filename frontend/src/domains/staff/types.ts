/** Loại nhân sự. */

export const STAFF_TYPE_LABELS: Record<string, string> = {
  teacher: "Giáo viên",
  staff: "Cán bộ",
};

/** Chức vụ, cùng danh sách với danh mục cố định "Chức vụ" (`StaffPosition` ở backend). */
export const POSITION_LABELS: Record<string, string> = {
  HIEU_TRUONG: "Hiệu trưởng",
  PHO_HIEU_TRUONG: "Phó hiệu trưởng",
  TO_TRUONG: "Tổ trưởng chuyên môn",
  GIAO_VIEN: "Giáo viên",
  CAN_BO_THIET_BI: "Cán bộ thiết bị",
  NHAN_VIEN_THU_VIEN: "Nhân viên thư viện",
  KE_TOAN: "Kế toán",
  THU_KHO: "Thủ kho",
  VAN_THU: "Văn thư",
  NHAN_VIEN: "Nhân viên",
  KHAC: "Khác",
};

/** Chức vụ lãnh đạo, quyết định vai mặc định khi cấp tài khoản (`StaffAccountService.defaultRole`). */
export const LEADERSHIP_POSITIONS: ReadonlySet<string> = new Set(["HIEU_TRUONG", "PHO_HIEU_TRUONG"]);

/** Chức vụ của người đứng lớp. Giáo viên chỉ mang các chức vụ này, cán bộ thì không. */
export const TEACHING_POSITIONS: ReadonlySet<string> = new Set(["GIAO_VIEN", "TO_TRUONG"]);

/**
 * Các chức vụ được chọn theo loại nhân sự và quyền của người khai. Hiệu trưởng và phó hiệu trưởng không ràng
 * buộc theo loại nhưng cần quyền `staff:assign_leadership`. `keep` là chức vụ hồ sơ đang có, luôn giữ lại để
 * ô chọn không hiện trống.
 */
export function assignablePositions(
  mayAssignLeadership: boolean,
  staffType?: string | null,
  keep?: string | null,
): Record<string, string> {
  return Object.fromEntries(
    Object.entries(POSITION_LABELS).filter(([code]) => {
      if (code === keep) return true;
      if (LEADERSHIP_POSITIONS.has(code)) return mayAssignLeadership;
      if (!staffType) return true;
      return TEACHING_POSITIONS.has(code) === (staffType === "teacher");
    }),
  );
}
