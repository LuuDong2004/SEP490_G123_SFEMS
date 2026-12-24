import { useList } from "@refinedev/core";
import { useEffect } from "react";

import { ChoiceWithNote } from "@/shared/components/form/choice-with-note";
import { FormHint } from "@/shared/components/form/help-hint";
import { FormItem, FormLabel } from "@/shared/ui/form";
import { OTHER_ACQUISITION_KEY } from "@/domains/equipment/types";

type Method = { id: number; code: string; name: string; systemKey?: string | null };
type Value = { id?: number | null; code?: string | null; name?: string | null; systemKey?: string | null } | null | undefined;

/** Danh mục hình thức mua sắm. So theo `systemKey` (TAP_TRUNG, KHAC…) vì `code` quản trị viên đổi được. */
// eslint-disable-next-line react-refresh/only-export-components
export function useAcquisitionMethods(): Method[] {
  const { result } = useList<Method>({ resource: "acquisition_methods", pagination: { currentPage: 1, pageSize: 50 } });
  return result?.data ?? [];
}

/** Ô chọn hình thức mua sắm. Chọn "Khác" thì ghi rõ ngay trong ô (`ChoiceWithNote`). */
export function AcquisitionChoice({ label, hint, value, onChange, note, onNoteChange, clearable, exclude, required }: {
  /** Bắt buộc với hàng tự mua, nhãn có dấu *. */
  required?: boolean;
  /**
   * `systemKey` của các hình thức không dùng được với nguồn hình thành đang chọn
   * (`OriginRule.excludedAcquisitionMethods`).
   */
  exclude?: string[];
  label: string;
  hint?: string;
  value: Value;
  onChange: (value: Method | null) => void;
  note: string | null | undefined;
  onNoteChange: (note: string) => void;
  clearable?: boolean;
}) {
  const all = useAcquisitionMethods();
  const methods = all.filter((m) => !m.systemKey || !exclude?.includes(m.systemKey));
  // Đổi nguồn hình thành làm hình thức đang chọn không còn hợp thì bỏ chọn.
  const currentKey = value?.id ? (all.find((m) => m.id === value.id)?.systemKey ?? value.systemKey) : null;
  const stale = !!currentKey && !!exclude?.includes(currentKey);
  useEffect(() => {
    if (stale) onChange(null);
  }, [stale, onChange]);
  // Danh mục chưa tải xong vẫn phải có mục cho giá trị đang chọn, nếu không Radix hiện ô trống.
  const options = [
    ...(value?.id && !methods.some((m) => m.id === value.id) ? [{ value: String(value.id), label: value.name ?? "…" }] : []),
    ...methods.map((m) => ({ value: String(m.id), label: m.name })),
  ];
  const other = methods.find((m) => m.systemKey === OTHER_ACQUISITION_KEY);
  return (
    <FormItem>
      <FormLabel required={required || undefined}>{label}</FormLabel>
      {hint ? <FormHint>{hint}</FormHint> : null}
      <ChoiceWithNote value={value?.id ? String(value.id) : ""} options={options} otherValue={other ? String(other.id) : "__"}
        clearable={clearable} placeholder="Vui lòng chọn hình thức mua sắm" notePlaceholder="Hình thức khác: ghi rõ"
        onChange={(v) => onChange(v ? methods.find((m) => String(m.id) === v) ?? null : null)}
        note={note} onNoteChange={onNoteChange} />
    </FormItem>
  );
}
