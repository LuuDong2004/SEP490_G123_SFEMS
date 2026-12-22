import { CalendarCheck, CircleAlert, Gauge, X } from "lucide-react";
import { useState } from "react";
import { Link } from "react-router";

import { PROFILE_STATUS_VARIANTS } from "@/shared/lib/status-variants";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { PROFILE_STATUS_LABELS } from "@/domains/school-year/types";

import { useYearProfile } from "./profile";
import { yearLabel, useSchoolYear } from "@/shared/hooks/use-school-year";

/** Khoá ghi nhớ trong phiên: đã đóng popup hồ sơ năm học của trường nào, năm nào. */
const closedKey = (schoolId: number, yearId: number) => `yearStatus.closed.${schoolId}.${yearId}`;

/**
 * Tình trạng hồ sơ năm học của một trường, hiện thành popup nhỏ ở góc dưới phải khi cơ quan quản lý mở trang trường:
 * đang khai hay đã xác nhận, bao nhiêu điểm trường đủ dữ liệu, điểm trường nào còn thiếu gì. Đóng thì không hiện lại
 * cho trường đó trong phiên làm việc.
 * Chỉ xem, khai và xác nhận là việc của trường.
 */
export function SchoolYearStatus({ schoolId }: { schoolId: number; schoolName?: string }) {
  const { id: yearId, year } = useSchoolYear();
  const { data: p } = useYearProfile(schoolId, yearId);
  const [closed, setClosed] = useState<string | null>(null);

  if (yearId == null || !p) return null;
  const key = closedKey(schoolId, yearId);
  if (closed === key || sessionStorage.getItem(key)) return null;
  const close = () => {
    sessionStorage.setItem(key, "1");
    setClosed(key);
  };
  const ready = p.campuses.filter((c) => c.todos.length === 0).length;
  // Các điểm trường còn việc chưa khai.
  const missing = p.campuses.filter((c) => c.todos.length > 0);
  const todoCount = missing.reduce((n, c) => n + c.todos.length, 0);

  return (
    <div role="status" className="bg-popover text-popover-foreground shadow-e3 animate-in fade-in slide-in-from-bottom-2 fixed right-6 bottom-6 z-40 w-80 max-w-[calc(100vw-3rem)] space-y-2 rounded-lg border p-3 text-sm">
      <div className="flex items-start gap-2">
        <CalendarCheck className="text-muted-foreground mt-0.5 size-4 shrink-0" />
        <p className="flex-1 font-medium">Hồ sơ năm học {yearLabel(year)}</p>
        <Button type="button" variant="ghost" size="icon" className="-mt-1 -mr-1 size-7" aria-label="Đóng" onClick={close}>
          <X />
        </Button>
      </div>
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
          <p className="text-warning-text mb-1 inline-flex items-center gap-1 font-medium">
            <CircleAlert className="size-3.5" />
            Còn thiếu {todoCount}
          </p>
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
      <Button asChild type="button" variant="ghost" size="sm" className="-ml-2">
        <Link to={`/equipment-minimum?school=${schoolId}`}>
          <Gauge />
          Chuẩn tối thiểu
        </Link>
      </Button>
    </div>
  );
}
