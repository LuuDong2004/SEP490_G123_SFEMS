import { CircleAlert, Gauge } from "lucide-react";
import { useState } from "react";
import { Link } from "react-router";

import { PROFILE_STATUS_VARIANTS } from "@/shared/lib/status-variants";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { PROFILE_STATUS_LABELS } from "@/domains/school-year/types";

import { useYearProfile } from "./profile";
import { yearLabel, useSchoolYear } from "@/shared/hooks/use-school-year";

/** Khoá ghi nhớ trong phiên: đã đóng popup hồ sơ năm học của trường nào, năm nào. */
const closedKey = (schoolId: number, yearId: number) => `yearStatus.closed.${schoolId}.${yearId}`;

/**
 * Tình trạng hồ sơ năm học của một trường, hiện thành hộp nhỏ giữa màn hình khi cơ quan quản lý mở trang trường:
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
    <Dialog open onOpenChange={(open) => (open ? null : close())}>
      <DialogContent size="sm" className="space-y-1 text-sm">
        <DialogHeader>
          <DialogTitle>Hồ sơ năm học {yearLabel(year)}</DialogTitle>
          <DialogDescription>Tình trạng khai dữ liệu năm học của trường. Khai và xác nhận là việc của trường.</DialogDescription>
        </DialogHeader>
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
        </DialogContent>
    </Dialog>
  );
}
