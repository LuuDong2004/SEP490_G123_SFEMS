/**
 * Dữ liệu theo năm học: phân công giáo viên, hồ sơ năm học, chuẩn tối thiểu theo năm học và điều chỉnh của
 * trường.
 */

export type Ref = { id: number; code?: string | null; name: string };

export type SchoolYearOption = { id: number; code: string; name: string; startDate: string; endDate: string; current: boolean };

/** Phân công của một cán bộ trong một năm học. */
export type StaffAssignment = {
  id: number;
  schoolId: number;
  schoolYearId: number;
  staffId: number;
  staffCode: string;
  staffName: string;
  staffActive: boolean;
  campusId: number | null;
  campusName: string | null;
  mainSubject: Ref | null;
  subjects: Ref[];
  homeroomClasses: string[];
  note: string | null;
};

export type AssignmentCandidate = { id: number; code: string; name: string; campusId: number | null; mainSubject: Ref | null; subjects: Ref[] };

export type CopyResult = { fromYearId: number; fromYearName: string; copied: number; skipped: number };

/** Trạng thái hồ sơ năm học của trường. Xác nhận rồi vẫn sửa được, hồ sơ ghi lại lần sửa cuối. */
export type ProfileStatus = "DRAFT" | "CONFIRMED";

export const PROFILE_STATUS_LABELS: Record<ProfileStatus, string> = {
  DRAFT: "Đang khai",
  CONFIRMED: "Đã xác nhận",
};

/** Việc còn thiếu của một cơ sở. Phải hết việc còn thiếu mới xác nhận được. */
export type ProfileTodo = { part: "classes" | "teachers" | "rooms" | "equipment" | "adjustments"; text: string; count: number };

export type CampusProfile = {
  campusId: number | null;
  campusName: string;
  primary: boolean;
  classes: number;
  students: number;
  teachers: number;
  assignedTeachers: number;
  rooms: number;
  equipment: number;
  equipmentNoRoom: number;
  pendingAdjustments: number;
  todos: ProfileTodo[];
};

export type YearProfile = {
  schoolId: number;
  schoolName: string;
  schoolYearId: number;
  schoolYearName: string;
  current: boolean;
  status: ProfileStatus;
  confirmedAt: string | null;
  confirmedBy: string | null;
  /** Lần sửa cuối sau khi xác nhận. Trống là chưa sửa gì. */
  editedAt: string | null;
  campuses: CampusProfile[];
  /** Mọi cơ sở đã hết việc còn thiếu. */
  ready: boolean;
  /** Người xem là lãnh đạo trường và năm học chưa xác nhận. */
  canConfirm: boolean;
  canWrite: boolean;
  /**
   * Năm hiện tại mà trường chưa có lớp, dùng cho nút "Khai dữ liệu năm học …". `fromName` là năm được chép
   * sang.
   */
  initYear: { id: number; name: string; fromName: string | null } | null;
};

export type ProgressRow = {
  schoolId: number;
  schoolCode: string;
  schoolName: string;
  levelName: string | null;
  wardName: string | null;
  status: ProfileStatus;
  confirmedAt: string | null;
  editedAt: string | null;
};

export type InitClasses = "PROMOTE" | "COPY" | "EMPTY";

/** Kết quả của học sinh khi sang năm mới. GRADUATE: lớp cuối cấp ra trường. LEAVE: nghỉ hoặc chuyển trường. */
export type StudentOutcome = "PROMOTE" | "REPEAT" | "GRADUATE" | "LEAVE";

export const STUDENT_OUTCOME_LABELS: Record<StudentOutcome, string> = {
  PROMOTE: "Lên lớp",
  REPEAT: "Lưu ban",
  GRADUATE: "Ra trường",
  LEAVE: "Không chuyển",
};

/** Một học sinh trong bảng xem trước: kết quả mặc định và lớp mới theo kết quả đó. */
export type StudentPlan = {
  studentId: number;
  code: string;
  name: string;
  birthDate: string | null;
  gender: "MALE" | "FEMALE" | null;
  fromClass: string;
  grade: string;
  lastGrade: boolean;
  active: boolean;
  outcome: StudentOutcome;
  toClass: string | null;
};

