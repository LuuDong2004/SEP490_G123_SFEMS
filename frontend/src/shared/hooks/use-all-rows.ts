import { useDataProvider, type BaseRecord, type CrudFilter } from "@refinedev/core";
import { useQuery } from "@tanstack/react-query";

const STEP = 200;

/**
 * Đọc mọi dòng của một resource theo từng trang, cho hộp chọn lọc tiếp ở trình duyệt. `useList` với cỡ trang
 * cố định sẽ thiếu dòng.
 */
export function useAllRows<T extends BaseRecord>(resource: string, filters: CrudFilter[], enabled: boolean) {
  const dataProvider = useDataProvider();
  return useQuery({
    queryKey: [resource, "all-rows", filters],
    enabled,
    retry: false,
    // Luôn đọc lại khi mở hộp, vì khoá này không được Refine làm mới khi có bản ghi mới.
    staleTime: 0,
    queryFn: async ({ signal }) => {
      const all: T[] = [];
      for (let page = 1; ; page++) {
        const res = await dataProvider().getList<T>({
          resource, filters, pagination: { currentPage: page, pageSize: STEP, mode: "server" }, meta: { signal },
        });
        all.push(...res.data);
        if (res.data.length < STEP || all.length >= res.total) return all;
      }
    },
  });
}
