import { useCustom, useShow } from "@refinedev/core";
import { useState } from "react";
import { useSearchParams } from "react-router";

import { LoadingOverlay } from "@/shared/components/layout/loading-overlay";
import { ShowView, ShowViewHeader } from "@/shared/components/views/show-view";
import { isRecordMissing, RecordNotFound } from "@/shared/components/views/record-not-found";
import { API_URL } from "@/shared/api/constants";
import { customResult } from "@/shared/hooks/use-custom-result";
import type { School } from "@/domains/school/types";
import { type SchoolStats } from "@/features/organization/explorer/panels";
import { SchoolWorkspace } from "@/features/organization/explorer/school-workspace";
import { QueryError } from "@/shared/components/query-error";
import { currentPortal } from "@/shared/api/portal";
import { SchoolYearStatus } from "@/features/organization/school-year/year-status";

/**
 * Trang riêng của một trường (`/schools/show/:id`). Số liệu đọc từ `school_overview/{id}`, cùng nguồn với màn Tổng
 * quan.
 */
export const SchoolShow = () => {
  const { result: record, query } = useShow<School>({});
  const { isLoading } = query;

  // Tab nằm trên địa chỉ để liên kết mở đúng bảng, cây ở màn Tổng quan cũng dùng.
  const [params, setParams] = useSearchParams();
  const [fallbackTab, setFallbackTab] = useState("classes");
  const tab = params.get("tab") ?? fallbackTab;
  const setTab = (t: string) => {
    setFallbackTab(t);
    setParams(
      (p) => {
        p.set("tab", t);
        return p;
      },
      { replace: true }
    );
  };

  // Không khai kiểu cho `useCustom` vì nó đòi `id` khác rỗng, còn `SchoolStats` có `id` rỗng ở dòng tổng.
  // Đọc qua `customResult` vì khi chưa có dữ liệu `useCustom` trả một đối tượng rỗng, không phải `undefined`.
  const { result: statsResult, query: statsQuery } = useCustom({
    url: `${API_URL}/school_overview/${record?.id}`,
    method: "get",
    queryOptions: { enabled: Boolean(record?.id) },
  });
  const stats = customResult(statsResult?.data as SchoolStats | undefined, "name");

  // Mở id không tồn tại hoặc ngoài phạm vi thì báo "Không tìm thấy".
  if (isRecordMissing(query)) {
    return (
      <ShowView>
        <ShowViewHeader canEdit={false} canDelete={false} />
        <RecordNotFound what="trường" />
      </ShowView>
    );
  }

  return (
    <ShowView>
      <ShowViewHeader />
      {/* Cơ quan quản lý thấy tình trạng hồ sơ năm học của trường ở popup góc dưới, đóng được. Tài khoản trường dùng
          tab "Năm học". */}
      {record?.id != null && currentPortal() !== "school" ? <SchoolYearStatus schoolId={Number(record.id)} /> : null}
      {(query.isError || statsQuery.isError) && !stats ? (
        <QueryError
          error={query.error ?? statsQuery.error}
          onRetry={() => void (query.isError ? query.refetch() : statsQuery.refetch())}
          retrying={query.isFetching || statsQuery.isFetching}
        />
      ) : (
      <LoadingOverlay loading={isLoading || !stats}>
        {stats ? <SchoolWorkspace stats={stats} tab={tab} onTab={setTab} /> : <div className="min-h-64" />}
      </LoadingOverlay>
      )}
    </ShowView>
  );
};
