import type { BaseRecord, HttpError } from "@refinedev/core";
import type { UseTableReturnType } from "@refinedev/react-table";
import type { ColumnFiltersState } from "@tanstack/react-table";
import { useEffect } from "react";
import { MapPin } from "lucide-react";

import { campusKindLabel } from "@/domains/facility/types";
import { IconFilter } from "@/shared/components/data-table/icon-filter";
import { CAMPUS_KIND_VARIANTS } from "@/shared/lib/status-variants";
import { cn } from "@/shared/lib/utils";
import { Badge } from "@/shared/ui/badge";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/shared/ui/select";
import { CAMPUS_FILTER_FIELD, effectiveCampus, kindOf, useCampusOptions, useCampusScope, usePinnedCampusId, type CampusLike } from "@/shared/components/campus/use-campus";
import { usePerspective } from "@/shared/hooks/use-perspective";

const ALL = "all";

/** Tên cơ sở kèm nhãn loại (Trường chính, Phân hiệu, Điểm trường). */
export function CampusName({ campus, className }: { campus: CampusLike | null | undefined; className?: string }) {
  if (!campus) return <span className="text-muted-foreground">Chưa gắn cơ sở</span>;
  const kind = kindOf(campus);
  return (
    <span className={cn("flex min-w-0 items-center gap-1.5", className)}>
      <span className="min-w-0 truncate" title={campus.name ?? undefined}>{campus.name}</span>
      <Badge size="sm" variant={CAMPUS_KIND_VARIANTS[kind]} className="shrink-0">
        {campusKindLabel({ primaryCampus: kind === "main", branch: kind === "branch" })}
      </Badge>
    </span>
  );
}

/** Ô Cơ sở của danh sách phiếu. Phiếu thuộc nhiều cơ sở thì nối các tên lại. */
export function CampusesCell({ campuses }: { campuses: CampusLike[] | null | undefined }) {
  if (!campuses?.length) return <span className="text-muted-foreground">Chưa gắn cơ sở</span>;
  if (campuses.length === 1) return <CampusName campus={campuses[0]} />;
  const names = campuses.map((c) => c.name ?? String(c.id)).join(", ");
  return <span className="block min-w-0 truncate" title={names}>{names}</span>;
}

/** Ô Cơ sở của bảng cơ sở vật chất: cơ sở thực tế của dòng, kèm loại. */
export function CampusCell({ campus }: { campus: CampusLike | null | undefined }) {
  const { campuses } = useCampusScope();
  return <CampusName campus={effectiveCampus(campus, campuses)} />;
}

/** Nút lọc Cơ sở của bảng. Ẩn khi tài khoản chỉ thuộc một cơ sở hoặc trường chỉ có một cơ sở. */
export function CampusTableFilter<T extends BaseRecord>({ table }: { table: UseTableReturnType<T, HttpError> }) {
  const { show, campuses } = useCampusScope();
  if (!show) return null;
  const { setColumnFilters, getState } = table.reactTable;
  const entries = getState().columnFilters as unknown as { id: string; value: unknown }[];
  const active = entries.find((e) => e.id === CAMPUS_FILTER_FIELD)?.value;
  return (
    <IconFilter
      icon={<MapPin />}
      label="cơ sở"
      allLabel="Mọi cơ sở"
      groups={[{ items: campuses.map((c) => ({ key: String(c.id), label: c.name ?? String(c.id) })) }]}
      value={active != null && active !== "" ? String(active) : null}
      onChange={(v) =>
        setColumnFilters((prev) => {
          const others = (prev as unknown as { id: string }[]).filter((e) => e.id !== CAMPUS_FILTER_FIELD);
          return (v == null ? others : [...others, { id: CAMPUS_FILTER_FIELD, operator: "eq", value: v }]) as ColumnFiltersState;
        })
      }
    />
  );
}

/**
 * Ô chọn phạm vi của tài khoản trường: "Cả trường" (`null`) hoặc một cơ sở.
 * `current` là phạm vi đang lưu, vẫn hiện được khi cơ sở đó không còn trong danh sách.
 */
export function CampusScopeSelect({ value, onChange, schoolId, current, disabled, id }: {
  value: number | null;
  onChange: (value: number | null) => void;
  schoolId?: number | null;
  current?: { id: number; name?: string | null } | null;
  disabled?: boolean;
  id?: string;
}) {
  const campuses = useCampusOptions(schoolId);
  const options = current && !campuses.some((c) => c.id === current.id) ? [...campuses, current] : campuses;
  // Người cấp tài khoản chỉ quản lý một cơ sở thì chỉ cấp được cho cơ sở đó, backend cũng kiểm tra.
  const pinned = usePinnedCampusId();
  useEffect(() => {
    if (pinned != null && value !== pinned) onChange(pinned);
  }, [pinned, value, onChange]);
  return (
    <Select value={pinned != null ? String(pinned) : value == null ? ALL : String(value)}
      onValueChange={(v) => onChange(v === ALL ? null : Number(v))} disabled={disabled || pinned != null}>
      <SelectTrigger id={id} className="w-full max-w-[20rem]"><SelectValue /></SelectTrigger>
      <SelectContent>
        {pinned == null ? <SelectItem value={ALL}>Cả trường</SelectItem> : null}
        {options.map((c) => (
          <SelectItem key={c.id} value={String(c.id)}>
            {c.name}{kindOf(c) === "main" ? " (trường chính)" : ""}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  );
}

/** Nhãn phạm vi trên danh sách tài khoản: "Cả trường" hoặc tên cơ sở. */
export function CampusScopeBadge({ campus }: { campus: { name?: string | null } | null | undefined }) {
  return campus ? <Badge variant="info">{campus.name}</Badge> : <Badge variant="neutral">Cả trường</Badge>;
}

/**
 * Nút lọc Cơ sở của báo cáo (`campusId` gửi lên backend). Chỉ hiện khi đang xem một trường có từ hai cơ sở
 * và tài khoản không bị giới hạn trong một cơ sở. Không chọn là cả trường.
 */
export function CampusFilterButton({ schoolId, value, onChange, labeled }: {
  schoolId?: number | null;
  value: number | null;
  onChange: (value: number | null) => void;
  labeled?: boolean;
}) {
  const { perspective } = usePerspective();
  const pinned = usePinnedCampusId();
  const school = perspective === "school";
  const enabled = pinned == null && (school || schoolId != null);
  const campuses = useCampusOptions(school ? null : schoolId, enabled);
  if (!enabled || campuses.length < 2) return null;
  return (
    <IconFilter
      icon={<MapPin />}
      label="cơ sở"
      allLabel="Cả trường"
      labeled={labeled}
      prefix="Cơ sở"
      groups={[{ items: campuses.map((c) => ({ key: String(c.id), label: c.name ?? String(c.id) })) }]}
      value={value != null && campuses.some((c) => c.id === value) ? String(value) : null}
      onChange={(v) => onChange(v == null ? null : Number(v))}
    />
  );
}

/** Nhãn "Cơ sở: <tên>" ở đầu màn số liệu, chỉ hiện với tài khoản bị giới hạn trong một cơ sở. */
export function PinnedCampusBadge({ className }: { className?: string }) {
  const pinned = usePinnedCampusId();
  const { perspective } = usePerspective();
  const campuses = useCampusOptions(null, pinned != null && perspective === "school");
  if (pinned == null) return null;
  const name = campuses.find((c) => c.id === pinned)?.name;
  if (!name) return null;
  return <Badge variant="info" className={className}>Cơ sở: {name}</Badge>;
}
