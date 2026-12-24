import { useList, useOne } from "@refinedev/core";
import { useEffect } from "react";
import { useFormContext, useWatch, type Control } from "react-hook-form";

import { Lock } from "lucide-react";

import { RefField } from "@/shared/components/catalog/ref-field";
import { Input } from "@/shared/ui/input";
import { Label } from "@/shared/ui/label";
import { isScopedResource } from "@/shared/api/session";

/* eslint-disable @typescript-eslint/no-explicit-any */

/**
 * Ô Trường của dữ liệu thuộc trường. Màn sửa thì khoá.
 * Màn thêm là ô chọn, trừ tài khoản chỉ thấy đúng một trường thì điền sẵn và khoá. Xét theo phạm vi dòng của
 * resource schools, không xét số dòng của danh sách.
 * Backend cũng tự điền khi không gửi `school.id` (`SchoolOwnedService.resolveSchool`).
 */
export function SchoolField({
  control,
  record,
  hideWhenFixed,
  hideWhenLocked,
  wide,
  required,
}: {
  control: Control<any>;
  record?: any;
  /** Trường đã cố định (sửa, tài khoản một trường, mở từ màn của một trường) thì không vẽ ô, chỉ giữ giá trị. */
  hideWhenFixed?: boolean;
  /** Chỉ ẩn khi ô bị khoá (màn sửa, tài khoản một trường). Người phải chọn trường thì vẫn thấy ô. */
  hideWhenLocked?: boolean;
  /** Ô rộng hết ô lưới chứa nó. Mặc định tối đa `max-w-md`. */
  wide?: boolean;
  /** Ô bắt buộc: có dấu * và câu nhắc khi bỏ trống. */
  required?: boolean;
}) {
  // Trường điền sẵn từ màn Tổng quan (?school.id=): nạp tên ngay để ô chọn Radix hiện đúng, không chờ danh sách trường.
  const presetId = useWatch({ control, name: "school.id" });

  const scoped = isScopedResource("schools");
  const { result: reachable } = useList<any>({
    resource: "schools",
    pagination: { pageSize: 1 },
    queryOptions: { enabled: !record && scoped },
  });
  const onlySchool = scoped && reachable?.total === 1 ? reachable.data[0] : undefined;

  // Trường tự điền đã có tên trong `reachable` nên không cần đọc lại.
  const { result: preset } = useOne<any>({
    resource: "schools",
    id: presetId ?? "",
    queryOptions: { enabled: !record && !onlySchool && !!presetId },
  });

  const { setValue } = useFormContext();
  useEffect(() => {
    if (onlySchool && presetId !== onlySchool.id) {
      setValue("school.id", onlySchool.id, { shouldDirty: false });
    }
  }, [onlySchool, presetId, setValue]);

  if (hideWhenFixed && (record || onlySchool || presetId)) return null;
  if (hideWhenLocked && (record || onlySchool)) return null;

  if (record || onlySchool) {
    // Ô khoá vẫn dùng khung của ô nhập để thẳng hàng với các ô khác.
    const why = record ? "Không đổi được trường sau khi tạo" : "Tài khoản của bạn chỉ thuộc trường này";
    return (
      <div className="grid gap-2">
        <Label htmlFor="school-readonly">Trường</Label>
        <div className={wide ? "relative" : "relative sm:max-w-md"} title={why}>
          <Input
            id="school-readonly"
            readOnly
            tabIndex={-1}
            aria-readonly
            value={record ? (record.school?.name ?? "Chưa gắn trường") : onlySchool.name}
            className="bg-muted text-muted-foreground cursor-not-allowed pe-9 focus-visible:bg-muted"
          />
          <Lock className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 size-4 -translate-y-1/2" />
        </div>
      </div>
    );
  }
  return (
    <RefField
      control={control}
      name="school"
      resource="schools"
      label="Trường"
      required={required}
      current={preset ? { id: preset.id, name: preset.name } : undefined}
      className={wide ? undefined : "sm:max-w-md"}
    />
  );
}

export const schoolColumn = {
  id: "school",
  header: "Trường",
  enableSorting: false,
  // Tên trường dài thì cắt.
  size: 200,
  cell: ({ row }: any) => (
    <span className="block max-w-56 truncate" title={row.original.school?.name ?? undefined}>
      {row.original.school?.name ?? <span className="text-muted-foreground">Chưa gắn trường</span>}
    </span>
  ),
};
