import { useQuery } from "@tanstack/react-query";
import { AlertTriangle, CircleAlert } from "lucide-react";
import { useState } from "react";

import { kyInstance } from "@/shared/api/data";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Popover, PopoverContent, PopoverTrigger } from "@/shared/ui/popover";
import { FACILITY_TODO_ACTION_LABELS, type FacilityTodoActionKind, type FacilityTodoItem, type FacilityTodoFilter } from "@/domains/facility/todo";

/** Số dòng hiện sẵn, còn lại mở bằng "Xem thêm". */
const VISIBLE = 6;

const facilityTodoKey = (schoolId: number) => ["facility_todo", schoolId];

/**
 * Tab của màn trường cho từng loại việc. `classes`, `rooms`, `buildings` mở mục tương ứng ở tab Cơ sở vật chất,
 * `info` mở tab Hồ sơ trường.
 */
const FACILITY_TODO_TAB: Record<FacilityTodoActionKind, string> = {
  classes: "classes",
  rooms: "rooms",
  buildings: "buildings",
  landArea: "info",
};

/** Sĩ số lệch thì chỉ mở danh sách để xem. */
const label = (item: FacilityTodoItem) =>
  item.key === "class_size_outlier" ? "Xem" : FACILITY_TODO_ACTION_LABELS[item.action.kind];

/**
 * Khối "Cần hoàn thiện": dữ liệu còn thiếu và số đáng ngờ, mỗi dòng có nút mở đúng chỗ sửa. Không có việc gì thì
 * không hiện.
 */
export function FacilityTodo({ schoolId, onNavigate, strip }: {
  schoolId: number;
  /** `todo`: việc có danh sách hạng mục riêng, màn trường mở danh sách đã lọc theo việc đó. */
  onNavigate: (tab: string, todo?: FacilityTodoFilter) => void;
  /** Dạng một nút nhỏ "Cần hoàn thiện N", bấm mở popup liệt kê từng việc, bấm việc thì sang đúng chỗ sửa. */
  strip?: boolean;
}) {
  const { data } = useQuery({
    queryKey: facilityTodoKey(schoolId),
    queryFn: ({ signal }) => kyInstance.get(`facility_todo/${schoolId}`, { signal }).json<FacilityTodoItem[]>(),
  });
  const [all, setAll] = useState(false);
  const [open, setOpen] = useState(false);
  const items = data ?? [];
  if (!items.length) return null;
  const go = (item: FacilityTodoItem) =>
    onNavigate(FACILITY_TODO_TAB[item.action.kind], item.action.filter ? { key: item.action.filter, title: item.title } : undefined);
  if (strip) {
    return (
      <Popover open={open} onOpenChange={setOpen}>
        <PopoverTrigger asChild>
          <Button type="button" variant="outline" size="sm"
            className="border-warning/40 bg-warning-subtle text-warning-text hover:bg-warning-subtle/70 hover:text-warning-text h-8">
            <AlertTriangle />
            Cần hoàn thiện {items.length}
          </Button>
        </PopoverTrigger>
        <PopoverContent align="end" className="w-[min(26rem,calc(100vw-2rem))] p-1.5">
          <p className="px-2 pt-1 pb-1.5 text-sm font-semibold">Cần hoàn thiện</p>
          <ul className="space-y-0.5">
            {items.map((item) => {
              const error = item.severity === "ERROR";
              const Icon = error ? CircleAlert : AlertTriangle;
              return (
                <li key={item.key}>
                  <button type="button" onClick={() => { setOpen(false); go(item); }}
                    className="hover:bg-accent flex w-full items-start gap-2 rounded-md px-2 py-1.5 text-left">
                    <Icon className={cn("mt-0.5 size-4 shrink-0", error ? "text-destructive-text" : "text-warning-text")} />
                    <span className="min-w-0 flex-1">
                      <span className="block text-sm font-medium">{item.title}</span>
                      <span className="text-muted-foreground block text-xs">{item.impact}</span>
                    </span>
                    <span className="text-primary shrink-0 text-xs font-medium">{label(item)} ›</span>
                  </button>
                </li>
              );
            })}
          </ul>
        </PopoverContent>
      </Popover>
    );
  }
  const shown = all ? items : items.slice(0, VISIBLE);

  return (
    <section className="bg-card shadow-e1 overflow-hidden rounded-lg border">
      <h3 className="border-b px-4 py-2.5 text-sm font-semibold">Cần hoàn thiện</h3>
      <ul className="divide-y">
        {shown.map((item) => {
          const error = item.severity === "ERROR";
          const Icon = error ? CircleAlert : AlertTriangle;
          return (
            <li key={item.key} className="flex flex-wrap items-center gap-x-3 gap-y-2 px-4 py-2.5">
              <span className={cn("flex size-7 shrink-0 items-center justify-center rounded-md [&_svg]:size-4",
                error ? "bg-destructive-subtle text-destructive-text" : "bg-warning-subtle text-warning-text")}>
                <Icon aria-label={error ? "Thiếu dữ liệu" : "Cần kiểm tra"} />
              </span>
              <span className="min-w-0 flex-1 basis-48">
                <span className="block text-sm font-semibold break-words">{item.title}</span>
                <span className="text-muted-foreground block text-xs break-words">{item.impact}</span>
              </span>
              <Button type="button" variant="outline" size="sm" className="ml-10 sm:ml-0" onClick={() => go(item)}>
                {label(item)}
              </Button>
            </li>
          );
        })}
      </ul>
      {items.length > VISIBLE ? (
        <div className="border-t px-4 py-1.5">
          <Button type="button" variant="ghost" size="sm" onClick={() => setAll((v) => !v)}>
            {all ? "Thu gọn" : `Xem thêm ${items.length - VISIBLE}`}
          </Button>
        </div>
      ) : null}
    </section>
  );
}
