import { createContext, useContext, type ReactNode } from "react";
import type { Control } from "react-hook-form";
import { Sparkles } from "lucide-react";

import { Input } from "@/shared/ui/input";
import { SwitchRow } from "@/shared/components/form/switch-row";
import { Textarea } from "@/shared/ui/textarea";
import { FormHint } from "@/shared/components/form/help-hint";
import {
  FormControl,
  FormDescription,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/shared/ui/form";
import { FormSection } from "@/shared/components/form/form-section";
import { maxLengthOf, mergeRules, textRules } from "@/shared/lib/field-rules";
import { lowerLabel } from "@/shared/lib/label";
import type { CatalogConfig } from "@/shared/components/catalog/types";

/** Dữ liệu tạo và sửa, khớp với `CatalogRequest` và `CatalogPatchRequest` ở backend. */
export type CatalogFormValues = {
  code: string;
  name: string;
  sortOrder: number | null;
  active: boolean;
  note: string;
};

export const DEFAULT_VALUES: CatalogFormValues = {
  code: "",
  name: "",
  sortOrder: null,
  active: true,
  note: "",
};

/**
 * Form của một mục danh mục, dùng cho màn thêm, màn sửa và hộp thoại. Bố cục giống màn xem
 * (`CatalogDetailSections`): thông tin cơ bản, phần riêng của danh mục (`extra`), ghi chú.
 */
export function CatalogFields({
  control,
  config,
  suggestedCode,
  extra,
  creating,
}: {
  /** Đang thêm mới thì ẩn ô Trạng thái, vì bản ghi mới luôn ở trạng thái hoạt động. */
  creating?: boolean;
  control: Control<CatalogFormValues>;
  config: CatalogConfig;
  /** Không còn tác dụng, giữ lại cho các chỗ gọi cũ. */
  compact?: boolean;
  /** Mã gợi ý theo quy tắc sinh mã, chỉ có ở màn thêm. */
  suggestedCode?: string | null;
  /** `inline`: các ô của phần riêng nằm chung trong khối cơ bản, không thành nhóm riêng. */
  extra?: { title: string; content: ReactNode; inline?: boolean };
}) {
  // Chia cột theo bề rộng của khung chứa, vì form dùng cả trong hộp thoại hẹp và trang rộng.
  return (
    <div className="catalog-form @container max-w-5xl space-y-6">
      <FormSection title="Thông tin cơ bản" compact>
        <div className="form-flow">
          {config.hideCode ? null : <CatalogCodeField control={control} config={config} suggestedCode={suggestedCode} />}

          {config.hideName ? null : <CatalogNameField control={control} config={config} className="@3xl:col-span-2" />}

          {extra?.inline ? extra.content : null}

          {/* Không có ô Thứ tự vì backend tự xếp mục mới cuối danh sách (`CatalogService.create`). */}
          {config.extra?.hideActive || creating ? null : <CatalogActiveField control={control} className="@3xl:col-span-2" />}
        </div>
      </FormSection>

      {extra && !extra.inline ? (
        <FormSection title={extra.title} compact>
          {extra.content}
        </FormSection>
      ) : null}

      <FormSection title="Ghi chú" compact>
        <div className="form-flow">
          <CatalogNoteField control={control} />
        </div>
      </FormSection>
    </div>
  );
}


/** Đang sửa một bản ghi đã có. Danh mục có `codeLockedOnEdit` thì khoá ô Mã. */
export const CatalogEditingContext = createContext(false);

export const CODE_LOCKED_HINT = "Mã không sửa được sau khi tạo — dữ liệu khác đang dùng mã này.";

/**
 * Ô mã của danh mục, tách riêng cho form có bố cục riêng (`FormBody`). `fill`: rộng hết ô lưới, bỏ qua
 * `codeWidth`.
 */
export function CatalogCodeField({ control, config, suggestedCode, fill }: {
  control: Control<CatalogFormValues>;
  config: CatalogConfig;
  suggestedCode?: string | null;
  fill?: boolean;
}) {
  const editing = useContext(CatalogEditingContext);
  const readOnly = config.codeReadOnly ?? (editing && config.codeLockedOnEdit ? CODE_LOCKED_HINT : undefined);
  return (
    <FormField
      control={control}
      name="code"
      rules={mergeRules(
        // Danh mục có khuôn mã riêng (`codePattern`) thì chỉ thêm giới hạn độ dài.
        config.codePattern ? undefined : textRules("CODE", config.codeLabel ?? "Mã", { max: config.codeMax }),
        {
          required: readOnly
            ? "Chưa cấp được mã, xem gợi ý bên dưới"
            : config.codeAuto
              ? "Chọn đủ thông tin để được cấp mã"
              : `Vui lòng nhập ${lowerLabel(config.codeLabel ?? "Mã")}`,
          // Chỉ gõ dấu cách cũng tính là trống.
          validate: { blank: (v: unknown) => String(v ?? "").trim() !== "" || `Vui lòng nhập ${lowerLabel(config.codeLabel ?? "Mã")}` },
          ...(config.codePattern
            ? {
                maxLength: { value: 64, message: `${config.codeLabel ?? "Mã"} tối đa 64 ký tự` },
                pattern: config.codePattern,
              }
            : {}),
        },
      )}
      render={({ field }) => (
        <FormItem style={config.codeWidth && !fill ? { width: config.codeWidth } : undefined}>
          <FormLabel>{config.codeLabel ?? "Mã"}</FormLabel>
          {config.codeAuto && !readOnly ? (
            <FormHint>Mã được điền sẵn, bạn vẫn sửa được. Không được trùng mã đã có.</FormHint>
          ) : null}
          <FormControl>
            <Input
              {...field}
              value={field.value ?? ""}
              placeholder={config.codeExample}
              maxLength={maxLengthOf("CODE", config.codeMax)}
              readOnly={!!readOnly}
              tabIndex={readOnly ? -1 : undefined}
              className={readOnly ? "bg-muted/60 font-mono text-sm" : undefined}
            />
          </FormControl>
          {readOnly ? (
            <FormHint>{readOnly}</FormHint>
          ) : suggestedCode && !config.codeAuto ? (
            <FormDescription className="flex items-center gap-1">
              <Sparkles className="size-3 shrink-0" />
              Mã tự động, bạn vẫn sửa được.
            </FormDescription>
          ) : null}
          <FormMessage />
        </FormItem>
      )}
    />
  );
}

/** Ô tên của danh mục, tách riêng như ô mã. */
export function CatalogNameField({ control, config, className }: {
  control: Control<CatalogFormValues>;
  config: CatalogConfig;
  className?: string;
}) {
  return (
    <FormField
      control={control}
      name="name"
      rules={mergeRules(textRules(config.nameRule ?? "NAME", config.nameLabel ?? "Tên", { max: config.nameMax }), {
        required: `Vui lòng nhập ${lowerLabel(config.nameLabel ?? "Tên")}`,
        validate: {
          blank: (v: unknown) => String(v ?? "").trim() !== "" || `Vui lòng nhập ${lowerLabel(config.nameLabel ?? "Tên")}`,
          ...(config.namePattern
            ? { pattern: (v: unknown) => !String(v ?? "").trim() || config.namePattern!.value.test(String(v).trim()) || config.namePattern!.message }
            : {}),
        },
      })}
      render={({ field }) => (
        <FormItem className={className}>
          <FormLabel>{config.nameLabel ?? "Tên"}</FormLabel>
          <FormControl>
            <Input {...field} value={field.value ?? ""} placeholder={config.nameExample} maxLength={maxLengthOf(config.nameRule ?? "NAME", config.nameMax)} />
          </FormControl>
          <FormMessage />
        </FormItem>
      )}
    />
  );
}

export function CatalogActiveField({ control, className }: { control: Control<CatalogFormValues>; className?: string }) {
  return (
    <FormField
      control={control}
      name="active"
      render={({ field }) => (
        <FormItem className={className}>
          <SwitchRow checked={field.value ?? true} onCheckedChange={field.onChange} title="Đang hoạt động"
            description="Tắt thì không chọn được mục này nữa. Dữ liệu đã dùng nó vẫn giữ nguyên." />
        </FormItem>
      )}
    />
  );
}

/** Ô Ghi chú. Nhãn nằm ở nhóm bọc ngoài, ô chỉ có nhãn cho trình đọc màn hình. */
export function CatalogNoteField({ control, max }: { control: Control<CatalogFormValues>; /** Giới hạn độ dài riêng (`CatalogConfig.noteMax`). */ max?: number }) {
  return (
    <FormField
      control={control}
      name="note"
      rules={textRules("NOTE", "Ghi chú", { max })}
      render={({ field }) => (
        <FormItem>
          <FormControl>
            <Textarea {...field} value={field.value ?? ""} rows={1} className="min-h-9" placeholder="Không bắt buộc" aria-label="Ghi chú" maxLength={maxLengthOf("NOTE", max)} />
          </FormControl>
          <FormMessage />
        </FormItem>
      )}
    />
  );
}
