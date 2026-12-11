import { useNotification } from "@refinedev/core";
import { useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, ArrowRight, Loader2, Search } from "lucide-react";
import { useMemo, useState } from "react";

import { kyInstance } from "@/shared/api/data";
import { errorMessage } from "@/shared/lib/api-error";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Badge } from "@/shared/ui/badge";
import { Checkbox } from "@/shared/ui/checkbox";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { Input } from "@/shared/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/shared/ui/select";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/shared/ui/table";
import {
  STUDENT_OUTCOME_LABELS,
  type InitClasses,
  type InitResult,
  type StudentOutcome,
  type StudentPlan,
} from "@/domains/school-year/types";

const CLASS_OPTIONS: { value: InitClasses; label: string; hint: string }[] = [
  { value: "PROMOTE", label: "Lên lớp tự động", hint: "10A1 → 11A1; lớp cuối cấp ra trường" },
  { value: "COPY", label: "Chép nguyên danh sách lớp năm trước", hint: "Giữ khối, tên lớp, chủ nhiệm" },
  { value: "EMPTY", label: "Để trống", hint: "Trường tự khai lớp" },
];

/** Lớp mới theo kết quả — cùng quy tắc với máy chủ: lên lớp "10A1" → "11A1", lưu ban giữ lớp cũ. */
function targetClass(p: StudentPlan, o: StudentOutcome): string | null {
  if (o === "REPEAT") return p.fromClass;
  if (o !== "PROMOTE") return null;
  const m = /^(\d{1,2})(.*)$/.exec(p.fromClass ?? "");
  return m ? `${Number(m[1]) + 1}${m[2]}` : p.fromClass;
}

/** Kết quả mặc định: đã nghỉ không chuyển, lớp cuối cấp ra trường, còn lại lên lớp. */
const defaultOutcome = (p: StudentPlan): StudentOutcome => (!p.active ? "LEAVE" : p.lastGrade ? "GRADUATE" : "PROMOTE");

/** Kết quả chọn được cho một em: lớp cuối cấp thì ra trường thay cho lên lớp. */
const outcomesOf = (p: StudentPlan): StudentOutcome[] => [p.lastGrade ? "GRADUATE" : "PROMOTE", "REPEAT", "LEAVE"];

const OUTCOME_VARIANT: Record<StudentOutcome, "success" | "warning" | "info" | "neutral"> = {
  PROMOTE: "success",
  REPEAT: "warning",
  GRADUATE: "info",
  LEAVE: "neutral",
};

/**
 * Khai dữ liệu năm học mới (năm vừa thành hiện hành) cho trường của người dùng: lớp, học sinh (khi lên lớp tự động), phân công giáo viên,
 * điều chỉnh chuẩn chép từ năm liền trước.
 * Việc của từng trường — Sở không khởi tạo thay.
 *
 * <p>Lên lớp có chuyển học sinh thì qua bước <b>rà soát</b> trước: bảng mọi học sinh năm trước với kết quả mặc định, trường
 * sửa từng em (lưu ban, nghỉ học, chuyển trường) hoặc nhiều em một lúc, rồi mới bấm Nâng lớp. Chưa bấm thì chưa ghi gì.
 */
