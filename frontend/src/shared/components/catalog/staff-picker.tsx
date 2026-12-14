import { ChevronDown, Plus, Search, UserPlus, Users, X } from "lucide-react";
import { useMemo, useState, type ReactNode } from "react";

import { LEADERSHIP_POSITIONS, POSITION_LABELS, STAFF_TYPE_LABELS } from "@/domains/staff/types";
import { CrossLink } from "@/shared/components/cross-link";
import { IconFilter } from "@/shared/components/data-table/icon-filter";
import { cn } from "@/shared/lib/utils";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { Checkbox } from "@/shared/ui/checkbox";
import { Input } from "@/shared/ui/input";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/shared/ui/table";
import { LIFT_ROW } from "@/shared/lib/row-lift";
import { TableEmpty } from "@/shared/components/data-table/table-empty";
import { LoadMore } from "@/shared/components/data-table/load-more";
import { useShowMore } from "@/shared/hooks/use-infinite-scroll";

export type StaffRow = {
  id: number;
  name: string;
  code?: string | null;
  staffType?: string | null;
  position?: string | null;
  department?: string | null;
  mainSubject?: { name: string } | null;
};

const fold = (s: string) => s.normalize("NFD").replace(/[̀-ͯ]/g, "").replace(/đ/g, "d").toLowerCase();

const positionOf = (r: StaffRow) => (r.position ? (POSITION_LABELS[r.position] ?? r.position) : null);

/** Dòng phụ dưới tên: chức vụ, tổ, môn dạy, để phân biệt người trùng tên. */
const detailOf = (r: StaffRow) => [positionOf(r), r.department, r.mainSubject?.name].filter(Boolean).join(" · ");

/** Màu nhãn chức vụ theo nhóm: lãnh đạo, giáo viên, còn lại. */
const positionVariant = (r: StaffRow) =>
  LEADERSHIP_POSITIONS.has(r.position ?? "") ? "info" : r.staffType === "teacher" || r.position === "GIAO_VIEN" || r.position === "TO_TRUONG" ? "success" : "neutral";

/** Ô hồ sơ còn trống. Bấm vào mở màn sửa cán bộ ở tab mới, vì hộp này nằm trên một phiếu đang nhập. */
const Missing = ({ staffId }: { staffId: number }) => (
  <CrossLink to={`/staff/edit/${staffId}`} resource="staff" newTab title="Mở hồ sơ cán bộ ở tab mới để khai" className="text-destructive-text text-xs font-medium">
    Chưa khai
  </CrossLink>
);

/** Nhóm cán bộ xếp lên đầu danh sách của một ô, các cán bộ khác vẫn hiện bên dưới. */
export type StaffPrefer = "teacher" | "staff" | "keeper" | "leader";

const PREFERRED: Record<StaffPrefer, (r: StaffRow) => boolean> = {
  teacher: (r) => r.staffType === "teacher",
  staff: (r) => r.staffType === "staff" && !LEADERSHIP_POSITIONS.has(r.position ?? ""),
  keeper: (r) => r.position === "THU_KHO" || r.position === "CAN_BO_THIET_BI",
  leader: (r) => LEADERSHIP_POSITIONS.has(r.position ?? ""),
};

/** Số dòng hiện thêm mỗi lần cuộn tới đáy. */
const PAGE_SIZE = 30;
const TYPES = [
  { value: "", label: "Tất cả" },
  { value: "teacher", label: STAFF_TYPE_LABELS.teacher },
  { value: "staff", label: STAFF_TYPE_LABELS.staff },
];

