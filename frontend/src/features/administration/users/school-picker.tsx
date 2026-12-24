import { FormHint } from "@/shared/components/form/help-hint";
import {
  FormControl,
  FormItem,
  FormLabel,
} from "@/shared/ui/form";
import { AsyncCombobox } from "@/shared/components/form/async-combobox";
import type { School } from "@/domains/school/types";
import type { SchoolSummary } from "@/domains/user/types";

/** Ô chọn trường của tài khoản. Tìm ở backend và tải theo trang vì có hơn 1.000 trường. */

export type SchoolRef = { id: number | null };

type SchoolPickerProps = {
  school: SchoolRef | null | undefined;
  onSchoolChange: (value: SchoolRef) => void;
  /** Trường của bản ghi đang sửa, dùng làm nhãn khi chưa tải hoặc không có quyền đọc danh sách trường. */
  currentSchool?: SchoolSummary | null;
  /** Bắt buộc chọn: có dấu *, không có dòng "Không thuộc trường nào". */
  required?: boolean;
  error?: string | null;
};

export function SchoolPicker({
  school,
  onSchoolChange,
  currentSchool,
  required,
  error,
}: SchoolPickerProps) {
  return (
    <FormItem>
      <FormLabel required={required || undefined}>Trường công tác</FormLabel>
      <FormControl>
        <AsyncCombobox<School>
          resource="schools"
          value={school?.id ?? null}
          onChange={(id) => onSchoolChange({ id })}
          // Kèm mã trường vì có trường trùng tên.
          labelOf={(s) => s.name}
          fallbackLabel={currentSchool?.name ?? null}
          placeholder="Vui lòng chọn trường"
          searchPlaceholder="Gõ tên hoặc mã trường..."
          clearable={!required}
          clearLabel="— Không thuộc trường nào —"
        />
      </FormControl>
      <FormHint>
        Tài khoản chỉ thấy dữ liệu của trường này. Để trống thì không thấy dữ
        liệu của trường nào.
      </FormHint>
      {error ? <p className="text-destructive-text text-sm">{error}</p> : null}
    </FormItem>
  );
}
