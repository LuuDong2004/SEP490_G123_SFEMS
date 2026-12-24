import { useNotification } from "@refinedev/core";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { CalendarCheck, CalendarPlus, Check, CircleAlert, FileCheck2, MapPinned } from "lucide-react";
import { useEffect, useState, type ReactNode } from "react";
import { Link, Navigate, useLocation } from "react-router";

import { kyInstance } from "@/shared/api/data";
import { currentPortal } from "@/shared/api/portal";
import { ConfirmContent } from "@/shared/components/confirm/confirm-content";
import { EmptyState, TableEmpty, TableSkeletonRows } from "@/shared/components/data-table/table-empty";
import { FillBox } from "@/shared/components/layout/fill-box";
import { QueryError } from "@/shared/components/query-error";
import { ListView, ListViewHeader } from "@/shared/components/views/list-view";
import { errorMessage } from "@/shared/lib/api-error";
import { PROFILE_STATUS_VARIANTS } from "@/shared/lib/status-variants";
import { AlertDialog } from "@/shared/ui/alert-dialog";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/shared/ui/table";
import { PROFILE_STATUS_LABELS, type CampusProfile, type ProfileTodo, type YearProfile } from "@/domains/school-year/types";

import { InitYearDialog } from "./init-year";
import { yearLabel, useSchoolYear } from "@/shared/hooks/use-school-year";

const num = new Intl.NumberFormat("vi-VN", { useGrouping: false });
const RESOURCE = "school_year_profiles";

/** Màn để khai từng phần dữ liệu còn thiếu. */
const TODO_LINKS: Record<ProfileTodo["part"], { to: string; label: string }> = {
  classes: { to: "/school-classes", label: "Lớp học" },
  teachers: { to: "/staff-assignments", label: "Phân công giáo viên" },
  rooms: { to: "/rooms", label: "Phòng" },
  equipment: { to: "/equipment", label: "Thiết bị" },
  adjustments: { to: "/equipment-minimum", label: "Chuẩn tối thiểu" },
};

export function useYearProfile(schoolId: number | null, yearId: number | null) {
  return useQuery({
    queryKey: [RESOURCE, "profile", schoolId ?? "own", yearId],
    // Không truyền trường thì là trường của người gọi, chỉ dùng được ở cổng trường.
    enabled: yearId != null && (schoolId != null || currentPortal() === "school"),
    queryFn: ({ signal }) => kyInstance.get(RESOURCE, {
      signal,
      searchParams: { yearId: String(yearId), ...(schoolId ? { schoolId: String(schoolId) } : {}) },
    }).json<YearProfile>(),
  });
}

/** Khoá `usePersistentState` của tab đang mở ở `SchoolWorkspace` và giá trị của tab Năm học. */
const SCHOOL_TAB_KEY = "explorer.schoolTab";
const YEAR_TAB = "year";

/**
 * Đường dẫn cũ `/school-year-profile`, còn trong thông báo đã gửi. Hồ sơ năm học nay là tab "Năm học" của màn
 * Trường học nên chuyển sang đó.
 */
export function SchoolYearProfilePage() {
  const location = useLocation();
  if (currentPortal() === "school") {
    try {
      window.sessionStorage.setItem(SCHOOL_TAB_KEY, JSON.stringify(YEAR_TAB));
    } catch {
      // bộ nhớ bị chặn thì vẫn chuyển sang màn trường, chỉ không mở sẵn tab
    }
    return <Navigate to={{ pathname: "/school-explorer", search: location.search }} replace />;
  }
  return (
    <ListView>
      <ListViewHeader canCreate={false} title="Hồ sơ năm học" />
      <FillBox>
        <EmptyState icon={<CalendarCheck />} title="Hồ sơ năm học là của từng trường"
          description={<>Trạng thái năm học của một trường xem ở trang trường đó trong mục <Link className="text-primary underline" to="/school-explorer">Trường học</Link>.</>} />
      </FillBox>
    </ListView>
  );
}

/**
 * Nội dung tab "Năm học": trường rà soát dữ liệu từng điểm trường rồi lãnh đạo trường "Xác nhận đã khai", Sở được
 * báo.
 * Xác nhận rồi vẫn sửa được, hồ sơ ghi lần sửa cuối. Năm học mới thì có nút "Khai dữ liệu năm học …".
 */
