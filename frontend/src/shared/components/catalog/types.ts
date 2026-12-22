import type { ColumnDef } from "@tanstack/react-table";
import type { ComponentType, ReactNode } from "react";
import type { Control } from "react-hook-form";

/** Một mục danh mục, khớp với `CatalogResponse` ở backend. */
export type CatalogItem = {
  id: number;
  code: string;
  name: string;
  sortOrder: number | null;
  active: boolean;
  note: string | null;
  createdAt: string;
  updatedAt: string | null;
};

export const ACTIVE_LABELS: Record<"true" | "false", string> = {
  true: "Đang hoạt động",
  false: "Ngừng hoạt động",
};

/**
 * Cấu hình một danh mục cho bộ màn dùng chung. `resource` dùng gạch dưới vì đi vào mã quyền và đường dẫn API,
 * `path` dùng gạch nối vì là URL của trang.
 */
export type CatalogConfig = {
  resource: string;
  path: string;
  /** Nhóm con trên menu, là tên resource nhóm khai trong `app/resources`. */
  group: string;
  icon: import("lucide-react").LucideIcon;
  /** Tên danh mục, ví dụ "Đơn vị tính". */
  label: string;
  /** Một câu mô tả danh mục. */
  description: string;
  codeExample: string;
  /** Mã do hệ thống cấp nên ô Mã chỉ đọc. Giá trị là câu giải thích hiện dưới ô. */
  codeReadOnly?: string;
  /** Khoá ô Mã khi sửa. Backend cũng từ chối đổi mã (`codeLocked`). */
  codeLockedOnEdit?: boolean;
  /** Form tự điền mã theo quy tắc mã của trường, vẫn sửa được. */
  codeAuto?: boolean;
  /** Luật riêng cho ô Mã khi mã có dấu hoặc khoảng trắng, ví dụ tên lớp. */
  codePattern?: { value: RegExp; message: string };
  /** Dạng bắt buộc của ô Tên, ví dụ "Năm học 2026-2027". Cùng luật với backend. */
  namePattern?: { value: RegExp; message: string };
  nameExample: string;
  /** Nhãn của ô và cột Tên nếu khác "Tên", ví dụ "Họ tên" cho cán bộ. */
  nameLabel?: string;
  /** Kiểu kiểm của ô Tên, ví dụ `PERSON_NAME` cho họ tên cán bộ. */
  nameRule?: import("@/shared/lib/field-rules").TextRule;
  /** Giới hạn độ dài riêng của danh mục, hẹp hơn giới hạn chung. Phải khớp với backend. */
  codeMax?: number;
  nameMax?: number;
  /** Số ký tự tối thiểu của ô Tên, khớp `min` ở backend (vd. họ tên học sinh 2 ký tự). */
  nameMin?: number;
  noteMax?: number;
  /** Nhãn của ô và cột Mã nếu khác "Mã", ví dụ "Tên lớp". */
  codeLabel?: string;
  /** Ẩn ô Mã trên form vì backend tự gán. Bảng và màn chi tiết vẫn hiện mã. */
  hideCode?: boolean;
  /** Bỏ cột STT, dùng khi mã cũng là số (mã môn) để không có hai cột số cạnh nhau. */
  hideIndex?: boolean;
  /** Thứ tự mặc định của bảng. Không khai thì backend xếp theo thứ tự hiển thị rồi theo tên. */
  defaultSort?: { field: string; order: "asc" | "desc" };
  /** Nhãn của mã trên màn xem chi tiết nếu khác `codeLabel`. */
  codeShowLabel?: string;
  /** Ẩn ô Tên trên form vì tên tự điền từ mã (lớp học: "6A1" thành "Lớp 6A1"). */
  hideName?: boolean;
  /** Ẩn ô Thứ tự trên form vì backend tự xếp. */
  hideSortOrder?: boolean;
  /** Form thêm, sửa mở trang riêng, dùng cho danh mục nhiều trường. Mặc định là hộp thoại. */
  pageForm?: boolean;
  /**
   * Đi cùng `pageForm`: xem chi tiết vẫn là trang riêng, còn thêm và sửa thì mở hộp thoại (vẽ
   * `extra.FormBody`).
   */
  formDialog?: boolean;
  /** Bề rộng ô mã khi giá trị rất ngắn, ví dụ tên lớp "6A1". */
  codeWidth?: string;
  /** Phần riêng của danh mục: trường, cột, ô chi tiết. Không có thì chỉ dùng các trường chung. */
  extra?: CatalogExtra;
  /** Ẩn khỏi menu. Dữ liệu của trường được mở từ màn Trường học. */
  hidden?: boolean;

  /** Số đếm cạnh tên danh mục lấy từ resource khác, ví dụ bộ tiêu chuẩn đếm số thiết bị (`equipment_norms`). */
  countResource?: string;
  /** Bộ lọc thêm khi đếm `countResource`. */
  countFilters?: { field: string; value: string }[];
};

