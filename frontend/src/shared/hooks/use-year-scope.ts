import type { CrudFilter } from "@refinedev/core";
import { useEffect, useRef } from "react";

import { useSchoolYear, yearLabel } from "@/shared/hooks/use-school-year";

/**
 * Danh sách phiếu theo NĂM HỌC ĐANG LÀM VIỆC (ô năm học trên header): bộ lọc thường trực `schoolYear.id`, lọc ở máy chủ.
 * Bật "Chờ tôi duyệt" thì máy chủ bỏ qua năm học — việc chờ duyệt của năm cũ không được khuất.
 *
 * - `core`: trộn vào `refineCoreProps` của bảng.
 * - `empty`: chữ của bảng trống, nói rõ đang xem năm nào.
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

/** Đổi năm học thì về trang 1 — đang ở trang 3 của năm này mà năm kia chỉ có một trang là bảng trống. */
export function useResetPageOnYear(yearId: number | null, setCurrentPage: (page: number) => void) {
  const seen = useRef(yearId);
  useEffect(() => {
    if (seen.current === yearId) return;
    // Lần đầu có năm (danh mục vừa tải xong) không phải là đổi năm: giữ trang trên địa chỉ.
    if (seen.current != null) setCurrentPage(1);
    seen.current = yearId;
  }, [yearId, setCurrentPage]);
}
