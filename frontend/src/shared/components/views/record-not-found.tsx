import { useNavigation, useResourceParams } from "@refinedev/core";
import { ArrowLeftIcon, SearchX } from "lucide-react";

import { Button } from "@/shared/ui/button";

type RecordQuery = { error?: unknown; failureReason?: unknown } | undefined;

/**
 * Bản ghi không có: id không tồn tại, đã bị xoá hoặc ngoài phạm vi dữ liệu (backend trả 404 cho cả ba).
 * Đọc cả `failureReason` vì react-query thử lại ba lần rồi mới đặt `isError`.
 */
export function isRecordMissing(query: RecordQuery) {
  const error = (query?.error ?? query?.failureReason) as
    | { statusCode?: number; response?: { status?: number } }
    | null
    | undefined;
  return (error?.statusCode ?? error?.response?.status) === 404;
}

/**
 * Thay cho thân trang khi {@link isRecordMissing}. Trang vẫn tự vẽ phần tiêu đề.
 * @param what tên loại bản ghi viết thường, ví dụ "vai trò", "người dùng"
 */
export function RecordNotFound({ what }: { what: string }) {
  const { list } = useNavigation();
  const { resource } = useResourceParams();

  return (
    <div className="bg-card flex flex-col items-center gap-3 rounded-lg border px-6 py-14 text-center">
      <SearchX className="text-muted-foreground size-8" />
      <div className="space-y-1">
        <h2 className="text-base font-semibold">Không tìm thấy {what}</h2>
        <p className="text-muted-foreground max-w-md text-sm">
          Mục này không còn, hoặc bạn không được xem.
        </p>
      </div>
      {resource?.list ? (
        <Button type="button" variant="outline" onClick={() => list(resource.name, "replace")}>
          <ArrowLeftIcon />
          Về danh sách
        </Button>
      ) : null}
    </div>
  );
}