/* eslint-disable @typescript-eslint/no-explicit-any */

/**
 * Phần riêng của một danh mục. Mỗi feature khai trong registry của mình vì `shared/` không được import
 * feature.
 */
export type CatalogExtra = {
  /** Tiêu đề của nhóm ô riêng trên form. */
  section: { title: string; /** Nằm luôn trong khối Thông tin cơ bản, không thành nhóm riêng. */ inline?: boolean };
  /** Giá trị mặc định của các trường riêng khi thêm mới. */
  defaults: Record<string, unknown>;
  /** Các ô nhập riêng. `record` chỉ có ở màn sửa, dùng để ghép giá trị vào ô chọn. */
  Fields: (props: { control: Control<any>; record?: any }) => ReactNode;
  /** Các cột riêng, chèn sau cột Tên. */
  columns: ColumnDef<any, any>[];
  /** Các ô riêng trên màn chi tiết. */
  show: (record: any) => CatalogShowField[];
  /** Các khối dưới thẻ chi tiết (lịch sử, tệp đính kèm). */
  ShowBelow?: (props: { record: any }) => ReactNode;
  /** Các tab đứng sau tab "Thông tin" trong hộp xem. Trang chi tiết dùng `ShowBelow`. */
  ShowTabs?: { key: string; label: string; Content: (props: { record: any }) => ReactNode }[];
  /** Nội dung riêng của tab "Thông tin" trong hộp xem, thay cho lưới ô chung. */
  ShowInfo?: (props: { record: any }) => ReactNode;
  /** Phần đầu riêng của hộp thêm, sửa. `record` trống khi thêm mới hoặc đang tải. */
  FormHeading?: (props: { record?: any; creating: boolean }) => ReactNode;
  /** Phần đầu riêng của hộp xem, đi cùng `FormHeading`. */
  ShowHeading?: (props: { record?: any }) => ReactNode;
  /** Phần thân riêng của hộp xem, thay cho lưới ô chung. */
  ShowBody?: (props: { record: any; /** Báo phần đang mở trong thân hộp. Nút Sửa chỉ hiện khi phần là `"info"`. */ onTab?: (key: string) => void }) => ReactNode;
  /** Dòng nhắc ở chân hộp xem, bên trái nút Đóng. */
  ShowFooterNote?: (props: { record: any }) => ReactNode;
  /** Dòng nhắc ở chân hộp thêm, sửa, bên trái nút Huỷ. */
  FormFooterNote?: (props: { control: any }) => ReactNode;
  /** Thẻ tóm tắt đặt trên dải tab của hộp xem, thay cho tab "Thông tin". */
  ShowSummary?: (props: { record: any }) => ReactNode;
  /**
   * Nội dung riêng của trang chi tiết, dùng cho bản ghi nhiều thông tin như thiết bị. Hộp xem vẫn dùng lưới
   * chung.
   */
  Detail?: (props: { record: any }) => ReactNode;
  /** Trang sửa (`FormBody`) đặt nút Huỷ và Lưu ở đầu trang thay vì thanh dính đáy. */
  saveInHeader?: boolean;
  /** Các khối dưới form sửa, ví dụ tệp đính kèm. */
  EditBelow?: (props: { record: any }) => ReactNode;
  /** Nội dung riêng của form thêm, sửa, thay cho khung chung. Nút Lưu và Huỷ vẫn do trang vẽ. */
  FormBody?: (props: {
    control: any;
    record?: any;
    suggestedCode?: string | null;
    config: CatalogConfig;
    /** Đang nằm trong hộp thoại thì không tự vẽ khung thẻ. */
    inDialog?: boolean;
  }) => ReactNode;
  /** Cỡ hộp thoại thêm, sửa khi có `FormBody`, mặc định `wide`. */
  dialogSize?: "form" | "formFit" | "formWide" | "wide";
  /** Đầu hộp thêm, sửa hiện thêm `icon` và `description` của danh mục. */
  dialogHeader?: boolean;
  /** Cột phải của trang thêm, sửa (đi cùng `FormBody`): thẻ tóm tắt và nút Lưu, thay cho thanh dính đáy. */
  FormSide?: (props: {
    control: any;
    record?: any;
    config: CatalogConfig;
    mode: "create" | "edit";
    submitting: boolean;
    onCancel: () => void;
  }) => ReactNode;
  /** Nút "⋯" trên đầu trang chi tiết, xem `ShowViewHeader.more`. */
  ShowMore?: (props: { record: any }) => ReactNode;
  /** Nút lọc riêng trên thanh công cụ, sau ô tìm. Ghi qua `table.reactTable.setColumnFilters`. */
  ListFilters?: import("react").ComponentType<{ table: any }>;
  /** Nút riêng ở đầu màn danh sách, trước nút Thêm mới. */
  ListActions?: () => ReactNode;
  /** Trường năm học của bản ghi. Có khai thì danh sách chỉ hiện bản ghi của năm học chọn ở đầu trang. */
  yearField?: string;
  /** Các mục thêm (`DropdownMenuItem`) trong menu bánh răng của bảng. */
  ListMenu?: () => ReactNode;
  /** Cột bên trái bảng, ví dụ cây nhóm thiết bị. Bộ lọc báo qua `onFiltersChange` và không hiện thành chip lọc. */
  ListAside?: (props: {
    onFiltersChange: (filters: import("@refinedev/core").CrudFilter[]) => void;
  }) => ReactNode;
  /**
   * Các chế độ xem khác của danh sách, ví dụ thiết bị tổng hợp theo danh mục. Dùng chung bộ lọc với `ListAside`.
   * `drill` mở bảng từng bản ghi với bộ lọc thêm.
   */
  ListViews?: {
    key: string;
    label: string;
    /** Câu giải thích khi rê chuột lên nút chọn chế độ xem. */
    hint?: string;
    render: (ctx: {
      filters: import("@refinedev/core").CrudFilter[];
      drill: (filters: import("@refinedev/core").CrudFilter[], label: string) => void;
    }) => ReactNode;
  }[];
  /** Cột Tên của bảng: đổi tiêu đề, và dòng phụ dưới tên thay cho ghi chú. */
  nameColumn?: { header?: string; subline?: (record: any) => ReactNode };
  /** Ẩn cột "Trạng thái" chung, dùng khi bản ghi có trạng thái nghiệp vụ riêng (thiết bị). */
  hideActiveColumn?: boolean;
  /** Bỏ hẳn cờ hoạt động trên form, màn xem và bảng, vì backend suy ra từ trạng thái riêng (phòng). */
  hideActive?: boolean;
  /** Bản ghi còn sửa được không theo nghiệp vụ, ngoài phần quyền. */
  canEdit?: (record: any) => boolean;
  /** Ẩn nút "Thêm mới" vì bản ghi không được tạo trực tiếp (thiết bị vào sổ qua phiếu ghi tăng). */
  hideCreate?: boolean;
  /** Thay cả màn danh sách bằng màn riêng của feature. Thêm, sửa, xem vẫn dùng các màn chung. */
  ListPage?: import("react").ComponentType<{ config: CatalogConfig }>;
  /** Hộp thoại riêng thay cho hộp thêm, sửa (`CatalogFormDialog`) và hộp xem (`CatalogShowDialog`). */
  RecordDialog?: import("react").ComponentType<{
    state: { mode: "create" | "edit" | "view"; id?: number } | null;
    onClose: () => void;
    onSaved?: (record: { id: number }) => void;
  }>;
  /** Độ rộng cột Mã (px) khi mã dài hơn mặc định, ví dụ mã thiết bị 79.T6.00.TB.007.26. */
  codeSize?: number;
  /** Cột Mã giữ đúng `codeSize`, phần bề rộng dư dành cho cột tên. */
  codeFixed?: boolean;
  /** Cột Mã là mã thiết bị chuẩn, tô đậm số thứ tự bằng `AssetCode`. */
  assetCode?: boolean;
  /** Bản ghi có xoá được không theo trạng thái. Không khai thì chỉ xét quyền. Backend vẫn kiểm tra lại. */
  canDelete?: (record: any) => boolean;
  /** Nhãn của chế độ xem từng bản ghi khi có `ListViews`. */
  itemsLabel?: string;
  /** Câu giải thích của chế độ xem từng bản ghi. */
  itemsHint?: string;
  /**
   * Bảng riêng của feature thay cho bảng từng bản ghi mặc định, ví dụ thiết bị đọc `/api/equipment_items`.
   * Nhận bộ lọc đã gộp của cột trái và chip "Đang xem".
   */
  ItemsView?: import("react").ComponentType<{
    filters: import("@refinedev/core").CrudFilter[];
    fill: boolean;
    externallyFiltered: boolean;
  }>;
};

/** Một ô trên màn / hộp xem chi tiết. */
export type CatalogShowField = {
  label: string;
  value: ReactNode;
  /** Số cột chiếm trong lưới, khớp với ô nhập trên form. */
  span?: 2 | 3 | 4;
  /** Bắt đầu hàng mới ở hộp xem. */
  newRow?: boolean;
  /** Nhóm của ô, trùng với nhóm trên form sửa. Mã và Tên vào nhóm đầu, Ghi chú vào nhóm cuối. */
  group?: string;
  /** Biểu tượng của nhóm, khai ở ô đầu của nhóm. */
  groupIcon?: ComponentType<{ className?: string }>;
};
