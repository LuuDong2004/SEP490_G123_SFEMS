/* eslint-disable @typescript-eslint/no-explicit-any -- control của form danh mục chung là Control<any> */
import { useCustom } from "@refinedev/core";
import { useEffect } from "react";
import { useFormContext, useWatch, type Control } from "react-hook-form";

import { API_URL } from "@/shared/api/constants";
import { customResult } from "@/shared/hooks/use-custom-result";

/** Quy tắc mã đang áp cho một loại của trường (`GET /school_code_rules`). */
export type SchoolCodeRule = {
  target: "rooms" | "buildings" | "campuses" | "staff" | "subject_teams";
  label: string;
  prefix: string | null;
  numberLength: number;
  startNumber: number;
  /** `false` là đang dùng mặc định, trường chưa khai. */
  custom: boolean;
  /** Mã sẽ cấp cho bản ghi kế tiếp. */
  next: string | null;
};

/**
 * Điền ô Mã của form thêm mới bằng mã kế tiếp từ `/school_code_rules/next`. Khi lưu backend cấp lại nên hai người
 * thêm cùng lúc không trùng mã.
 * Form sửa thì giữ mã đã có.
 */
export function useSchoolNextCode(
  target: SchoolCodeRule["target"],
  control: Control<any>,
  record: unknown,
) {
  const { setValue } = useFormContext();
  const schoolId = useWatch({ control, name: "school.id" });
  const query: Record<string, string> = { target };
  if (schoolId) query["school.id"] = String(schoolId);
  const { result } = useCustom<{ code: string | null }>({
    url: `${API_URL}/school_code_rules/next`,
    method: "get",
    config: { query },
    // Chưa chọn trường mà gọi thì backend trả 422.
    queryOptions: { enabled: !record && !!schoolId, staleTime: 0, gcTime: 0, retry: false },
  });
  const code = customResult(result?.data, "code")?.code;
  useEffect(() => {
    if (record || code === undefined) return;
    setValue("code", code ?? "", { shouldDirty: true, shouldValidate: !!code });
  }, [record, code, setValue]);
  return code;
}
