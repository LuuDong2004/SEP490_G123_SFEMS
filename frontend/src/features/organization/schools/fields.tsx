import { useCan, useList, useSelect } from "@refinedev/core";
import { useEffect, useMemo } from "react";
import { useFormContext, useWatch, type Control } from "react-hook-form";

import { Input } from "@/shared/ui/input";
import { maxLengthOf, mergeRules, textRules } from "@/shared/lib/field-rules";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/shared/ui/select";
import { FormSection } from "@/shared/components/form/form-section";
import { SuggestCode } from "@/shared/components/catalog/use-suggested-code";
import { ColorPicker } from "@/features/organization/schools/color-picker";
import { LogoField, type LogoValue } from "@/features/organization/schools/logo-field";
import { WardCombobox } from "@/features/organization/schools/ward-combobox";
import { AsyncCombobox } from "@/shared/components/form/async-combobox";
import {
  MANAGING_BODY_TYPE_SHORT_LABELS,
  type DepartmentOfEducation as DepartmentOfEducationRow,
} from "@/domains/department-of-education/types";
import {
  FormControl,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/shared/ui/form";
import { STATUS_OPTIONS, type School, type SchoolStatus } from "@/domains/school/types";

/**
 * Dữ liệu của form, khớp `SchoolRequest`, `SchoolPatchRequest`. Hai tham chiếu là đối tượng lồng như API trả về nên
 * màn sửa chỉ cần `reset(record)`.
 */
export type SchoolFormValues = {
  code: string;
  name: string;
  departmentOfEducation: { id: number | null };
  educationLevel: { id: number | null };
  shortCode: string;
  moetCode: string;
  ward: { id: number | null };
  /** Chỉ đọc: tên phường, xã gõ tay từ trước khi có danh mục. */
  wardText?: string | null;
  address: string;
  primaryColor: string;
  status: SchoolStatus;
  /** Logo gửi riêng sau khi lưu trường, xem `saveSchoolLogo`. */
  logo?: LogoValue;
};

export const DEFAULT_VALUES: SchoolFormValues = {
  code: "",
  name: "",
  departmentOfEducation: { id: null },
  educationLevel: { id: null },
  shortCode: "",
  moetCode: "",
  ward: { id: null },
  wardText: null,
  address: "",
  primaryColor: "",
  status: "active",
};

/**
 * Các ô nhập của trường học, dùng chung cho màn thêm và sửa.
 * `record` chỉ có ở màn sửa, để ghép giá trị hiện tại vào danh sách của ô chọn (xem `mergeCurrent`).
 */
export function SchoolFields({
  control,
  record,
  compact,
}: {
  control: Control<SchoolFormValues>;
  record?: School;
  /** Bố cục gọn cho hộp thoại. */
  compact?: boolean;
}) {
  // Tên địa bàn gõ tay, hiện trên nút chọn khi bản ghi chưa ghép được với phường, xã nào.
  const watchedWardText = useWatch({ control, name: "wardText" }) ?? record?.wardText ?? null;

  const mayReadLevels =
    useCan({ resource: "education_levels", action: "list" }).data?.can ?? false;

  const { options: levelOptions } = useSelect({
    resource: "education_levels",
    optionLabel: "name",
    optionValue: "id",
    sorters: [{ field: "sortOrder", order: "asc" }],
    queryOptions: { enabled: mayReadLevels },
  });

  /**
   * Ghép giá trị của bản ghi vào danh sách thay vì chờ danh sách tải xong.
   * `Select` của Radix chỉ so `value` với các item đang có, item tới sau không được so lại. Thiếu bước này ô chọn
   * hiện trống và bấm Lưu là mất dữ liệu.
   */
  const levelItems = useMemo(
    () => mergeCurrent(levelOptions, record?.educationLevel),
    [levelOptions, record?.educationLevel],
  );

  // Khi thêm mới, ô nào chỉ có một lựa chọn thì điền sẵn.
  const mayReadBodies = useCan({ resource: "departments_of_education", action: "list" }).data?.can ?? false;
  const { result: bodyList } = useList<DepartmentOfEducationRow>({
    resource: "departments_of_education",
    pagination: { currentPage: 1, pageSize: 2 },
    queryOptions: { enabled: mayReadBodies && !record },
  });
  const { getValues, setValue } = useFormContext<SchoolFormValues>();
  const onlyBody = bodyList?.total === 1 ? bodyList.data[0] : undefined;
  const onlyLevel = levelOptions.length === 1 ? Number(levelOptions[0].value) : undefined;
  useEffect(() => {
    if (record) return;
    if (onlyBody && getValues("departmentOfEducation.id") == null) {
      setValue("departmentOfEducation.id", Number(onlyBody.id), { shouldDirty: true });
    }
    if (onlyLevel != null && getValues("educationLevel.id") == null) {
      setValue("educationLevel.id", onlyLevel, { shouldDirty: true });
    }
  }, [record, onlyBody, onlyLevel, getValues, setValue]);


  return (
    <div
      className={
        compact
          ? "grid gap-x-8 gap-y-5 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]"
          : "space-y-8"
      }
    >
      {/* Trong hộp thoại thì hai cột để không phải cuộn. */}
      <div className={compact ? "space-y-5" : "space-y-8"}>
      <FormSection title="Thông tin cơ bản" compact={compact}>
          <div className="grid gap-5 sm:grid-cols-[minmax(0,1fr)_minmax(0,2fr)]">
          {/* Mã trường gợi ý theo quy tắc sinh mã "schools" (TR0001…), sửa được. Để trống thì backend tự cấp. */}
          {record ? null : <SuggestCode target="schools" />}
          <FormField
            control={control}
            name="code"
            rules={mergeRules(textRules("CODE", "Mã trường"), record ? { required: "Vui lòng nhập mã trường" } : undefined)}
            render={({ field }) => (
              <FormItem>
                <FormLabel required={!!record}>Mã trường</FormLabel>
                <FormControl>
                  <Input
                    {...field}
                    value={field.value ?? ""}
                    placeholder={record ? undefined : "Để trống: tự cấp"}
                    maxLength={maxLengthOf("CODE")}
                    className="font-mono"
                  />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          <FormField
            control={control}
            name="name"
            rules={mergeRules(textRules("NAME", "Tên trường"), { required: "Vui lòng nhập tên trường" })}
            render={({ field }) => (
              <FormItem>
                <FormLabel>Tên trường</FormLabel>
                <FormControl>
                  <Input
                    {...field}
                    value={field.value ?? ""}
                    placeholder="Trường THPT Thủ Đức"
                    maxLength={maxLengthOf("NAME")}
                  />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          </div>
      </FormSection>
      <FormSection title="Phân loại" compact={compact}>
          <div
            className={
              compact
                ? "grid items-start gap-x-4 gap-y-5 sm:grid-cols-2"
                : "grid items-start gap-5 sm:grid-cols-3"
            }
          >
          <FormField
            control={control}
            name="departmentOfEducation.id"
            rules={{ required: "Vui lòng chọn cơ quan quản lý" }}
            render={({ field }) => (
              <FormItem>
                <FormLabel>Cơ quan quản lý</FormLabel>
                <FormControl>
                  <AsyncCombobox<DepartmentOfEducationRow>
                    resource="departments_of_education"
                    value={field.value ?? null}
                    onChange={field.onChange}
                    labelOf={(d) =>
                      d.type
                        ? `${MANAGING_BODY_TYPE_SHORT_LABELS[d.type] ?? "?"} · ${d.name}`
                        : d.name
                    }
                    fallbackLabel={record?.departmentOfEducation?.name ?? null}
                    placeholder="Vui lòng chọn cơ quan quản lý"
                    searchPlaceholder="Gõ tên Sở..."
                    clearable={false}
                  />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          <FormField
            control={control}
            name="status"
            render={({ field }) => (
              <FormItem>
                <FormLabel>Trạng thái</FormLabel>
                <Select onValueChange={field.onChange} value={field.value ?? "active"}>
                  <FormControl>
                    <SelectTrigger className="w-full">
                      <SelectValue placeholder="Vui lòng chọn trạng thái" />
                    </SelectTrigger>
                  </FormControl>
                  <SelectContent>
                    {STATUS_OPTIONS.map((option) => (
                      <SelectItem key={option.value} value={option.value}>
                        {option.label}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
                <FormMessage />
              </FormItem>
            )}
          />
          <FormField
            control={control}
            name="educationLevel.id"
            rules={{ required: "Vui lòng chọn cấp học" }}
            render={({ field }) => (
              <FormItem>
                <FormLabel>Cấp học</FormLabel>
                <Select
                  onValueChange={(value) => field.onChange(Number(value))}
                  value={field.value == null ? "" : String(field.value)}
                >
                  <FormControl>
                    <SelectTrigger className="w-full">
                      <SelectValue placeholder="Vui lòng chọn cấp học" />
                    </SelectTrigger>
                  </FormControl>
                  <SelectContent>
                    {levelItems.map((option) => (
                      <SelectItem key={option.value} value={option.value}>
                        {option.label}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
                <FormMessage />
              </FormItem>
            )}
          />
          <FormField
            control={control}
            name="shortCode"
            rules={{
              // Thêm thì để trống cho hệ thống tự cấp, sửa thì phải có.
              required: record ? "Mã hai ký tự phải đúng 2 ký tự chữ hoặc số" : false,
              pattern: { value: /^$|^[A-Za-z0-9]{2}$/, message: "Mã hai ký tự phải đúng 2 ký tự chữ hoặc số" },
            }}
            render={({ field }) => (
              <FormItem>
                {/* Phần mã trường trong mã thiết bị, để trống thì hệ thống tự cấp. Đổi sau khi đã in tem thì không
                    còn khớp với mã trên tem. */}
                <FormLabel required={!!record}>Mã 2 ký tự</FormLabel>
                <FormControl>
                  <Input
                    {...field}
                    value={field.value ?? ""}
                    maxLength={2}
                    placeholder={record ? undefined : "Tự cấp"}
                    className="font-mono"
                    disabled={!!record?.shortCodeLocked}
                  />
                </FormControl>
                <p className="text-muted-foreground text-xs">
                  {/* Cùng luật SchoolService.SHORT_CODE_LOCKED */}
                  {record?.shortCodeLocked ? "Trường đã có thiết bị nên không đổi được mã này." : "Dùng để cấp mã thiết bị."}
                </p>
                <FormMessage />
              </FormItem>
            )}
          />
          <FormField
            control={control}
            name="moetCode"
            rules={textRules("CODE", "Mã định danh Bộ GD&ĐT", { max: 20 })}
            render={({ field }) => (
              <FormItem>
                <FormLabel>Mã định danh Bộ GD&ĐT</FormLabel>
                <FormControl>
                  <Input
                    {...field}
                    value={field.value ?? ""}
                    maxLength={20}
                    placeholder="20 ký tự trên CSDL ngành"
                    className="font-mono"
                  />
                </FormControl>
                <p className="text-muted-foreground text-xs">Chưa có thì bổ sung sau.</p>
                <FormMessage />
              </FormItem>
            )}
          />
          </div>
      </FormSection>
      <FormSection title="Địa chỉ" compact={compact}>
          <div className="grid gap-5 sm:grid-cols-[minmax(0,1fr)_minmax(0,2fr)]">
          <FormField
            control={control}
            name="ward"
            render={({ field }) => (
              <FormItem>
                <FormLabel>Phường/Xã</FormLabel>
                <FormControl>
                  <WardCombobox
                    value={field.value?.id ?? null}
                    fallbackLabel={watchedWardText}
                    onChange={(id) => field.onChange({ id })}
                  />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          <FormField
            control={control}
            name="address"
            rules={textRules("ADDRESS", "Địa chỉ")}
            render={({ field }) => (
              <FormItem>
                <FormLabel>Địa chỉ</FormLabel>
                <FormControl>
                  <Input {...field} value={field.value ?? ""} placeholder="Số nhà, tên đường" maxLength={maxLengthOf("ADDRESS")} />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          </div>
      </FormSection>
      </div>
      <div className={compact ? "space-y-5 lg:border-l lg:border-border lg:pl-8" : "space-y-8"}>
      {/* Không có ô Số lớp, Số học sinh vì hai số này đếm từ lớp học của trường. */}
      <FormSection title="Hiển thị" compact={compact}>
          <FormField
            control={control}
            name="logo"
            render={({ field }) => (
              <FormItem>
                <FormLabel>Logo trường</FormLabel>
                <LogoField schoolId={record?.id} value={field.value} onChange={field.onChange} />
              </FormItem>
            )}
          />
          <div className={compact ? "grid gap-5" : "grid gap-5 sm:grid-cols-2 sm:max-w-xl"}>
          <FormField
            control={control}
            name="primaryColor"
            rules={{
              pattern: {
                value: /^$|^#[0-9A-Fa-f]{6}$/,
                message: "Màu chủ đạo phải có dạng #RRGGBB",
              },
            }}
            render={({ field }) => (
              <FormItem>
                <FormLabel>Màu chủ đạo</FormLabel>
                <FormControl>
                  <ColorPicker value={field.value} onChange={field.onChange} />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          </div>
      </FormSection>
      </div>
    </div>
  );
}

/** Một lựa chọn của ô chọn, `value` đã đổi về chuỗi. */
type Option = { label: string; value: string };

/**
 * Ghép giá trị hiện tại vào danh sách nếu chưa có (lý do xem `levelItems`).
 * `useSelect` trả `value` kiểu `unknown` nên đổi về chuỗi ở đây.
 */
function mergeCurrent(
  options: { label: string; value: unknown }[] | undefined,
  current: { id: number; name: string } | null | undefined,
): Option[] {
  const list: Option[] = (options ?? []).map((o) => ({
    label: o.label,
    value: String(o.value),
  }));
  if (!current?.id) return list;
  return list.some((o) => o.value === String(current.id))
    ? list
    : [{ label: current.name, value: String(current.id) }, ...list];
}
