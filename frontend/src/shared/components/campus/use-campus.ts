import { useList, type BaseRecord } from "@refinedev/core";
import { useMemo, useSyncExternalStore } from "react";

import { getPinnedCampusId, subscribeToAuthorities } from "@/shared/api/session";
import { usePerspective } from "@/shared/hooks/use-perspective";

/** Cơ sở do các API trả về: `/campuses` có `primaryCampus`, `/equipment_items` có `primary`. */
export type CampusLike = {
  id: number;
  name?: string | null;
  primaryCampus?: boolean | null;
  primary?: boolean | null;
  branch?: boolean | null;
};

/** Tham số lọc theo cơ sở thực tế của dòng: theo phòng, không có thì khối nhà, không có thì cơ sở chính. */
export const CAMPUS_FILTER_FIELD = "campus";

export function kindOf(c: CampusLike): "main" | "branch" | "site" {
  return c.primaryCampus || c.primary ? "main" : c.branch ? "branch" : "site";
}

/** Cơ sở mà tài khoản bị giới hạn trong đó, `null` là cả trường. Vẽ lại khi quyền thay đổi. */
export function usePinnedCampusId(): number | null {
  return useSyncExternalStore(subscribeToAuthorities, getPinnedCampusId);
}

/** Các cơ sở còn dùng của một trường. Không truyền `schoolId` thì là trường của tài khoản. */
export function useCampusOptions(schoolId?: number | null, enabled = true): CampusLike[] {
  const { result } = useList<CampusLike & BaseRecord>({
    resource: "campuses",
    filters: [
      ...(schoolId ? [{ field: "school.id", operator: "eq" as const, value: schoolId }] : []),
      { field: "active", operator: "eq" as const, value: true },
    ],
    pagination: { pageSize: 100 },
    sorters: [{ field: "sortOrder", order: "asc" }],
    queryOptions: { enabled },
  });
  return useMemo(() => (result?.data ?? []) as CampusLike[], [result]);
}

/** Có cần hiện cột và bộ lọc Cơ sở không: tài khoản trường, không bị giới hạn, trường có từ hai cơ sở. */
export function useCampusScope(): { show: boolean; campuses: CampusLike[] } {
  const { perspective } = usePerspective();
  const pinned = usePinnedCampusId();
  const school = perspective === "school";
  const campuses = useCampusOptions(null, school);
  return { show: school && pinned == null && campuses.length > 1, campuses };
}

/**
 * Cơ sở thực tế của một dòng: cơ sở ghi trên dòng nếu còn dùng, không thì cơ sở chính.
 * Cùng luật với `FacilityCounting.campusJoins` ở backend.
 */
export function effectiveCampus(own: CampusLike | null | undefined, campuses: CampusLike[]): CampusLike | null {
  if (!campuses.length) return own ?? null;
  const found = own ? campuses.find((c) => c.id === own.id) : undefined;
  return found ?? campuses.find((c) => kindOf(c) === "main") ?? null;
}
