import { lowerLabel } from "@/shared/lib/label";
import { useList } from "@refinedev/core";
import { ChevronRight, Plus, UserPlus, X } from "lucide-react";
import { useState } from "react";
import type { Control } from "react-hook-form";

import { POSITION_LABELS } from "@/domains/staff/types";
import { StaffPicker, type StaffPrefer, type StaffRow } from "@/shared/components/catalog/staff-picker";
import { cn } from "@/shared/lib/utils";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { FormHint } from "@/shared/components/form/help-hint";
import { FormField, FormItem, FormLabel, FormMessage } from "@/shared/ui/form";

/* eslint-disable @typescript-eslint/no-explicit-any */

/**
 * Tách chữ thành từng người, mỗi người một dòng "Họ tên — Chức vụ". Dữ liệu cũ ngăn bằng dấu chấm phẩy cũng
 * tách được.
 */
const parse = (text: unknown): string[] =>
  String(text ?? "").split(/[\n;]+/).map((s) => s.trim()).filter(Boolean);

const lineOf = (r: StaffRow) => {
  const position = r.position ? (POSITION_LABELS[r.position] ?? r.position) : null;
  return position ? `${r.name} — ${position}` : r.name;
};

/**
 * Ô chọn nhiều cán bộ của trường (tổ kiểm kê, hội đồng), hiện thành danh sách thành viên. Giá trị lưu dạng
 * chữ, mỗi người một dòng, để thành phần trên biên bản không đổi khi cán bộ đổi chức vụ hay nghỉ việc.
 */
export function StaffListField({ control, name, label, schoolId, hint, prefer, className, required, mustFill, max }: {
  control: Control<any>;
  name: string;
  label: string;
  /** Trường của phiếu. Chưa có thì khoá ô. */
  schoolId?: number | null;
  hint?: string;
  prefer?: StaffPrefer;
  className?: string;
  /** Hiện dấu *. Ô này chỉ bắt buộc khi trình phiếu, lưu nháp vẫn để trống được. */
  required?: boolean;
  /** Câu báo khi để trống. Có giá trị thì ô bắt buộc ngay khi lưu. */
  mustFill?: string;
  /** Số ký tự tối đa của cả danh sách (cột lưu), quá thì báo ngay dưới ô. */
  max?: number;
}) {
  const { result, query } = useList<StaffRow>({
    resource: "staff",
    filters: schoolId ? [{ field: "school.id", operator: "eq", value: schoolId }, { field: "active", operator: "eq", value: true }] : [],
    pagination: { pageSize: 500 },
    queryOptions: { enabled: !!schoolId },
  });
  const rows = result?.data ?? [];
  // Danh sách mặc định thu gọn thành một dòng tóm tắt, thêm người xong tự thu lại.
  const [open, setOpen] = useState(false);

  return (
    <FormField
      control={control}
      name={name}
      rules={mustFill || max ? {
        validate: (v: string | null | undefined) => {
          if (mustFill && parse(v).length === 0) return mustFill;
          return !max || [...String(v ?? "")].length <= max || `${label} tối đa ${max} ký tự`;
        },
      } : undefined}
      render={({ field, fieldState }) => {
        const people = parse(field.value);
        const tooLong = !!max && [...String(field.value ?? "")].length > max;
        const write = (list: string[]) => field.onChange(list.join("\n"));
        // Người đã chọn không hiện lại trong hộp chọn.
        const left = rows.filter((r) => !people.includes(lineOf(r)));
        return (
          // Cần `min-w-0` để chữ dài bị cắt bớt thay vì tràn sang ô bên cạnh.
          <FormItem className={cn("min-w-0", className)}>
            <FormLabel required={required || undefined}>{label}</FormLabel>
            {hint ? <FormHint>{hint}</FormHint> : null}
            <div className="border-primary/25 bg-card min-w-0 overflow-hidden rounded-2xl border">
              <div className="bg-primary/5 flex items-center gap-2 py-1.5 ps-2 pe-2">
                <button type="button" disabled={people.length === 0} aria-expanded={open}
                  onClick={() => setOpen((o) => !o)}
                  className="hover:bg-primary/10 flex min-w-0 flex-1 items-center gap-2 rounded-lg px-1.5 py-1 text-start text-sm disabled:cursor-default disabled:hover:bg-transparent">
                  <ChevronRight className={cn("text-primary size-4 shrink-0 transition-transform", open && "rotate-90", people.length === 0 && "opacity-0")} />
                  {!schoolId ? (
                    <span className="text-muted-foreground">Chọn trường trước</span>
                  ) : people.length ? (
                    <>
                      <span className="text-primary shrink-0 font-semibold tabular-nums">{people.length} người</span>
                      {/* Khi thu gọn thì hiện tên các thành viên. */}
                      {!open ? (
                        <span className="text-muted-foreground min-w-0 truncate">
                          · {people.map((p) => p.split(" — ")[0]).join(", ")}
                        </span>
                      ) : null}
                    </>
                  ) : (
                    <span className="text-muted-foreground">Chưa có ai trong {lowerLabel(label)}</span>
                  )}
                </button>
                <StaffPicker
                  rows={left}
                  loading={query?.isLoading && !!schoolId}
                  value={null}
                  label={`người vào ${label.toLowerCase()}`}
                  prefer={prefer}
                  onChange={(row) => { if (row) { write([...people, lineOf(row)]); setOpen(false); } }}
                  onPickMany={(picked) => { write([...people, ...picked.map(lineOf)]); setOpen(false); }}
                  trigger={(openPicker) => (
                    <Button type="button" variant="outline" size="sm" className="shrink-0" disabled={!schoolId} onClick={openPicker}>
                      {people.length ? <Plus /> : <UserPlus />}
                      {people.length ? "Thêm người" : "Chọn người"}
                    </Button>
                  )}
                />
              </div>
              {open && people.length ? (
                <ol className="divide-y border-t">
                  {people.map((p, i) => {
                    const [who, role] = p.split(" — ");
                    return (
                      <li key={`${p}-${i}`} className="flex min-w-0 items-center gap-3 px-3 py-1.5 text-sm">
                        <span className="text-muted-foreground w-5 shrink-0 text-end text-xs tabular-nums">{i + 1}</span>
                        <span className="min-w-0 truncate font-medium" title={who}>{who}</span>
                        {role ? <Badge variant="info" className="shrink-0">{role}</Badge> : null}
                        <button type="button" aria-label={`Bỏ ${who}`} title={`Bỏ ${who}`}
                          className="text-muted-foreground hover:text-destructive-text ms-auto shrink-0 rounded-sm p-1"
                          onClick={() => write(people.filter((_, at) => at !== i))}>
                          <X className="size-4" />
                        </button>
                      </li>
                    );
                  })}
                </ol>
              ) : null}
            </div>
            <FormMessage />
            {tooLong && !fieldState.error ? <p className="text-destructive text-sm">{label} tối đa {max} ký tự</p> : null}
          </FormItem>
        );
      }}
    />
  );
}
