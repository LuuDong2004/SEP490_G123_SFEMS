import { FormHint } from "@/shared/components/form/help-hint";
import {
  FormControl,
  FormItem,
  FormLabel,
} from "@/shared/ui/form";
import { AsyncCombobox } from "@/shared/components/form/async-combobox";
import type { DepartmentOfEducation } from "@/domains/department-of-education/types";
import { MANAGING_BODY_TYPE_SHORT_LABELS } from "@/domains/department-of-education/types";
import type { ManagingBodySummary } from "@/domains/user/types";

/**
 * Ô chọn cơ quan quản lý của tài khoản Sở. Cơ quan quyết định phạm vi dữ liệu tài khoản thấy.
 * Tìm ở backend và tải theo trang vì danh sách dài.
 */

export type ManagingBodyRef = { id: number | null };

type ManagingBodyPickerProps = {
  managingBody: ManagingBodyRef | null | undefined;
  onManagingBodyChange: (value: ManagingBodyRef) => void;
  /** Cơ quan của bản ghi đang sửa, dùng làm nhãn khi chưa tải danh sách. */
  currentManagingBody?: ManagingBodySummary | null;
  /** Bắt buộc chọn: có dấu *, không có dòng "Không thuộc cơ quan nào". */
  required?: boolean;
  error?: string | null;
};

/** Nhãn gồm loại và tên cơ quan. */
function labelOf(body: { type: string; name: string }) {
  const type = MANAGING_BODY_TYPE_SHORT_LABELS[body.type as keyof typeof MANAGING_BODY_TYPE_SHORT_LABELS];
  // Tên đã bắt đầu bằng loại thì không thêm tiền tố.
  return type && !body.name.toLowerCase().startsWith(type.toLowerCase()) ? `${type} · ${body.name}` : body.name;
}

export function ManagingBodyPicker({
  managingBody,
  onManagingBodyChange,
  currentManagingBody,
  required,
  error,
}: ManagingBodyPickerProps) {
  const fallback = currentManagingBody ? labelOf(currentManagingBody) : null;

  return (
    <FormItem>
      <FormLabel required={required || undefined}>Cơ quan quản lý</FormLabel>
      <FormControl>
        <AsyncCombobox<DepartmentOfEducation>
          resource="departments_of_education"
          value={managingBody?.id ?? null}
          onChange={(id) => onManagingBodyChange({ id })}
          labelOf={labelOf}
          fallbackLabel={fallback}
          placeholder="Vui lòng chọn cơ quan"
          searchPlaceholder="Gõ tên Sở..."
          clearable={!required}
          clearLabel="— Không thuộc cơ quan nào —"
        />
      </FormControl>
      <FormHint>Tài khoản thấy dữ liệu của cơ quan này và các trường cơ quan quản lý.</FormHint>
      {error ? <p className="text-destructive-text text-sm">{error}</p> : null}
    </FormItem>
  );
}