/** Hộp thoại chọn cán bộ có tìm kiếm và bảng (mã, chức vụ, tổ, môn dạy), dùng cho mọi ô cán bộ. */
export function StaffPicker({
  rows,
  value,
  onChange,
  loading,
  label = "cán bộ",
  disabledHint,
  invalid,
  trigger,
  prefer,
  onPickMany,
  onOther,
}: {
  rows: StaffRow[];
  /** Người đang chọn. Tên lấy từ `rows`, không có thì lấy `name`. */
  value: { id: number; name?: string } | null;
  onChange: (row: StaffRow | null) => void;
  loading?: boolean;
  /** Tên ô, viết thường, dùng trong câu nhắc và tiêu đề hộp thoại. */
  label?: string;
  /** Có giá trị thì khoá ô và hiện câu này, ví dụ "Chọn trường trước". */
  disabledHint?: string;
  invalid?: boolean;
  /** Thay ô bấm mặc định bằng nút riêng, nhận hàm mở hộp chọn. */
  trigger?: (open: () => void) => ReactNode;
  /** Nhóm xếp lên đầu danh sách, xem {@link StaffPrefer}. */
  prefer?: StaffPrefer;
  /** Có hàm này thì hộp cho chọn nhiều người: mỗi dòng có ô tích, bấm "Thêm N người" để xong. */
  onPickMany?: (rows: StaffRow[]) => void;
  /** Có hàm này thì hộp có nút "Người khác" để nhập người ngoài danh sách. */
  onOther?: () => void;
}) {
  const many = !!onPickMany;
  const [ticked, setTicked] = useState<Map<number, StaffRow>>(new Map());
  const tick = (r: StaffRow) =>
    setTicked((prev) => {
      const next = new Map(prev);
      if (next.has(r.id)) next.delete(r.id);
      else next.set(r.id, r);
      return next;
    });
  const [open, setOpen] = useState(false);
  const [q, setQ] = useState("");
  const [type, setType] = useState("");

  const selected: StaffRow | null = value
    ? (rows.find((r) => r.id === value.id) ?? { id: value.id, name: value.name ?? `#${value.id}` })
    : null;

  const shown = useMemo(() => {
    const n = fold(q.trim());
    const list = rows.filter((r) => {
      if (type && r.staffType !== type) return false;
      return !n || fold(`${r.name} ${r.code ?? ""} ${detailOf(r)}`).includes(n);
    });
    if (!prefer) return list;
    // Nhóm ưu tiên lên đầu, trong mỗi nhóm giữ nguyên thứ tự.
    const first = PREFERRED[prefer];
    return [...list.filter(first), ...list.filter((r) => !first(r))];
  }, [rows, q, type, prefer]);

  const more = useShowMore(shown.length, PAGE_SIZE);
  const pageRows = shown.slice(0, more.count);

  // Mở hộp thì hiện sẵn tới người đang chọn.
  const openDialog = () => {
    const at = selected ? shown.findIndex((r) => r.id === selected.id) : -1;
    more.reveal(at + 1);
    setTicked(new Map());
    setOpen(true);
  };

  const pick = (r: StaffRow | null) => {
    onChange(r);
    setOpen(false);
  };

  return (
    <>
      {trigger ? trigger(openDialog) : (
      <button
        type="button"
        onClick={openDialog}
        disabled={!!disabledHint}
        aria-invalid={invalid || undefined}
        className="bg-field hover:border-primary/40 aria-invalid:border-destructive flex h-9 w-full min-w-0 items-center gap-2 overflow-hidden rounded-full border px-3.5 text-left text-sm transition-colors disabled:opacity-60"
      >
        {selected ? (
          <>
            <span className="min-w-0 truncate">{selected.name}</span>
            {positionOf(selected) ? <span className="text-muted-foreground min-w-0 flex-1 truncate text-xs">{positionOf(selected)}</span> : <span className="flex-1" />}
          </>
        ) : (
          <span className="text-muted-foreground min-w-0 flex-1 truncate">{disabledHint ?? `Vui lòng chọn ${label}`}</span>
        )}
        <ChevronDown className="text-muted-foreground size-4 shrink-0 opacity-60" />
      </button>
      )}

      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent size="picker">
          <DialogHeader>
            <DialogTitle>Chọn {label}</DialogTitle>
            <DialogDescription className="sr-only">
              {many ? "Tích chọn nhiều người rồi bấm Thêm." : "Tìm theo tên, mã, chức vụ hoặc tổ rồi bấm một dòng để chọn."}
            </DialogDescription>
          </DialogHeader>

          <div className="flex flex-wrap items-center gap-2">
            <div className="relative w-80 max-w-full">
              <Search className="text-muted-foreground pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2" />
              <Input
                autoFocus
                value={q}
                onChange={(e) => {
                  setQ(e.target.value);
                  more.reset();
                }}
                // Hộp này mở bên trong form của màn, nên phải chặn Enter để không gửi form ngoài.
                onKeyDown={(e) => e.key === "Enter" && e.preventDefault()}
                placeholder="Tìm tên, mã, chức vụ, tổ…"
                className="rounded-full pl-8"
                aria-label="Tìm cán bộ"
              />
            </div>
            <IconFilter icon={<Users />} label="loại cán bộ" allLabel={TYPES.find((t) => !t.value)?.label} value={type || null}
              onChange={(v) => {
                setType(v ?? "");
                more.reset();
              }}
              groups={[{ items: TYPES.filter((t) => t.value).map((t) => ({ key: t.value, label: t.label })) }]} />
            {onOther ? (
              <Button type="button" variant="outline" className="ml-auto rounded-full"
                onClick={() => { setOpen(false); onOther(); }}>
                <UserPlus />
                Người khác
              </Button>
            ) : null}
          </div>

          {/* Cột rộng cố định để không nhảy khi danh sách thay đổi. */}
          <div className="min-h-0 flex-1 overflow-auto rounded-md border [&>[data-slot=table-container]]:overflow-visible [&_tbody_tr:last-child]:border-b">
            <Table className="table-fixed">
              <colgroup>
                {many ? <col className="w-12" /> : null}
                <col className="w-28" />
                <col />
                <col className="w-48" />
                <col className="w-44" />
              </colgroup>
              <TableHeader sticky>
                <TableRow>
                  {many ? (
                    <TableHead className="px-4">
                      {/* Tích hoặc bỏ tích mọi người khớp ô tìm và bộ lọc. */}
                      <Checkbox aria-label="Chọn tất cả đang hiện"
                        checked={pageRows.length > 0 && pageRows.every((r) => ticked.has(r.id))
                          ? true : pageRows.some((r) => ticked.has(r.id)) ? "indeterminate" : false}
                        onCheckedChange={(on) => setTicked((prev) => {
                          const next = new Map(prev);
                          for (const r of shown) {
                            if (on) next.set(r.id, r);
                            else next.delete(r.id);
                          }
                          return next;
                        })} />
                    </TableHead>
                  ) : null}
                  <TableHead className="px-4">Mã</TableHead>
                  <TableHead className="px-4">Họ tên</TableHead>
                  <TableHead className="px-4">Chức vụ</TableHead>
                  <TableHead className="px-4">Môn dạy</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {loading || shown.length === 0 ? (
                  <TableEmpty colSpan={many ? 5 : 4} loading={loading} title={<>{q || type ? "Không có ai khớp." : (
                        <>
                          Trường chưa khai báo cán bộ nào.{" "}
                          <CrossLink to="/staff" resource="staff" action="create" newTab className="text-primary font-medium">Khai cán bộ</CrossLink>
                        </>
                      )}</>} />
                ) : (
                  pageRows.map((r) => {
                    const active = many ? ticked.has(r.id) : r.id === selected?.id;
                    return (
                      <TableRow key={r.id} className={cn("group/row", LIFT_ROW, "h-12 cursor-pointer", active && "bg-primary/10 hover:bg-primary/10")}
                        onClick={() => (many ? tick(r) : pick(r))}>
                        {many ? (
                          <TableCell className="px-4" onClick={(e) => e.stopPropagation()}>
                            <Checkbox aria-label={`Chọn ${r.name}`} checked={ticked.has(r.id)} onCheckedChange={() => tick(r)} />
                          </TableCell>
                        ) : null}
                        <TableCell className="text-muted-foreground truncate px-4 font-mono text-xs">{r.code ?? "Chưa có mã"}</TableCell>
                        <TableCell className={cn("truncate px-4 font-medium", active && "text-primary")} title={r.name}>{r.name}</TableCell>
                        <TableCell className="truncate px-4">
                          {positionOf(r) ? <Badge variant={positionVariant(r)}>{positionOf(r)}</Badge> : <Missing staffId={r.id} />}
                        </TableCell>
                        <TableCell className="text-muted-foreground truncate px-4" title={r.mainSubject?.name}>
                          {/* Chỉ giáo viên mới cần môn dạy. Giáo viên thiếu môn thì hiện "Chưa khai", cán bộ
                              khác thì hiện "Không dạy". */}
                          {r.mainSubject?.name ?? (r.staffType === "teacher" ? <Missing staffId={r.id} /> : <span className="text-muted-foreground">Không dạy</span>)}
                        </TableCell>
                      </TableRow>
                    );
                  })
                )}
              </TableBody>
            </Table>
            <LoadMore attach={more.attach} hasMore={more.hasMore} />
          </div>

          <div className="flex flex-wrap items-center gap-3 border-t pt-4">
            <span className="text-muted-foreground me-auto text-sm">
              {more.hasMore ? <><span className="tabular-nums">{pageRows.length}</span> / </> : null}
              <span className="text-foreground font-medium tabular-nums">{shown.length}</span> người
            </span>
            <div className="flex items-center gap-3">
              {many ? (
                <Button type="button" disabled={ticked.size === 0}
                  onClick={() => { onPickMany?.([...ticked.values()]); setOpen(false); }}>
                  <Plus />
                  {ticked.size ? `Thêm ${ticked.size} người` : "Thêm"}
                </Button>
              ) : null}
              {!many && selected ? (
                <Button type="button" variant="ghost" onClick={() => pick(null)}>
                  <X />
                  Bỏ chọn
                </Button>
              ) : null}
              <Button type="button" variant="outline" onClick={() => setOpen(false)}>
                Đóng
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>
    </>
  );
}
