import type { CrudFilter } from "@refinedev/core";
import { useEffect, useRef } from "react";

import { useSchoolYear, yearLabel } from "@/shared/hooks/use-school-year";

/**
 * Lọc danh sách phiếu theo năm học đang chọn ở đầu trang (`schoolYear.id`). Khi bật "Chờ tôi duyệt"
 * thì backend bỏ qua năm học để không sót phiếu của năm cũ.
 * - `core`: trộn vào `refineCoreProps` của bảng.
 * - `empty`: chữ của bảng trống, ghi rõ đang xem năm nào.
 */
export function useYearScope(noun = "phiếu") {
  const { id, year, loading } = useSchoolYear();
  const permanent: CrudFilter[] = id != null ? [{ field: "schoolYear.id", operator: "eq", value: id }] : [];
  const name = yearLabel(year);
  const description = "Đổi năm học ở đầu trang để xem năm khác.";
  return {
    yearId: id,
    core: { filters: { permanent }, queryOptions: { enabled: !loading } },
    empty: name ? {
      title: `Năm học ${name} chưa có ${noun}`,
      description,
      filteredTitle: `Năm học ${name} không có ${noun} nào`,
      filteredDescription: description,
    } : undefined,
  };
}

/** Đổi năm học thì về trang 1, vì năm kia có thể ít trang hơn. */
export function useResetPageOnYear(yearId: number | null, setCurrentPage: (page: number) => void) {
  const seen = useRef(yearId);
  useEffect(() => {
    if (seen.current === yearId) return;
    // Lần đầu có năm (danh mục vừa tải xong) không tính là đổi năm.
    if (seen.current != null) setCurrentPage(1);
    seen.current = yearId;
  }, [yearId, setCurrentPage]);
}
