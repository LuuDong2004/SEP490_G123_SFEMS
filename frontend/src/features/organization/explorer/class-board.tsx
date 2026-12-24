import { GraduationCap, ListPlus } from "lucide-react";
import { useMemo, useState } from "react";

import { MiniTable, type MiniColumn, type MiniView } from "@/features/organization/explorer/mini-table";
import { QuickAddClasses, useGradeFilters } from "@/features/organization/resources/class-extra";
import { Badge } from "@/shared/ui/badge";
import { Skeleton } from "@/shared/ui/skeleton";
import { useSchoolYear } from "@/shared/hooks/use-school-year";

/* eslint-disable @typescript-eslint/no-explicit-any */

const num = new Intl.NumberFormat("vi-VN", { useGrouping: false });
const students = (rows: any[]) => rows.reduce((n: number, r: any) => n + (r.studentCount ?? 0), 0);
const missing = <span className="text-muted-foreground">Chưa có</span>;

// Cột nào cũng khai bề rộng, chỉ cột cuối nhận phần dư để các cột không cách nhau quá xa.
const COLUMNS: MiniColumn[] = [
  {
    header: "Lớp",
    className: "w-40",
    cell: (c) => (
      <span className="flex items-center gap-2">
        <span className="font-medium">{c.code}</span>
        {c.active === false ? <Badge variant="neutral">Ngừng</Badge> : null}
      </span>
    ),
  },
  { header: "Sĩ số", className: "w-24 text-right tabular-nums", cell: (c) => (c.studentCount != null ? num.format(c.studentCount) : <span className="text-muted-foreground">Chưa khai</span>) },
  { header: "GV chủ nhiệm", className: "w-80", cell: (c) => c.homeroomTeacher?.name ?? missing },
  { header: "Phòng học", cell: (c) => c.room?.name ?? missing },
];

/** Mỗi khối một nhóm thu gọn được. */
const VIEWS: MiniView[] = [
  {
    key: "grade",
    label: "Theo khối",
    groupBy: (c) => ({ key: String(c.grade?.id ?? "none"), label: c.grade?.name ?? "Chưa gán khối", icon: <GraduationCap /> }),
    summary: (rows) => `${num.format(students(rows))} HS`,
    footer: (rows) => `${num.format(rows.length)} lớp · ${num.format(students(rows))} HS`,
  },
];

/** Lớp học của một trường, gom theo khối. Lọc theo năm học đang làm việc và theo khối của cấp học của trường. */
export function ClassBoard({
  schoolId,
  onCreate,
  onOpen,
  onEdit,
}: {
  schoolId: number;
  onCreate: () => void;
  onOpen: (id: number) => void;
  onEdit: (id: number) => void;
}) {
  const [quickOpen, setQuickOpen] = useState(false);
  // Năm học đang chọn trên header.
  const { id: workingYear, years, loading: yearsLoading } = useSchoolYear();
  const yearId = workingYear != null ? String(workingYear) : "";

  const gradeFilters = useGradeFilters(schoolId);
  const filters = useMemo(
    () => [
      { field: "school.id", operator: "eq" as const, value: schoolId },
      ...(yearId ? [{ field: "schoolYear.id", operator: "eq" as const, value: yearId }] : []),
    ],
    [schoolId, yearId],
  );

  // Chờ biết năm học rồi mới đọc lớp, tránh hiện lẫn lớp của mọi năm.
  if (!yearId && (yearsLoading || years.length > 0)) return <Skeleton className="h-64 w-full" />;

  return (
    <>
      <QuickAddClasses schoolId={schoolId} open={quickOpen} onOpenChange={setQuickOpen} />
      <MiniTable
        resource="school_classes"
        path="/school-classes"
        filters={filters}
        columns={COLUMNS}
        views={VIEWS}
        unit="lớp"
        emptyText="Không có lớp nào."
        createLabel="Thêm lớp"
        onCreate={() => onCreate()}
        onOpen={(c) => onOpen(c.id)}
        onEdit={(c) => onEdit(c.id)}
        createMenu={[{ label: "Thêm nhanh nhiều lớp", icon: <ListPlus />, onSelect: () => setQuickOpen(true) }]}
        facet={{ field: "grade.id", resource: "grades", allLabel: "Tất cả khối", icon: <GraduationCap />, label: "khối", filters: gradeFilters }}
      />
    </>
  );
}