/**
 * Kết quả khởi tạo năm học. `students`: số học sinh chuyển sang năm mới, gồm cả `repeated` (lưu ban).
 * `graduated`: ra trường. `left`: đã nghỉ hoặc chuyển trường.
 * `unplaced`: chưa chuyển được vì lớp mới đã có học sinh (`unplacedClasses`), trường phải thêm tay ở màn Học sinh.
 */
export type InitResult = {
  schools: number;
  classes: number;
  students: number;
  repeated: number;
  graduated: number;
  left: number;
  unplaced: number;
  unplacedClasses: string[];
  assignments: number;
  adjustments: number;
  skippedAdjustments: number;
};

/** Kiểu điều chỉnh của trường. `OUTSIDE` là nhu cầu ngoài thông tư, dùng cho dòng không được phép điều chỉnh. */
export type SchoolAdjustKind = "REDUCE" | "SUBSTITUTE" | "SHARED" | "CHOOSE_IN_GROUP" | "OUTSIDE";

export const SCHOOL_ADJUST_LABELS: Record<SchoolAdjustKind, string> = {
  REDUCE: "Giảm",
  SUBSTITUTE: "Thay thế",
  SHARED: "Dùng chung",
  CHOOSE_IN_GROUP: "Chọn trong nhóm",
  OUTSIDE: "Ngoài thông tư",
};

export type AdjustmentStatus = "ACTIVE" | "PENDING_RECONFIRM" | "EXPIRED";

export type RowAdjustment = {
  id: number;
  kind: SchoolAdjustKind;
  status: AdjustmentStatus;
  reason: string;
  chosen: boolean | null;
  outsideNeed: number | null;
  substituteConfirmed: boolean;
  expiredReason: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
};

/** Một dòng so sánh: một thiết bị ở một cơ sở hoặc cả trường. */
export type YearRow = {
  catalogId: number | null;
  catalogCode: string | null;
  normId: number;
  normCode: string;
  name: string;
  subjectName: string | null;
  unitName: string | null;
  campusId: number | null;
  campusName: string | null;
  /** Kiểu điều chỉnh Sở cho phép trên dòng này. */
  allowedKind: "NONE" | "REDUCE" | "SUBSTITUTE" | "SHARED" | "CHOOSE_IN_GROUP";
  basisText: string | null;
  /** Câu mô tả điều chỉnh Sở cho phép, ví dụ "Giảm còn 1/2 HS". */
  allowedText: string | null;
  requiredTt: number | null;
  requiredAdjusted: number | null;
  current: number;
  lost: number;
  shortageTt: number | null;
  shortageAdjusted: number | null;
  surplus: number | null;
  outsideNeed: number | null;
  proposed: number;
  warning: string | null;
  adjustment: RowAdjustment | null;
};

export type YearStandard = {
  schoolId: number;
  schoolName: string;
  levelCode: string | null;
  schoolYearId: number;
  schoolYearName: string;
  current: boolean;
  /** LIVE: năm hiện tại, tính trực tiếp. RECOMPUTED: năm đã qua, tính theo dữ liệu của năm đó. */
  source: "LIVE" | "RECOMPUTED";
  campusId: number | null;
  campuses: { id: number | null; name: string }[];
  counted: number;
  metTt: number;
  metAdjusted: number;
  percentTt: number;
  percentAdjusted: number;
  shortageTt: number;
  shortageAdjusted: number;
  adjusted: number;
  outside: number;
  unhandled: number;
  canAdjust: boolean;
  rows: YearRow[];
};

export type YearOverviewRow = {
  schoolId: number;
  schoolName: string;
  levelName: string | null;
  status: ProfileStatus;
  percentTt: number;
  percentAdjusted: number;
  adjusted: number;
  outside: number;
  /** Số loại thiết bị còn thiếu, không phải tổng số lượng. */
  shortItemsTt: number;
  shortItemsAdjusted: number;
  hasEquipment: boolean;
};
