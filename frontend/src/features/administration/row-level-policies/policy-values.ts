import type { PolicyFormValues } from "@/features/administration/row-level-policies/policy-form";
import { EMPTY_SCOPE } from "@/domains/row-level-policy/types";

/** Giá trị mặc định của form chính sách. Phải khai kiểu vì `useForm` lấy kiểu của form từ `defaultValues`. */
export const DEFAULT_POLICY: PolicyFormValues = {
  kind: "SCOPE",
  role: { id: null },
  resource: "",
  action: "read",
  name: "",
  policyGroup: "",
  description: "",
  // Mặc định chưa giới hạn gì.
  scope: EMPTY_SCOPE,
  // null là kiểm bằng cùng điều kiện (mặc định an toàn). Cây rỗng là cho phép mọi trạng thái sau khi ghi.
  checkScope: null,
  enabled: true,
};

/** Chuẩn hoá giá trị trước khi gửi: loại `FILTER` luôn gửi vai null, API từ chối `FILTER` có vai. */
export function normalize(values: PolicyFormValues): PolicyFormValues {
  return {
    ...values,
    role: { id: values.kind === "FILTER" ? null : (values.role?.id ?? null) },
    // Chỉ `write` có điều kiện kiểm sau khi ghi, hành động khác thì bỏ.
    checkScope: values.action === "write" ? (values.checkScope ?? null) : null,
  };
}