export function InitYearDialog({ fromYear, target, onClose, onDone }: {
  fromYear?: string;
  target: { id: number; name: string };
  onClose: () => void;
  onDone: (yearId: number) => void;
}) {
  const { open: notify } = useNotification();
  const qc = useQueryClient();
  const [classes, setClasses] = useState<InitClasses>("PROMOTE");
  const [students, setStudents] = useState(true);
  const [assignments, setAssignments] = useState(true);
  const [adjustments, setAdjustments] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // Bước rà soát học sinh: danh sách năm trước và kết quả trường đã chọn cho từng em.
  const [plan, setPlan] = useState<StudentPlan[] | null>(null);
  const [outcomes, setOutcomes] = useState<Record<number, StudentOutcome>>({});
  // Lớp mới trường chọn khác lớp mặc định (VD 10A1 lên 11A2). Không có = lớp theo kết quả.
  const [moves, setMoves] = useState<Record<number, string>>({});
  const review = classes === "PROMOTE" && students;

  /** Mở bước rà soát: đọc danh sách học sinh năm trước (chưa ghi gì). */
  const openReview = async () => {
    setBusy(true);
    setError(null);
    try {
      const rows = await kyInstance.get("school_year_profiles/init/students", {
        searchParams: { schoolYearId: target.id },
        timeout: 60_000,
      }).json<StudentPlan[]>();
      setPlan(rows);
      setOutcomes(Object.fromEntries(rows.map((p) => [p.studentId, p.outcome])));
      setMoves({});
    } catch (e) {
      setError(await errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  const run = async () => {
    setBusy(true);
    setError(null);
    try {
      const r = await kyInstance.post("school_year_profiles/init", {
        json: {
          schoolYearId: target.id,
          classes,
          copyAssignments: assignments,
          copyAdjustments: adjustments,
          copyStudents: review,
          students: review && plan ? plan.map((p) => ({
            studentId: p.studentId,
            outcome: outcomes[p.studentId] ?? p.outcome,
            toClass: moves[p.studentId] ?? null,
          })) : null,
        },
        timeout: 120_000,
      }).json<InitResult>();
      const promoted = r.students - r.repeated;
      notify?.({
        type: "success",
        message: `Đã khai dữ liệu ${target.name.toLowerCase()}, rà soát rồi xác nhận đã khai`,
        description: `${r.classes} lớp · ${promoted} học sinh lên lớp`
          + (r.repeated > 0 ? ` · ${r.repeated} lưu ban` : "")
          + (r.graduated > 0 ? ` · ${r.graduated} ra trường` : "")
          + (r.left > 0 ? ` · ${r.left} không chuyển` : "")
          + ` · ${r.assignments} phân công · ${r.adjustments} điều chỉnh`,
      });
      // Em chưa chuyển được (lớp mới đã có học sinh từ trước): báo riêng để trường không tưởng đã đủ.
      if (r.unplaced > 0) {
        notify?.({
          type: "error",
          message: `${r.unplaced} học sinh chưa chuyển sang năm mới`,
          description: `Lớp ${r.unplacedClasses.join(", ")} đã có học sinh từ trước nên hệ thống không thêm vào. Thêm các em ở màn Học sinh`,
        });
      }
      await qc.invalidateQueries();
      onDone(target.id);
    } catch (e) {
      setError(await errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  if (plan) {
    return (
      <StudentReview target={target} fromYear={fromYear} plan={plan} outcomes={outcomes} setOutcomes={setOutcomes}
        moves={moves} setMoves={setMoves}
        busy={busy} error={error} onBack={() => { setPlan(null); setError(null); }} onClose={onClose} onRun={() => void run()} />
    );
  }

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent size="sm">
        <DialogHeader>
          <DialogTitle>Khai dữ liệu {target.name.toLowerCase()}</DialogTitle>
        </DialogHeader>
        <div className="space-y-4 text-sm">
          <fieldset className="space-y-2">
            <legend className="mb-2 font-medium">Lớp học{fromYear ? ` (từ ${fromYear.toLowerCase()})` : ""}</legend>
            {CLASS_OPTIONS.map((o) => (
              <label key={o.value} className={cn("flex cursor-pointer items-start gap-3 rounded-lg border px-3 py-2.5",
                classes === o.value && "border-primary bg-primary/[0.04]")}>
                <input type="radio" name="init-classes" className="accent-primary mt-0.5 size-4" checked={classes === o.value}
                  onChange={() => setClasses(o.value)} />
                <span>
                  <span className="block font-medium">{o.label}</span>
                  <span className="text-muted-foreground text-xs">{o.hint}</span>
                </span>
              </label>
            ))}
          </fieldset>
          <label className={cn("flex items-start gap-3", classes !== "PROMOTE" && "text-muted-foreground")}>
            <Checkbox className="mt-0.5" checked={classes === "PROMOTE" && students} disabled={classes !== "PROMOTE"}
              onCheckedChange={(v) => setStudents(v === true)} />
            <span>
              <span className="block">Chuyển học sinh lên lớp mới</span>
              <span className="text-muted-foreground text-xs">
                {classes === "PROMOTE"
                  ? "Học sinh lớp 10A1 sang 11A1, lớp cuối cấp ra trường. Bước sau rà soát danh sách, sửa em lưu ban, nghỉ học trước khi nâng lớp"
                  : "Chỉ áp dụng khi chọn lên lớp tự động"}
              </span>
            </span>
          </label>
          <label className="flex items-center gap-3">
            <Checkbox checked={assignments} onCheckedChange={(v) => setAssignments(v === true)} />
            Chép phân công giáo viên (bỏ cán bộ đã nghỉ)
          </label>
          <label className="flex items-center gap-3">
            <Checkbox checked={adjustments} onCheckedChange={(v) => setAdjustments(v === true)} />
            Chép điều chỉnh chuẩn tối thiểu, chờ xác nhận lại
          </label>
          {error ? <p className="text-destructive-text">{error}</p> : null}
        </div>
        <DialogFooter>
          {/* Nút "Huỷ" */}
          <Button type="button" variant="outline" onClick={onClose}>Huỷ</Button>
          {review ? (
            // Nút "Tiếp: rà soát học sinh"
            <Button type="button" disabled={busy} onClick={() => void openReview()}>
              {busy ? <Loader2 className="animate-spin" /> : null}
              Tiếp: rà soát học sinh
              <ArrowRight />
            </Button>
          ) : (
            // Nút "Khai dữ liệu"
            <Button type="button" disabled={busy} onClick={() => void run()}>
              {busy ? <Loader2 className="animate-spin" /> : null}
              Khai dữ liệu
            </Button>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

/**
 * Bước rà soát học sinh trước khi nâng lớp: mỗi dòng một em năm trước — lớp cũ, kết quả, lớp mới. Lọc theo lớp, tìm theo mã
 * hoặc tên; chọn nhiều dòng để đổi kết quả một lúc. Dòng trường đã đổi khác mặc định được tô nền.
 */
function StudentReview({ target, fromYear, plan, outcomes, setOutcomes, moves, setMoves, busy, error, onBack, onClose, onRun }: {
  target: { id: number; name: string };
  fromYear?: string;
  plan: StudentPlan[];
  outcomes: Record<number, StudentOutcome>;
  setOutcomes: (f: (o: Record<number, StudentOutcome>) => Record<number, StudentOutcome>) => void;
  moves: Record<number, string>;
  setMoves: (f: (m: Record<number, string>) => Record<number, string>) => void;
  busy: boolean;
  error: string | null;
  onBack: () => void;
  onClose: () => void;
  onRun: () => void;
}) {
  const [klass, setKlass] = useState<string>("all");
  const [query, setQuery] = useState("");
  const [picked, setPicked] = useState<Set<number>>(new Set());
  const classes = useMemo(() => [...new Set(plan.map((p) => p.fromClass))], [plan]);
  // Lớp năm trước theo khối — lớp mới chọn được: lên lớp = lớp lên khối của các lớp cùng khối, lưu ban = các lớp cùng khối.
  const byGrade = useMemo(() => {
    const map = new Map<string, StudentPlan[]>();
    for (const p of plan) if (!map.has(p.grade) || !map.get(p.grade)!.some((x) => x.fromClass === p.fromClass)) {
      map.set(p.grade, [...(map.get(p.grade) ?? []), p]);
    }
    return map;
  }, [plan]);
  const choicesOf = (p: StudentPlan, o: StudentOutcome): string[] => {
    if (o !== "PROMOTE" && o !== "REPEAT") return [];
    const list = (byGrade.get(p.grade) ?? []).map((x) => targetClass(x, o)).filter((c): c is string => !!c);
    return [...new Set(list)].sort((a, b) => a.localeCompare(b, "vi", { numeric: true }));
  };
  const toOf = (p: StudentPlan) => {
    const o = outcomeOf(p);
    return o === "PROMOTE" || o === "REPEAT" ? (moves[p.studentId] ?? targetClass(p, o)) : null;
  };
  const outcomeOf = (p: StudentPlan) => outcomes[p.studentId] ?? p.outcome;
  const q = query.trim().toLowerCase();
  const rows = plan.filter((p) => (klass === "all" || p.fromClass === klass)
    && (!q || p.code.toLowerCase().includes(q) || p.name.toLowerCase().includes(q)));
  const counts = plan.reduce<Record<StudentOutcome, number>>((acc, p) => {
    acc[outcomeOf(p)] += 1;
    return acc;
  }, { PROMOTE: 0, REPEAT: 0, GRADUATE: 0, LEAVE: 0 });
  const isChanged = (p: StudentPlan) => outcomeOf(p) !== defaultOutcome(p) || moves[p.studentId] != null;
  const changed = plan.filter(isChanged).length;
  const allPicked = rows.length > 0 && rows.every((p) => picked.has(p.studentId));

  // Đổi kết quả thì lớp mới về lớp theo kết quả mới.
  const clearMoves = (ids: number[]) => setMoves((cur) => {
    const next = { ...cur };
    for (const id of ids) delete next[id];
    return next;
  });
  const setOne = (id: number, o: StudentOutcome) => {
    setOutcomes((cur) => ({ ...cur, [id]: o }));
    clearMoves([id]);
  };
  const setMove = (p: StudentPlan, c: string) => setMoves((cur) => {
    const next = { ...cur };
    if (c === targetClass(p, outcomeOf(p))) delete next[p.studentId];
    else next[p.studentId] = c;
    return next;
  });
  /** Xếp các dòng đang chọn vào một lớp mới — chỉ dòng có lớp đó trong lựa chọn của mình (đúng khối). */
  const movePicked = (c: string) => {
    for (const p of plan) {
      if (picked.has(p.studentId) && choicesOf(p, outcomeOf(p)).includes(c)) setMove(p, c);
    }
    setPicked(new Set());
  };
  const pickedChoices = [...new Set(plan.filter((p) => picked.has(p.studentId)).flatMap((p) => choicesOf(p, outcomeOf(p))))]
    .sort((a, b) => a.localeCompare(b, "vi", { numeric: true }));
  /** Đổi kết quả các dòng đang chọn. "ADVANCE" = lên lớp, lớp cuối cấp thì ra trường. */
  const setPicked_ = (o: StudentOutcome | "ADVANCE") => {
    setOutcomes((cur) => {
      const next = { ...cur };
      for (const p of plan) {
        if (!picked.has(p.studentId)) continue;
        next[p.studentId] = o === "ADVANCE" ? (p.lastGrade ? "GRADUATE" : "PROMOTE") : o;
      }
      return next;
    });
    clearMoves([...picked]);
    setPicked(new Set());
  };
  const togglePage = (on: boolean) => setPicked((cur) => {
    const next = new Set(cur);
    for (const p of rows) {
      if (on) next.add(p.studentId);
      else next.delete(p.studentId);
    }
    return next;
  });

  return (
    <Dialog open onOpenChange={(o) => !o && !busy && onClose()}>
      <DialogContent size="wide">
        <DialogHeader>
          <DialogTitle>Rà soát học sinh lên lớp — {target.name.toLowerCase()}</DialogTitle>
          <DialogDescription>
            Học sinh {fromYear ? fromYear.toLowerCase() : "năm trước"}: sửa em lưu ban, nghỉ học, chuyển trường, đổi lớp mới
            (VD 10A1 lên 11A2) rồi bấm Nâng lớp. Chưa bấm Nâng lớp thì chưa ghi gì.
          </DialogDescription>
        </DialogHeader>

        <div className="flex flex-wrap items-center gap-2">
          <div className="relative w-64">
            <Search className="text-muted-foreground absolute top-1/2 left-3 size-4 -translate-y-1/2" />
            <Input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Tìm theo mã hoặc tên..." className="ps-9" />
          </div>
          <Select value={klass} onValueChange={setKlass}>
            <SelectTrigger className="w-40"><SelectValue /></SelectTrigger>
            <SelectContent>
              <SelectItem value="all">Tất cả lớp</SelectItem>
              {classes.map((c) => <SelectItem key={c} value={c}>Lớp {c}</SelectItem>)}
            </SelectContent>
          </Select>
          <div className="ms-auto flex flex-wrap items-center gap-1.5 text-sm">
            {(Object.keys(STUDENT_OUTCOME_LABELS) as StudentOutcome[]).map((o) => (
              <Badge key={o} variant={OUTCOME_VARIANT[o]}>{STUDENT_OUTCOME_LABELS[o]}: {counts[o]}</Badge>
            ))}
          </div>
        </div>

        {picked.size > 0 ? (
          <div className="bg-primary/[0.06] flex flex-wrap items-center gap-2 rounded-lg px-3 py-2 text-sm">
            <span className="font-medium">Đã chọn {picked.size} học sinh:</span>
            {/* Nút "Lên lớp / ra trường" (các dòng đã chọn) */}
            <Button type="button" size="sm" variant="outline" onClick={() => setPicked_("ADVANCE")}>Lên lớp / ra trường</Button>
            {/* Nút "Lưu ban" (các dòng đã chọn) */}
            <Button type="button" size="sm" variant="outline" onClick={() => setPicked_("REPEAT")}>Lưu ban</Button>
            {/* Nút "Không chuyển" (các dòng đã chọn) */}
            <Button type="button" size="sm" variant="outline" onClick={() => setPicked_("LEAVE")}>Không chuyển</Button>
            {pickedChoices.length > 0 ? (
              <Select value="" onValueChange={movePicked}>
                <SelectTrigger size="sm" className="w-40"><SelectValue placeholder="Xếp vào lớp…" /></SelectTrigger>
                <SelectContent>
                  {pickedChoices.map((c) => <SelectItem key={c} value={c}>Lớp {c}</SelectItem>)}
                </SelectContent>
              </Select>
            ) : null}
            {/* Nút "Bỏ chọn" */}
            <Button type="button" size="sm" variant="ghost" onClick={() => setPicked(new Set())}>Bỏ chọn</Button>
          </div>
        ) : null}

        <div className="min-h-0 flex-1 overflow-auto rounded-md border [&>[data-slot=table-container]]:overflow-visible">
          <Table>
            <TableHeader className="bg-muted sticky top-0 z-10">
              <TableRow>
                <TableHead className="w-10">
                  <Checkbox checked={allPicked} onCheckedChange={(v) => togglePage(v === true)} aria-label="Chọn tất cả dòng đang hiện" />
                </TableHead>
                <TableHead className="w-12">STT</TableHead>
                <TableHead className="w-36">Mã HS</TableHead>
                <TableHead>Họ và tên</TableHead>
                <TableHead className="w-28">Ngày sinh</TableHead>
                <TableHead className="w-24">Lớp cũ</TableHead>
                <TableHead className="w-44">Kết quả</TableHead>
                <TableHead className="w-32">Lớp mới</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {rows.length === 0 ? (
                <TableRow><TableCell colSpan={8} className="text-muted-foreground py-8 text-center">Không có học sinh nào.</TableCell></TableRow>
              ) : rows.map((p, i) => {
                const o = outcomeOf(p);
                const to = toOf(p);
                const choices = choicesOf(p, o);
                return (
                  <TableRow key={p.studentId} className={cn(isChanged(p) && "bg-warning/10")}>
                    <TableCell>
                      <Checkbox checked={picked.has(p.studentId)} aria-label={`Chọn ${p.name}`}
                        onCheckedChange={(v) => setPicked((cur) => {
                          const next = new Set(cur);
                          if (v === true) next.add(p.studentId);
                          else next.delete(p.studentId);
                          return next;
                        })} />
                    </TableCell>
                    <TableCell className="text-muted-foreground tabular-nums">{i + 1}</TableCell>
                    <TableCell className="font-mono text-xs">{p.code}</TableCell>
                    <TableCell>
                      {p.name}
                      {!p.active ? <Badge variant="neutral" className="ms-2">Đã nghỉ</Badge> : null}
                    </TableCell>
                    <TableCell className="tabular-nums">{p.birthDate ? p.birthDate.split("-").reverse().join("/") : ""}</TableCell>
                    <TableCell>{p.fromClass}</TableCell>
                    <TableCell>
                      <Select value={o} onValueChange={(v) => setOne(p.studentId, v as StudentOutcome)}>
                        <SelectTrigger size="sm" className="w-36"><SelectValue /></SelectTrigger>
                        <SelectContent>
                          {outcomesOf(p).map((x) => <SelectItem key={x} value={x}>{STUDENT_OUTCOME_LABELS[x]}</SelectItem>)}
                        </SelectContent>
                      </Select>
                    </TableCell>
                    <TableCell>
                      {to && choices.length > 1 ? (
                        <Select value={to} onValueChange={(c) => setMove(p, c)}>
                          <SelectTrigger size="sm" className="w-28 font-medium"><SelectValue /></SelectTrigger>
                          <SelectContent>
                            {choices.map((c) => <SelectItem key={c} value={c}>{c}</SelectItem>)}
                          </SelectContent>
                        </Select>
                      ) : to ? <span className="font-medium">{to}</span> : <span className="text-muted-foreground">—</span>}
                    </TableCell>
                  </TableRow>
                );
              })}
            </TableBody>
          </Table>
        </div>
        {error ? <p className="text-destructive-text text-sm">{error}</p> : null}

        <DialogFooter className="sm:justify-between">
          <span className="text-muted-foreground self-center text-sm">
            {plan.length} học sinh{changed > 0 ? ` · đã đổi ${changed} em khác mặc định` : ""}
          </span>
          <div className="flex gap-2">
            {/* Nút "Quay lại" */}
            <Button type="button" variant="outline" disabled={busy} onClick={onBack}><ArrowLeft />Quay lại</Button>
            {/* Nút "Nâng lớp" */}
            <Button type="button" disabled={busy} onClick={onRun}>
              {busy ? <Loader2 className="animate-spin" /> : null}
              Nâng lớp
            </Button>
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
