/** Phạm vi dữ liệu theo dòng, khớp với `RowLevelPolicyResponse` và `PolicyMetadataResponse` ở backend. */

import { ACTION_LABELS } from "@/domains/permission/types";

/** Cây điều kiện, đúng dạng backend lưu. Chỉ có so sánh trường với giá trị, không gọi được hàm nào. */
export type ScopeNode =
  | { all: ScopeNode[] }
  | { any: ScopeNode[] }
  | { not: ScopeNode }
  | ScopeLeaf;

export type ScopeLeaf = {
  field: string;
  op: string;
  /** `isNull` và `isNotNull` không có giá trị này. */
  value?: ScopeValue;
};

export type ScopeValue = { lit: unknown } | { ctx: string };

/** Cây rỗng, luôn đúng, tức là thấy toàn bộ. */
export const EMPTY_SCOPE: ScopeNode = { all: [] };

export type PolicyKind = "SCOPE" | "FILTER";

export type RowLevelPolicy = {
  id: number;
  kind: PolicyKind;
  /** FILTER không gắn với vai nào (null) nên áp dụng cho mọi người. */
  role: { id: number; code: string; name: string } | null;
  resource: string;
  action: "read" | "write" | "delete";
  name: string;
  policyGroup: string | null;
  description: string | null;
  scope: ScopeNode;
  /**
   * Điều kiện mà dòng phải thoả sau khi ghi. Null thì dùng luôn `scope`.
   * Tách riêng vì có trường hợp được sửa bản nháp và được chuyển nó sang trạng thái khác.
   */
  checkScope: ScopeNode | null;
  enabled: boolean;
  /** Lý do hệ thống phải tắt chính sách này, hiện ngay trên màn hình. */
  invalidReason: string | null;
  source: string;
  createdBy: { id: number; username: string; fullName: string } | null;
  updatedBy: { id: number; username: string; fullName: string } | null;
  createdAt: string;
  updatedAt: string | null;
};

/** Dữ liệu `/metadata` để bộ soạn điều kiện chỉ hiện các lựa chọn hợp lệ. */
export type PolicyMetadata = {
  resource: string;
  defaultScope: "FULL" | "NONE";
  fields: MetadataField[];
  context: MetadataContext[];
  /** Các trường không dùng được trong chính sách `write`, vì giá trị chỉ có sau khi lưu. */
  notCheckSafe: string[];
  /** Các chính sách khai trong code, chỉ xem. */
  designTime: {
    kind: PolicyKind;
    action: string;
    role: string | null;
    name: string;
  }[];
};

export type MetadataField = {
  path: string;
  type: "enum" | "long" | "number" | "boolean" | "date" | "datetime" | "string";
  nullable: boolean;
  /** Các giá trị của enum, có thì ô nhập thành ô chọn. */
  values: string[];
  operators: string[];
  /**
   * Dùng `not` trên trường này có cần cảnh báo không. Trường trống thì phép so sánh không đúng cũng không sai,
   * nên `not(assignee.id = me)` không khớp dòng chưa có người phụ trách.
   */
  warnNotNull: boolean;
};

export type MetadataContext = {
  key: string;
  type: string;
  /** Giá trị là một tập, chỉ dùng được với `in` và `notIn`. */
  collection: boolean;
};

export type CoverageResponse = {
  resources: {
    resource: string;
    defaultScope: "FULL" | "NONE";
    cells: {
      role: string;
      action: string;
      hasScope: boolean;
      risk: "OK" | "UNRESTRICTED" | "CLOSED";
    }[];
  }[];
};

export type ExplainResponse = {
  principal: {
    userId: number;
    organizationId: number | null;
    departmentId: number | null;
    roleCodes: string[];
  };
  resource: string;
  action: string;
  defaultScope: "FULL" | "NONE";
  scopes: ExplainRule[];
  filters: ExplainRule[];
  effective: string;
  warnings: string[];
};

export type ExplainRule = {
  source: string;
  role: string | null;
  name: string;
  reads: string;
  /** Điều kiện sau khi ghi, chỉ có khi khác với `reads`. */
  checks: string | null;
  applies: boolean;
};

export const ACTIONS = ["read", "write", "delete"] as const;

/** Các phép so sánh không cần giá trị, khi đó ẩn ô nhập. */
export const NULLARY_OPERATORS = new Set(["isNull", "isNotNull"]);

/** Các phép so sánh nhận nhiều giá trị. */
export const SET_OPERATORS = new Set(["in", "notIn"]);

/** Các phép so sánh nhận hai mốc. */
export const RANGE_OPERATORS = new Set(["between"]);

/** Nhãn tiếng Việt của từng phép so sánh. */
export const OPERATOR_LABELS: Record<string, string> = {
  eq: "bằng",
  ne: "khác",
  in: "thuộc",
  notIn: "không thuộc",
  lt: "trước",
  lte: "không quá",
  gt: "sau",
  gte: "ít nhất",
  between: "trong khoảng",
  like: "chứa",
  notLike: "không chứa",
  isNull: "trống",
  isNotNull: "không trống",
};

export function operatorLabel(op: string): string {
  return OPERATOR_LABELS[op] ?? op;
}

export { ACTION_LABELS };
export function actionLabel(action: string): string {
  return ACTION_LABELS[action] ?? action;
}

/** Nhãn của từng loại chính sách. */
export const KIND_LABELS: Record<string, string> = {
  SCOPE: "Phạm vi",
  FILTER: "Bộ lọc",
};

export function kindLabel(kind: string): string {
  return KIND_LABELS[kind] ?? kind;
}