export function SchoolYearProfileBody() {
  const { open: notify } = useNotification();
  const qc = useQueryClient();
  const { id: yearId, setId, year } = useSchoolYear();
  const { data: p, isLoading, isError, error, refetch, isFetching } = useYearProfile(null, yearId);
  const [todos, setTodos] = useState<CampusProfile | null>(null);
  const [confirming, setConfirming] = useState(false);
  const [initOpen, setInitOpen] = useState(false);
  // Năm học mới cần khai: báo bằng hộp thoại một lần mỗi phiên (thay dải thông báo đầu màn).
  const [initNotice, setInitNotice] = useState(false);
  const [busy, setBusy] = useState(false);

  const confirm = async () => {
    if (!p) return;
    setBusy(true);
    try {
      await kyInstance.post(`${RESOURCE}/confirm`, { json: { schoolYearId: p.schoolYearId } }).json<YearProfile>();
      notify?.({ type: "success", message: `Đã xác nhận khai dữ liệu năm học ${yearLabel(year)}, Sở đã được báo` });
      setConfirming(false);
      await qc.invalidateQueries({ queryKey: [RESOURCE] });
    } catch (e) {
      notify?.({ type: "error", message: await errorMessage(e) });
    } finally {
      setBusy(false);
    }
  };

  const initId = p?.initYear?.id;
  useEffect(() => {
    if (initId == null) return;
    const key = `school-year.init-notice.${initId}`;
    try {
      if (window.sessionStorage.getItem(key)) return;
      window.sessionStorage.setItem(key, "1");
    } catch {
      // bộ nhớ bị chặn: vẫn báo, chỉ không nhớ đã báo
    }
    setInitNotice(true);
  }, [initId]);

  if (isError && !p) return <QueryError error={error} onRetry={() => void refetch()} retrying={isFetching} />;
  const confirmed = p?.status === "CONFIRMED";
  const ready = p?.campuses.filter((c) => c.todos.length === 0).length ?? 0;
  return (
    <div className="flex min-h-0 flex-1 flex-col gap-3">
      {p?.initYear ? (
        <div className="flex justify-end">
          {/* Nút "Khai dữ liệu" */}
          <Button type="button" onClick={() => setInitOpen(true)}>
            <CalendarPlus />
            Khai dữ liệu {p.initYear.name.replace("Năm học ", "năm học ")}
          </Button>
        </div>
      ) : null}
      {/* Cao vừa nội dung (vài điểm trường), không kéo hết màn để lại khoảng trống dưới bảng. */}
      <div className="bg-card shadow-e1 flex min-h-0 flex-col overflow-hidden rounded-lg border">
        <div className="min-h-0 flex-1 overflow-auto [&>[data-slot=table-container]]:overflow-visible">
          <Table>
            <TableHeader className="bg-surface-subtle sticky top-0 z-10">
              <TableRow>
                <TableHead>Điểm trường</TableHead>
                <TableHead>Lớp, sĩ số</TableHead>
                <TableHead>Giáo viên đã phân công</TableHead>
                <TableHead>Phòng</TableHead>
                <TableHead>Thiết bị trên sổ</TableHead>
                <TableHead className="w-48">Trạng thái</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading || !p ? <TableSkeletonRows cols={6} rows={2} /> : p.campuses.length === 0 ? (
                <TableEmpty colSpan={6} icon={<MapPinned />} title="Trường chưa có điểm trường" />
              ) : p.campuses.map((c) => {
                const part = (k: ProfileTodo["part"]) => c.todos.find((t) => t.part === k);
                const cell = (k: ProfileTodo["part"], text: string) => (
                  <PartCell todo={part(k)} text={text} link={TODO_LINKS[k]} />
                );
                return (
                  <TableRow key={c.campusId ?? "main"}>
                    <TableCell className="font-medium">{c.campusName}</TableCell>
                    <TableCell>{cell("classes", `${num.format(c.classes)} lớp · ${num.format(c.students)} học sinh`)}</TableCell>
                    <TableCell>{cell("teachers", `${num.format(c.assignedTeachers)} / ${num.format(c.teachers)} giáo viên`)}</TableCell>
                    <TableCell>{cell("rooms", `${num.format(c.rooms)} phòng`)}</TableCell>
                    <TableCell>{cell("equipment", `${num.format(c.equipment)} thiết bị`)}</TableCell>
                    <TableCell>
                      {c.todos.length > 0 ? (
                        // Còn thiếu thì ghi số việc, bấm để xem danh sách.
                        <button type="button" onClick={() => setTodos(c)}
                          className="text-warning-text inline-flex items-center gap-1.5 text-sm font-medium hover:underline">
                          <CircleAlert className="size-4" />
                          Còn {c.todos.length} việc
                        </button>
                      ) : (
                        <Badge variant="success"><Check />Đủ dữ liệu</Badge>
                      )}
                      {c.pendingAdjustments ? (
                        <button type="button" onClick={() => setTodos(c)} className="text-warning-text mt-1 block text-xs hover:underline">
                          {c.pendingAdjustments} điều chỉnh chờ xác nhận lại
                        </button>
                      ) : null}
                    </TableCell>
                  </TableRow>
                );
              })}
            </TableBody>
          </Table>
        </div>
        {p && confirmed ? (
          <div className="text-muted-foreground flex flex-wrap items-center gap-3 border-t px-4 py-3 text-sm">
            <Badge variant={PROFILE_STATUS_VARIANTS[p.status]}>{PROFILE_STATUS_LABELS[p.status]}</Badge>
            <span>{p.confirmedAt}{p.confirmedBy ? ` · ${p.confirmedBy}` : ""}{p.editedAt ? ` · sửa lần cuối ${p.editedAt}` : ""}</span>
            <span className="ms-auto text-xs">Vẫn sửa được khi có thay đổi trong năm</span>
          </div>
        ) : null}
        {p && !confirmed ? (
          <div className="flex flex-wrap items-center gap-3 border-t px-4 py-3 text-sm">
            <Badge variant={PROFILE_STATUS_VARIANTS[p.status]}>{PROFILE_STATUS_LABELS[p.status]}</Badge>
            <span className="text-muted-foreground tabular-nums">Đủ dữ liệu {ready}/{p.campuses.length} điểm trường</span>
            <span className="flex-1" />
            {p.canConfirm ? (
              <>
                {!p.ready ? (
                  <span className="text-muted-foreground text-xs">Khai đủ dữ liệu ở {p.campuses.length} điểm trường thì mới xác nhận được</span>
                ) : null}
                <Button type="button" disabled={!p.ready || busy} onClick={() => setConfirming(true)}>
                  <FileCheck2 />
                  Xác nhận đã khai
                </Button>
              </>
            ) : (
              <span className="text-muted-foreground text-xs">Hiệu trưởng xác nhận đã khai</span>
            )}
          </div>
        ) : null}
      </div>
      <Dialog open={!!todos} onOpenChange={(o) => !o && setTodos(null)}>
        <DialogContent size="sm">
          <DialogHeader>
            <DialogTitle>{todos?.campusName}: việc còn thiếu</DialogTitle>
          </DialogHeader>
          {todos?.todos.length ? (
            <ul className="divide-y rounded-lg border text-sm">
              {todos.todos.map((t) => (
                <li key={t.part + t.text} className="flex items-center gap-3 px-4 py-2.5">
                  <CircleAlert className="text-warning-text size-4 shrink-0" />
                  <span className="min-w-0 flex-1">{t.text}</span>
                  <Link to={TODO_LINKS[t.part].to} className="text-primary shrink-0 text-xs font-medium hover:underline">
                    {TODO_LINKS[t.part].label} →
                  </Link>
                </li>
              ))}
            </ul>
          ) : (
            <p className="text-success-text text-sm">Đã đủ dữ liệu.</p>
          )}
        </DialogContent>
      </Dialog>
      <AlertDialog open={confirming} onOpenChange={setConfirming}>
        {p ? (
          <ConfirmContent tone="neutral" title={`Xác nhận đã khai ${p.schoolYearName.toLowerCase()}?`}
            description="Sở được báo trường đã khai xong dữ liệu đầu năm. Sau đó trường vẫn sửa lớp, phân công, phòng được khi có thay đổi."
            cancelLabel="Chưa xác nhận" confirmLabel="Xác nhận đã khai" busy={busy}
            onConfirm={() => void confirm()} />
        ) : null}
      </AlertDialog>
      <Dialog open={initNotice && !!p?.initYear} onOpenChange={setInitNotice}>
        <DialogContent size="sm">
          <DialogHeader>
            <DialogTitle>{p?.initYear?.name} đã là năm học hiện hành</DialogTitle>
            <DialogDescription>
              Bấm <b>Khai dữ liệu</b> để lên lớp tự động và chép phân công giáo viên
              {p?.initYear?.fromName ? ` từ ${p.initYear.fromName.toLowerCase()}` : ""}, rồi rà soát, sửa và xác nhận đã khai.
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            {/* Nút "Để sau" */}
            <Button type="button" variant="outline" onClick={() => setInitNotice(false)}>Để sau</Button>
            {/* Nút "Khai dữ liệu" (hộp báo năm học mới) */}
            <Button type="button" onClick={() => { setInitNotice(false); setInitOpen(true); }}>
              <CalendarPlus />
              Khai dữ liệu
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
      {initOpen && p?.initYear ? (
        <InitYearDialog fromYear={p.initYear.fromName ?? undefined} target={p.initYear} onClose={() => setInitOpen(false)}
          onDone={(id) => { setInitOpen(false); setId(id); }} />
      ) : null}
    </div>
  );
}

/** Một phần dữ liệu của điểm trường: số đã khai, còn thiếu thì ghi thiếu gì kèm liên kết tới màn để sửa. */
function PartCell({ todo, text, link }: { todo?: ProfileTodo; text: ReactNode; link: { to: string; label: string } }) {
  if (!todo) {
    return (
      <span className="inline-flex items-center gap-1.5 tabular-nums">
        {text}
        <Check className="text-success-text size-4" />
      </span>
    );
  }
  // Còn thiếu: chỉ đổi dấu ✓ thành dấu cảnh báo, rê chuột thấy việc còn thiếu, bấm sang màn sửa. Danh sách việc đầy đủ
  // ở "Còn N việc" — không nhắc lại dưới từng ô cho rối bảng.
  return (
    <Link to={link.to} title={`${todo.text} — sửa ở ${link.label}`}
      className="text-warning-text inline-flex items-center gap-1.5 tabular-nums hover:underline">
      {text}
      <CircleAlert className="size-4" />
    </Link>
  );
}
