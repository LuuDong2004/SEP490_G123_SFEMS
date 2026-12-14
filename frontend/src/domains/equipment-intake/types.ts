/** Phiếu ghi tăng thiết bị: kiểu dữ liệu và nhãn. Mã các giá trị cố định giữ như backend. */

import type { VoucherBase } from "@/domains/voucher/types";

/** Cách quản lý của thiết bị, quyết định một dòng phiếu sinh ra từng thiết bị hay một lô. */
export type TrackingType = "serial" | "bulk";

/** Câu mô tả dòng phiếu sẽ ghi tăng những gì khi duyệt. */
export function intakeLineOutcome(trackingType: string | undefined, quantity: number, unitName?: string): string {
  if (quantity <= 0) return "Không ghi tăng (không nhận được cái nào)";
  return trackingType === "bulk"
    ? `Ghi tăng 1 lô vật tư, số lượng ${quantity.toLocaleString("vi-VN", { useGrouping: false })}${unitName ? ` ${unitName}` : ""}, chung một mã`
    : `Ghi tăng ${quantity} thiết bị, mỗi cái một mã`;
}

/** Một hoá đơn (chứng từ) của phiếu ghi tăng. */
export type IntakeDocument = {
  id: number;
  docNo: number;
  supplier: string | null;
  taxCode: string | null;
  /** Số điện thoại hoặc email của nhà cung cấp. */
  contact: string | null;
  documentNo: string | null;
  documentDate: string | null;
  fundingSource: string | null;
  fundingNote: string | null;
  acquisitionMethod: { id: number; code?: string | null; name?: string | null } | null;
  acquisitionNote: string | null;
};

export type IntakeLine = {
  /** Hoá đơn của dòng. */
  documentId?: number | null;
  id: number | null;
  lineNo: number;
  catalog: { id: number; code: string; name: string } | null;
  name: string;
  trackingType: TrackingType;
  unit: { id: number; code: string; name: string } | null;
  physicalOrDigital: string;
  assetCategory: string | null;
  documentQuantity: number;
  receivedQuantity: number;
  varianceReason: string | null;
  unitPrice: number | null;
  amount: number | null;
  room: { id: number; code: string; name: string } | null;
  generatedCount: number;
  /** Thông tin riêng của dòng. Null thì lấy theo đầu phiếu. */
  supplier: string | null;
  documentNo: string | null;
  documentDate: string | null;
  fundingSource: string | null;
  /** Ghi rõ khi nguồn kinh phí là "Nguồn hợp pháp khác". */
  fundingNote: string | null;
  /** Ghi rõ khi hình thức mua sắm là "Khác". */
  acquisitionNote?: string | null;
  acquisitionMethod: { id: number; name: string } | null;
  warrantyMonths: number | null;
  /** Model và hãng của lô hàng này, khai ở dòng vì mỗi lần mua một khác. */
  model: string | null;
  manufacturer: string | null;
  /** Cấu hình, công suất, xuất xứ, gõ tự do. */
  otherInfo?: string | null;
  /** Hạn sử dụng của lô vật tư, hoá chất. Thiết bị từng cái thì luôn null. */
  expiryDate: string | null;
  /**
   * Quy cách bao bì, chỉ phiếu cũ còn có. Khi đó `stockQuantity` là số lượng đã quy đổi về đơn vị của danh
   * mục.
   */
  packUnit: { id: number; code?: string; name: string } | null;
  packSize: number | null;
  stockQuantity: number | null;
  /** Số serial khai lúc nhận hàng, gán theo thứ tự cho các thiết bị sinh ra khi duyệt. */
  serialNumbers?: string[];
};

/** Phiếu nghiệp vụ đã sinh ra phiếu ghi tăng: đề xuất mua sắm hoặc biên bản kiểm kê. */
export type IntakeSource = { resource: string; id: number | null; code: string | null };

export type EquipmentIntake = VoucherBase & {
  intakeDate: string;
  documentNo: string | null;
  documentDate: string | null;
  supplier: string | null;
  fundingSource: string | null;
  /** Nguồn hình thành của cả phiếu, quyết định dòng được chọn nguồn kinh phí nào. */
  originSource: { id: number; code?: string; name: string; systemKey?: string } | null;
  originNote: string | null;
  /** Năm học của lần ghi tăng. */
  schoolYear: { id: number; code?: string; name: string } | null;
  /** Null nghĩa là phiếu lập tay. */
  source: IntakeSource | null;
  acquisitionMethod: { id: number; name: string } | null;
  warrantyMonths: number | null;
  /** Lúc lãnh đạo trường duyệt, cũng là lúc ghi tăng. */
  confirmedAt: string | null;
  lines: IntakeLine[];
  documents?: IntakeDocument[];
  lineCount: number;
  /** Số loại thiết bị khác nhau. Một thiết bị tách hai đơn giá vẫn là một loại. */
  kindCount?: number;
  /** Tổng số lượng thực nhận. Null khi các dòng khác đơn vị tính. */
  totalReceived: number | null;
  totalAmount: number | null;
  generatedCount: number;
  createdAt: string;
  updatedAt: string | null;
  /** Người lập phiếu: `code` là tên đăng nhập, `name` là họ tên. */
  createdBy: { id: number; code: string; name: string } | null;
  _can?: Record<string, boolean>;
};

