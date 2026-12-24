import type { ApprovalStep } from "@/domains/voucher/types";

/** Một loại phiếu trên màn cấu hình luồng phê duyệt (`GET /approval_flows`). */
export type ApprovalFlow = {
  resource: string;
  label: string;
  /** Phân hệ của loại phiếu, màn cấu hình gom theo giá trị này. */
  module: string;
  defaultSteps: ApprovalStep[];
  /** Luồng đang áp dụng. Chưa cấu hình thì là luồng mặc định. */
  steps: ApprovalStep[];
  /** `false`: luồng cố định theo nghiệp vụ (đề xuất mua sắm: trường rồi Sở), chỉ xem. */
  configurable: boolean;
  customized: boolean;
  note: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
};

/** Các bước theo thứ tự cấp, trùng với thứ tự backend lưu. */
export const APPROVAL_STEP_ORDER: ApprovalStep[] = ["SCHOOL", "MANAGING_BODY"];

/** Tên bước trên màn cấu hình: cấp nào duyệt và ai duyệt. */
export const APPROVAL_STEP_TITLES: Record<ApprovalStep, { title: string; who: string }> = {
  SCHOOL: { title: "Trường duyệt", who: "Lãnh đạo trường của phiếu" },
  MANAGING_BODY: { title: "Sở duyệt", who: "Lãnh đạo Sở GD&ĐT" },
};

/** Tên ngắn trên chip. */
export const APPROVAL_STEP_SHORT: Record<ApprovalStep, string> = {
  SCHOOL: "Trường",
  MANAGING_BODY: "Sở",
};
