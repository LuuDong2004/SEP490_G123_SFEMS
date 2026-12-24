import { useList } from "@refinedev/core";
import { useQuery } from "@tanstack/react-query";
import { useMemo } from "react";

import { kyInstance } from "@/shared/api/data";
import type { OriginRule } from "@/domains/equipment/types";

/** `systemKey` là tên luật (MUA_SAM, PHAN_BO), `code` là mã hiển thị (NG001). */
export type OriginOption = { id: number; code: string; name: string; systemKey?: string };

/**
 * Các nguồn hình thành và luật của từng nguồn, giữ lâu trong bộ đệm vì gần như không đổi.
 * `ruleOf(id)` nhận id của dòng danh mục và trả luật của dòng đó.
 */
export function useOriginRules(enabled = true) {
  const { result } = useList<OriginOption>({
    resource: "origin_sources",
    pagination: { pageSize: 50 },
    sorters: [{ field: "sortOrder", order: "asc" }],
    queryOptions: { enabled, staleTime: 5 * 60_000 },
  });
  const { data } = useQuery({
    queryKey: ["origin_sources", "rules"],
    queryFn: ({ signal }) => kyInstance.get("origin_sources/rules", { signal }).json<OriginRule[]>(),
    enabled,
    staleTime: 30 * 60_000,
  });
  return useMemo(() => {
    const origins = (result?.data ?? []) as OriginOption[];
    const rules = Array.isArray(data) ? data : [];
    const byCode = new Map(rules.map((r) => [r.code, r]));
    const ruleOf = (id: unknown): OriginRule | undefined => {
      const origin = origins.find((o) => String(o.id) === String(id ?? ""));
      return origin?.systemKey ? byCode.get(origin.systemKey) : undefined;
    };
    return { origins, rules, ruleOf };
  }, [result, data]);
}
