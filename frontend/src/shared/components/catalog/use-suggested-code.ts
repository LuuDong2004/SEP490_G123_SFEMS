import { useCustom } from "@refinedev/core";
import { useEffect } from "react";
import { useFormContext, type FieldValues, type Path, type PathValue, type UseFormReturn } from "react-hook-form";

import { customResult } from "@/shared/hooks/use-custom-result";
import { API_URL } from "@/shared/api/constants";

/**
 * Điền sẵn mã gợi ý vào ô Mã khi thêm mới. Ở đây chưa tăng bộ đếm, backend chỉ tăng khi lưu mà mã vẫn là mã gợi ý.
 * Danh mục chưa có quy tắc thì để trống. Người dùng đã gõ thì không ghi đè.
 */
export function useSuggestedCode<T extends FieldValues & { code: string }>(
  target: string,
  form: Pick<UseFormReturn<T>, "getValues" | "setValue">,
  /** `false` khi form ẩn ô Mã (`hideCode`), để không gọi API. */
  enabled = true,
) {
  const { result } = useCustom<{ code: string | null }>({
    url: `${API_URL}/code_rules/next`,
    method: "get",
    config: { query: { target } },
    queryOptions: { staleTime: 0, gcTime: 0, enabled },
  });
  const suggested = customResult(result?.data, "code")?.code ?? null;

  const { getValues, setValue } = form;
  useEffect(() => {
    if (!suggested) return;
    const code = "code" as Path<T>;
    if (getValues(code)) return;
    setValue(code, suggested as PathValue<T, Path<T>>);
  }, [suggested, getValues, setValue]);

  return suggested;
}

/** Bản component, dùng trong hộp thoại đã có context của form. */
export function SuggestCode({ target }: { target: string }) {
  const form = useFormContext<{ code: string }>();
  useSuggestedCode(target, form);
  return null;
}
