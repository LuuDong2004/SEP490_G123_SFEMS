import { CalendarCheck, CircleAlert, Gauge, Loader2 } from "lucide-react";
import { Link } from "react-router";

import { PROFILE_STATUS_VARIANTS } from "@/shared/lib/status-variants";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Popover, PopoverContent, PopoverTrigger } from "@/shared/ui/popover";
import { PROFILE_STATUS_LABELS } from "@/domains/school-year/types";

import { useYearProfile } from "./profile";
import { yearLabel, useSchoolYear } from "@/shared/hooks/use-school-year";

/**
 * Tình trạng hồ sơ năm học của một trường, là nút nhỏ cạnh tiêu đề trang trường khi cơ quan quản lý xem. Bấm mở popup:
 * đang khai hay đã xác nhận, bao nhiêu điểm trường đủ dữ liệu, điểm trường nào còn thiếu gì.
 * Chỉ xem, khai và xác nhận là việc của trường.
 */
export function SchoolYearStatus({ schoolId }: { schoolId: number; schoolName?: string }) {
  const { id: yearId, year } = useSchoolYear();
  const { data: p, isLoading } = useYearProfile(schoolId, yearId);

  if (yearId == null) return null;
  const ready = p?.campuses.filter((c) => c.todos.length === 0).length ?? 0;
  // Các điểm trường còn việc chưa khai.
  const missing = p ? p.campuses.filter((c) => c.todos.length > 0) : [];
  const todoCount = missing.reduce((n, c) => n + c.todos.length, 0);

  return (
    <Popover>
      <PopoverTrigger asChild>
        <Button type="button" variant="outline" size="sm" className="h-8 gap-2 font-normal">
          <CalendarCheck className="text-muted-foreground" />
          Năm học {yearLabel(year)}
          {isLoading ? <Loader2 className="text-muted-foreground animate-spin" /> : p ? (
            <Badge variant={PROFILE_STATUS_VARIANTS[p.status]}>{PROFILE_STATUS_LABELS[p.status]}</Badge>
          ) : null}
          {todoCount > 0 ? (
            <span className="text-warning-text inline-flex items-center gap-1">
              <CircleAlert className="size-3.5" />
              Thiếu {todoCount}
            </span>
          ) : null}
        </Button>
      </PopoverTrigger>
      <PopoverContent align="start" className="w-auto max-w-sm space-y-2 p-3 text-sm">
        <p className="font-medium">Hồ sơ năm học {yearLabel(year)}</p>
        {p ? (
          <>
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant={PROFILE_STATUS_VARIANTS[p.status]}>{PROFILE_STATUS_LABELS[p.status]}</Badge>
              <span className="text-muted-foreground tabular-nums">{ready}/{p.campuses.length} điểm trường đủ dữ liệu</span>
            </div>
            {p.status === "CONFIRMED" ? (
              <p className="text-muted-foreground text-xs tabular-nums">
                {p.confirmedAt}{p.confirmedBy ? ` · ${p.confirmedBy}` : ""}{p.editedAt ? ` · sửa lần cuối ${p.editedAt}` : ""}
              </p>
            ) : null}
            {todoCount > 0 ? (
              <div>
                <p className="text-warning-text mb-1 font-medium">Còn thiếu {todoCount}</p>
                <ul className="text-muted-foreground space-y-1 text-xs">
                  {missing.map((c) => (
                    <li key={c.campusId ?? c.campusName}>
                      {p.campuses.length > 1 ? <span className="text-foreground font-medium">{c.campusName}: </span> : null}
                      {c.todos.map((t) => t.text).join(" · ")}
                    </li>
                  ))}
                </ul>
              </div>
            ) : null}
          </>
        ) : isLoading ? null : <p className="text-muted-foreground">Chưa có dữ liệu</p>}
        <Button asChild type="button" variant="ghost" size="sm" className="-ml-2">
          <Link to={`/equipment-minimum?school=${schoolId}`}>
            <Gauge />
            Chuẩn tối thiểu
          </Link>
        </Button>
      </PopoverContent>
    </Popover>
  );
}
