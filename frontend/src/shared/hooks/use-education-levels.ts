import { useCan, useList } from "@refinedev/core";
import { useMemo } from "react";

export type EducationLevelOption = { id: number; code: string; name: string };

/**
 * Các cấp học đang hoạt động trong danh mục. Chỉ có một cấp thì `single` là cấp đó,
 * ô chọn cấp học trên form tự điền và ẩn đi.
 */
export function useEducationLevels() {
  const mayRead = useCan({ resource: "education_levels", action: "list" }).data?.can ?? false;
  const { result, query } = useList<EducationLevelOption & { active?: boolean; sortOrder?: number | null }>({
    resource: "education_levels",
    pagination: { pageSize: 100 },
    sorters: [{ field: "sortOrder", order: "asc" }],
    queryOptions: { enabled: mayRead },
  });
  const levels = useMemo(
    () => (result?.data ?? []).filter((l) => l.active !== false).map((l) => ({ id: l.id, code: l.code, name: l.name })),
    [result],
  );
  const loading = mayRead && query.isLoading;
  return { levels, single: !loading && levels.length === 1 ? levels[0] : null, loading };
}
