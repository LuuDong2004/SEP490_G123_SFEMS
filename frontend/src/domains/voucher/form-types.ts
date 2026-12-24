/**
 * Cấu hình các mục và ô chứng từ của một loại phiếu (`GET /api/voucher_forms/{resource}`).
 * Giá trị nằm trong `details` của phiếu và của từng dòng.
 */
export type DetailFieldKind =
  | "text"
  | "textarea"
  | "date"
  | "time"
  | "integer"
  | "money"
  | "percent"
  | "boolean"
  | "enum"
  | "staff"
  | "room"
  | "school";

export type DetailField = {
  key: string;
  label: string;
  kind: DetailFieldKind;
  max?: number;
  /** Độ dài tối thiểu, ví dụ họ tên 2 đến 100 ký tự. */
  min?: number;
  /**
   * Luật kiểm của ô chữ (`FieldRule` ở backend). Không khai thì ô một dòng là SHORT_TEXT, ô nhiều dòng là
   * LONG_TEXT.
   */
  rule?: string;
  /** `"past"`: ngày không được sau hôm nay. */
  date?: "past";
  required?: boolean;
  wide?: boolean;
  enum?: string;
  /** Ô chọn (`enum`) có mục "Khác" để gõ tay. */
  other?: boolean;
  /** Nguồn gợi ý khi gõ. */
  suggest?: "schoolYear" | "year" | "staff" | "room" | "funding" | "origin";
  /** Lời giải thích hiện ở dấu "?" cạnh nhãn. */
  hint?: string;
  /** Chữ mờ trong ô. Không khai thì là "Nhập" hoặc "Nhập số". */
  placeholder?: string;
  /** Bề rộng tương đối của cột trong bảng con, mặc định 1. */
  grow?: number;
};

export type DetailSection = {
  title: string;
  fields: DetailField[];
  /** Chỉ hiện khi ô `field` của phiếu có giá trị thuộc `in`. */
  when?: { field: string; in: string[] };
  /** Màn của loại phiếu tự đặt các ô này vào khối "Thông tin phiếu", nên khối "Thông tin bổ sung" chung bỏ qua. */
  inline?: boolean;
};

export type VoucherFormConfig = {
  resource: string;
  sections: DetailSection[];
  line: DetailField[];
  lineTables: Record<string, DetailField[]>;
  enums: Record<string, { value: string; label: string }[]>;
  /**
   * Các cấp duyệt đang áp dụng cho loại phiếu. Rỗng là phiếu không cần duyệt.
   * Không có giá trị là loại phiếu không cấu hình được luồng duyệt.
   */
  approvalSteps?: string[];
};

// `{ name, other }` là cán bộ gõ tay ở mục "Người khác", không có id.
export type DetailValue = string | number | boolean | { id: number; name?: string } | { name: string; other: true } | Record<string, unknown>[] | null;
export type Details = Record<string, DetailValue>;
