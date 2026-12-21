import { useCustom } from "@refinedev/core";

import { customResult } from "@/shared/hooks/use-custom-result";
import { API_URL } from "@/shared/api/constants";
import type { CoverageResponse } from "@/domains/row-level-policy/types";

/** Các tài nguyên có quản lý phạm vi dữ liệu, lấy từ `/coverage`. */
export function useManagedResources(): string[] {
  const { result } = useCustom<CoverageResponse>({
    url: `${API_URL}/row_level_policies/coverage`,
    method: "get",
  });

  // Query chưa có dữ liệu trả object rỗng nên phải qua `customResult`.
  const coverage = customResult(result?.data, "resources");
  return (coverage?.resources ?? []).map((resource) => resource.resource);
}
