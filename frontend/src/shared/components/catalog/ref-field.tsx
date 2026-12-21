import { lowerLabel } from "@/shared/lib/label";
import { EquipmentCatalogPicker } from "@/shared/components/catalog/equipment-catalog-picker";
import { StaffPicker, type StaffPrefer, type StaffRow } from "@/shared/components/catalog/staff-picker";
import { AsyncCombobox } from "@/shared/components/form/async-combobox";
import { FormHint } from "@/shared/components/form/help-hint";
import { SEARCH_THRESHOLD, SearchSelect } from "@/shared/components/form/search-select";
import { useCan, useSelect, type CrudFilter } from "@refinedev/core";
import { useMemo } from "react";
import type { Control } from "react-hook-form";

import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/shared/ui/select";
import {
  FormControl,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/shared/ui/form";

/* eslint-disable @typescript-eslint/no-explicit-any */

/** Các resource chọn bằng ô có tìm kiếm, tự tải theo trang nên không tải sẵn danh sách ở đây. */
const SEARCHED = new Set(["equipment_catalogs", "schools"]);

/** Radix không cho `SelectItem` có value rỗng nên cần một giá trị riêng cho "chưa chọn". */
const NONE = "__none__";

export type RefValue = { id: number; code?: string; name: string } | null | undefined;

/**
 * Ô chọn một mục của danh mục khác, lưu vào `{name}.id`. Danh sách chỉ có mục đang hoạt động,
 * mục đang gắn với bản ghi vẫn được ghép thêm vào. Không có quyền đọc thì không gọi API.
 */
export function RefField({
  control,
  name,
  resource,
  label,
  current,
  required,
  validate,
  filters,
  className,
  hideLabel,
  disabledHint,
  emptyHint,
  onPicked,
  hint,
  staffPrefer,
  placeholder,
  labelField = "name",
}: {
  control: Control<any>;
  name: string;
  resource: string;
  label: string;
  current?: RefValue;
  required?: boolean;
  /** Luật kiểm riêng của ô, trả về chuỗi là câu báo lỗi. */
  validate?: (value: any, values: any) => true | string;
  filters?: CrudFilter[];
  className?: string;
  /** Chỉ để nhãn cho trình đọc màn hình, dùng khi khung ngoài đã có tiêu đề. */
  hideLabel?: boolean;
  /** Có giá trị thì khoá ô và hiện câu này, ví dụ "Chọn cấp học trước". */
  disabledHint?: string;
  /** Câu hiện trong ô khi danh sách không có lựa chọn nào, khi đó ô bị khoá. */
  emptyHint?: string;
  /** Gọi khi người dùng chọn một mục, dùng để tự điền các ô phụ thuộc. */
  onPicked?: (item: any) => void;
  /** Nhóm cán bộ xếp lên đầu hộp chọn. */
  staffPrefer?: StaffPrefer;
  /** Lời giải thích hiện ở dấu "?" cạnh nhãn. */
  hint?: string;
  /** Chữ trong ô khi còn trống, dùng khi không chọn cũng có nghĩa, ví dụ "Cả trường". */
  placeholder?: string;
  /** Trường hiện trong ô. Dùng `"code"` khi nhãn ô đã nói loại, ví dụ ô "Năm học" hiện "2026-2027". */
  labelField?: "name" | "code";
}) {
  const mayRead = useCan({ resource, action: "list" }).data?.can ?? false;

  const { options, query: selectQuery } = useSelect({
    resource,
    optionLabel: labelField,
    optionValue: "id",
    sorters: [{ field: "sortOrder", order: "asc" }],
    filters: [...(filters ?? []), { field: "active", operator: "eq", value: true }],
    pagination: { pageSize: resource === "staff" ? 500 : 200 },
    queryOptions: { enabled: mayRead && !disabledHint && !SEARCHED.has(resource) },
  });

  const items = useMemo(() => {
    const list = (options ?? []).map((o: { label: string; value: unknown }) => ({
      value: String(o.value),
      label: o.label,
    }));
    if (!current?.id) return list;
    return list.some((o) => o.value === String(current.id))
      ? list
      : [{ value: String(current.id), label: (labelField === "code" ? current.code : undefined) ?? current.name }, ...list];
  }, [options, current?.id, current?.name, current?.code, labelField]);
  const empty = !!emptyHint && !disabledHint && selectQuery?.isSuccess === true && items.length === 0;
  const lockedHint = disabledHint ?? (empty ? emptyHint : undefined);

  return (
    <FormField
      control={control}
      name={`${name}.id`}
      rules={required || validate ? { ...(required ? { required: `Vui lòng chọn ${lowerLabel(label)}` } : {}), ...(validate ? { validate } : {}) } : undefined}
      render={({ field, fieldState }) => (
        <FormItem className={className}>
          <FormLabel className={hideLabel ? "sr-only" : undefined}>
            {label}
          </FormLabel>
          {hint ? <FormHint>{hint}</FormHint> : null}
          {/* Chọn cán bộ bằng hộp thoại có chức vụ và tổ để phân biệt người trùng tên. */}
          {resource === "staff" ? (
            <StaffPicker
              rows={(selectQuery?.data?.data as StaffRow[] | undefined) ?? []}
              loading={selectQuery?.isLoading}
              value={field.value == null ? null : { id: Number(field.value), name: current?.id === Number(field.value) ? current?.name : undefined }}
              label={label.toLowerCase()}
              disabledHint={disabledHint}
              invalid={!!fieldState.error}
              prefer={staffPrefer}
              onChange={(row) => {
                field.onChange(row ? row.id : null);
                if (row) onPicked?.(row);
              }}
            />
          ) : resource === "equipment_catalogs" ? (
            <EquipmentCatalogPicker
              value={field.value == null ? null : { id: Number(field.value), ...(current?.id === Number(field.value) ? { name: current?.name, code: current?.code } : {}) }}
              filters={filters}
              label={label.toLowerCase()}
              disabledHint={disabledHint}
              invalid={!!fieldState.error}
              required={required}
              onChange={(row) => {
                field.onChange(row ? row.id : null);
                if (row) onPicked?.(row);
              }}
            />
          ) : resource === "schools" ? (
            // Sở thấy hàng trăm trường nên dùng ô có tìm kiếm, tải theo trang.
            <AsyncCombobox<{ id: number; name: string; code?: string }>
              resource="schools"
              value={field.value == null ? null : Number(field.value)}
              onChange={(id) => field.onChange(id)}
              onPick={(row) => onPicked?.(row)}
              labelOf={(s) => s.name}
              fallbackLabel={current?.id === Number(field.value) ? current?.name : null}
              placeholder={lockedHint ?? placeholder ?? `Vui lòng chọn ${lowerLabel(label)}`}
              searchPlaceholder="Gõ tên hoặc mã trường..."
              clearable={!required}
              clearLabel="Bỏ chọn"
              disabled={!!lockedHint}
              invalid={!!fieldState.error}
            />
          ) : items.length > SEARCH_THRESHOLD ? (
            // Danh sách dài thì dùng ô chọn có tìm kiếm.
            <SearchSelect
              options={items}
              value={field.value == null ? null : String(field.value)}
              onChange={(value) => {
                const id = value == null ? null : Number(value);
                field.onChange(id);
                if (onPicked && id != null) {
                  const rows: any[] = (selectQuery?.data?.data as any[]) ?? [];
                  onPicked(rows.find((r) => r.id === id) ?? { id });
                }
              }}
              placeholder={lockedHint ?? placeholder ?? `Vui lòng chọn ${lowerLabel(label)}`}
              disabled={!!lockedHint}
              invalid={!!fieldState.error}
              clearLabel={required ? undefined : "Bỏ chọn"}
            />
          ) : (
          <Select
            disabled={!!lockedHint}
            onValueChange={(value) => {
              // Radix gọi với `""` khi giá trị có trước danh sách lựa chọn. Bỏ qua để không xoá mất giá trị.
              if (value === "") return;
              const id = value === NONE ? null : Number(value);
              // Radix gọi lại với đúng giá trị đang có khi danh sách tải xong. Không phải người dùng chọn nên
              // không gọi `onPicked`.
              const same = id != null && field.value != null && String(field.value) === String(id);
              field.onChange(id);
              if (onPicked && id != null && !same) {
                const rows: any[] = (selectQuery?.data?.data as any[]) ?? [];
                onPicked(rows.find((r) => r.id === id) ?? { id });
              }
            }}
            value={field.value == null ? "" : String(field.value)}
          >
            <FormControl>
              <SelectTrigger className="w-full">
                <SelectValue placeholder={lockedHint ?? placeholder ?? `Vui lòng chọn ${lowerLabel(label)}`} />
              </SelectTrigger>
            </FormControl>
            {/* Phải tự giới hạn chiều cao, vì `SelectContent` mặc định cao bằng cả màn hình khi danh sách dài. */}
            <SelectContent className="max-h-64">
              {/* Ô không bắt buộc thì phải bỏ chọn được. */}
              {!required && field.value != null ? (
                <SelectItem value={NONE} className="text-muted-foreground">Bỏ chọn</SelectItem>
              ) : null}
              {items.map((item) => (
                <SelectItem key={item.value} value={item.value}>
                  {item.label}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          )}
          <FormMessage />
        </FormItem>
      )}
    />
  );
}

