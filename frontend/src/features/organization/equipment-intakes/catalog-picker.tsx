import { useCan, useCreate, useInfiniteList, useList, useOne } from "@refinedev/core";
import { Plus, Search, GraduationCap, Boxes, BookOpen } from "lucide-react";
import { keepPreviousData } from "@tanstack/react-query";
import { useEffect, useMemo, useState, type ReactNode } from "react";

import { HelpHint } from "@/shared/components/form/help-hint";
import { ChoiceList, FilterButton, FilterField } from "@/shared/components/data-table/filter-popover";
import { useInfiniteScroll } from "@/shared/hooks/use-infinite-scroll";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Checkbox } from "@/shared/ui/checkbox";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog";
import { Input } from "@/shared/ui/input";
import { Label } from "@/shared/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/shared/ui/select";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/shared/ui/table";
import { ASSET_CATEGORY_LABELS } from "@/domains/equipment/types";
import { CATALOG_ORIGIN_LABELS, TRACKING_TYPE_LABELS } from "@/domains/equipment-catalog/types";
import { SchoolItemDialog } from "@/shared/components/catalog/school-item-dialog";
import type { PickedCatalog } from "@/domains/equipment-catalog/types";
import { errorMessage } from "@/shared/lib/api-error";
import { maxLengthOf, textError } from "@/shared/lib/field-rules";
import { LIFT_ROW } from "@/shared/lib/row-lift";
import { cn } from "@/shared/lib/utils";
import { TableEmpty } from "@/shared/components/data-table/table-empty";

/* eslint-disable @typescript-eslint/no-explicit-any */

const ALL = "__all__";
/** Số thiết bị mỗi lần tải. */
const PAGE_SIZE = 20;


/** Hộp chọn một hoặc nhiều thiết bị trong danh mục. Thiết bị ghi tăng luôn nhận về kho của trường. */
export function CatalogPickerDialog({
  open,
  onOpenChange,
  schoolId,
  exclude,
  onPick,
  mode = "multi",
  title = "Chọn thiết bị trong danh mục",
  description = "Chọn thiết bị trong danh mục để thêm vào phiếu ghi tăng.",
  header,
  body,
  size = "picker",
}: {
  /** Cỡ hộp: `wide` khi phần thân thay thế là bảng nhiều cột (bảng định mức của đề xuất mua sắm). */
  size?: "picker" | "wide";
  title?: string;
  description?: string;
  /** Dải trên đầu hộp, ví dụ tab "Theo định mức", "Toàn bộ danh mục" của đề xuất mua sắm. */
  header?: ReactNode;
  /** Có thì thay cả phần chọn từ danh mục. */
  body?: ReactNode;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  schoolId: number | null;
  /** Thiết bị đã có dòng trong phiếu, vẫn hiện nhưng không chọn lại được. */
  exclude: Set<number>;
  onPick: (rows: PickedCatalog[], roomId: number | null) => void;
  /** `single`: chọn một là đóng ngay, dùng cho ô Thiết bị của một dòng đã có. */
  mode?: "single" | "multi";
}) {
  const single = mode === "single";
  const [term, setTerm] = useState("");
  const [applied, setApplied] = useState("");
  // Lọc sau khi ngừng gõ 300 ms.
  useEffect(() => {
    const t = setTimeout(() => setApplied(term.trim()), 300);
    return () => clearTimeout(t);
  }, [term]);
  const [typeId, setTypeId] = useState<string>(ALL);
  const [subjectId, setSubjectId] = useState<string>(ALL);
  // Cấp học mặc định theo trường. Trường đã có cấp học thì không đổi được, trường chưa khai cấp mới được chọn.
  const { result: school } = useOne<any>({ resource: "schools", id: schoolId ?? "", queryOptions: { enabled: open && !!schoolId } });
  const schoolLevel = school?.educationLevel?.id ? String(school.educationLevel.id) : null;
  const [levelPick, setLevelPick] = useState<string | null>(null);
  const levelId = schoolLevel ?? levelPick ?? ALL;
  // Thiết bị ghi tăng luôn về kho của trường. Không tìm thấy kho thì để trống, backend coi là trong kho.
  const [roomId, setRoomId] = useState<string>("");
  const [selected, setSelected] = useState<Map<number, PickedCatalog>>(new Map());
  const [creating, setCreating] = useState(false);
  const [addingOwn, setAddingOwn] = useState(false);

  // Thêm thiết bị mới ngay tại đây để không phải rời phiếu đang lập.
  // Danh mục do Sở sở hữu nên nút này chỉ hiện khi có quyền `equipment_catalogs:write`.
  const mayCreate = useCan({ resource: "equipment_catalogs", action: "create" }).data?.can ?? false;

  const reset = () => {
    setSelected(new Map());
    setTerm("");
    setApplied("");
    setTypeId(ALL);
    setSubjectId(ALL);
    setLevelPick(null);
    setRoomId("");
  };

  const { result: levels } = useList<any>({
    resource: "education_levels",
    pagination: { pageSize: 20 },
    sorters: [{ field: "sortOrder", order: "asc" }],
    queryOptions: { enabled: open },
  });
  const { result: types } = useList<any>({
    resource: "equipment_types",
    pagination: { pageSize: 200 },
    sorters: [{ field: "sortOrder", order: "asc" }],
    queryOptions: { enabled: open },
  });
  const { result: subjects } = useList<any>({
    resource: "subjects",
    pagination: { pageSize: 200 },
    sorters: [{ field: "sortOrder", order: "asc" }],
    queryOptions: { enabled: open },
  });
  const { result: rooms } = useList<any>({
    resource: "rooms",
    pagination: { pageSize: 200 },
    // Phòng ngừng sử dụng không nhận hàng.
    filters: schoolId ? [{ field: "school.id", operator: "eq", value: schoolId }, { field: "active", operator: "eq", value: true }] : [],
    sorters: [{ field: "name", order: "asc" }],
    queryOptions: { enabled: open && !!schoolId },
  });
  // Kho của trường: phòng loại KHO, cùng quy tắc `isStoreroom` ở backend. Không có mã loại thì theo tên.
  useEffect(() => {
    if (!open || roomId) return;
    const list: any[] = rooms?.data ?? [];
    const store =
      list.find((r) => r.roomType?.systemKey === "KHO") ?? list.find((r) => /(^|\s)kho(\s|$)/i.test(r.name ?? ""));
    if (store) {
      setRoomId(String(store.id));
    }
  }, [open, roomId, rooms]);

  const { result, query } = useInfiniteList<PickedCatalog>({
    resource: "equipment_catalogs",
    filters: [
      { field: "active", operator: "eq", value: true },
      ...(applied ? [{ field: "q", operator: "eq" as const, value: applied }] : []),
      ...(typeId !== ALL ? [{ field: "equipmentType.id", operator: "eq" as const, value: typeId }] : []),
      ...(subjectId !== ALL ? [{ field: "subject.id", operator: "eq" as const, value: subjectId }] : []),
      // Trường đã có cấp học thì không gửi lọc cấp: backend tự giới hạn theo cấp của trường (`levelScope`)
      // và vẫn giữ thiết bị không gắn cấp, thiết bị ngoài danh mục của trường.
      ...(!schoolLevel && levelId !== ALL ? [{ field: "educationLevel.id", operator: "eq" as const, value: levelId }] : []),
    ],
    pagination: { pageSize: PAGE_SIZE },
    sorters: [{ field: "name", order: "asc" }],
    // Giữ kết quả cũ trong lúc chờ để bảng không nháy.
    queryOptions: { enabled: open && !body, placeholderData: keepPreviousData },
  });

  // Cuộn tới cuối bảng thì tải thêm.
  const rows = useMemo(() => (result.data?.pages ?? []).flatMap((p) => (p.data ?? []) as PickedCatalog[]), [result.data]);
  const total = result.data?.pages?.[0]?.total ?? 0;
  const loadMoreRef = useInfiniteScroll({
    hasMore: result.hasNextPage ?? false,
    isFetching: query.isFetchingNextPage,
    onLoadMore: () => void query.fetchNextPage(),
  });
  const pickable = rows.filter((r) => !exclude.has(r.id));

  function toggle(row: PickedCatalog) {
    if (exclude.has(row.id)) return;
    // Chế độ chọn một: bấm dòng là xong.
    if (single) {
      onPick([row], null);
      reset();
      return;
    }
    setSelected((prev) => {
      const next = new Map(prev);
      if (next.has(row.id)) next.delete(row.id);
      else next.set(row.id, row);
      return next;
    });
  }

  return (
    <Dialog
      open={open}
      onOpenChange={(o) => {
        if (!o) reset();
        onOpenChange(o);
      }}
    >
      <DialogContent size={size}>
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          {/* Radix cần mô tả cho trình đọc màn hình, ẩn khỏi giao diện. */}
          <DialogDescription className="sr-only">{description}</DialogDescription>
        </DialogHeader>
        {header}
        {body ?? (
        <>

        {/* Hàng lọc. Ô tìm là <div>, không phải <form>, vì hộp này mở bên trong form phiếu. */}
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative w-80 max-w-full">
            <Search className="text-muted-foreground pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2" />
            <Input
              value={term}
              onChange={(e) => setTerm(e.target.value)}
              onKeyDown={(e) => {
                // Enter áp từ khoá ngay và không submit form phiếu bên ngoài.
                if (e.key === "Enter") {
                  e.preventDefault();
                  setApplied(term.trim());
                }
              }}
              placeholder="Tên hoặc mã DM thiết bị…"
              className="rounded-full pl-8"
              aria-label="Tìm thiết bị"
            />
          </div>
          {/* Trường đã có cấp học thì không có ô chọn cấp, backend cũng từ chối thiết bị của cấp khác. */}
          {/* Bộ lọc hai cột: cấp học và loại thiết bị bên trái, môn học bên phải. */}
          <FilterButton modal count={[schoolLevel ? ALL : levelId, typeId, subjectId].filter((v) => v !== ALL).length}
            contentClassName="w-[38rem]"
            onClear={() => {
              if (!schoolLevel) setLevelPick(ALL);
              setTypeId(ALL);
              setSubjectId(ALL);
            }}>
            <div className="grid grid-cols-2 items-start gap-x-6">
              <div className="grid gap-4">
                {schoolLevel ? null : (
                  <FilterField label="Cấp học" icon={GraduationCap} active={levelId !== ALL}>
                    <ChoiceList value={levelId === ALL ? null : levelId} onChange={(v) => setLevelPick(v ?? ALL)} columns={1}
                      options={(levels?.data ?? []).map((l: any) => ({ value: String(l.id), label: l.name }))} />
                  </FilterField>
                )}
                <FilterField label="Loại thiết bị" icon={Boxes} active={typeId !== ALL}>
                  <ChoiceList value={typeId === ALL ? null : typeId} onChange={(v) => setTypeId(v ?? ALL)} columns={1}
                    className="max-h-none"
                    options={(types?.data ?? []).map((t: any) => ({ value: String(t.id), label: t.name }))} />
                </FilterField>
              </div>
              <FilterField label="Môn học" icon={BookOpen} active={subjectId !== ALL}>
                <ChoiceList value={subjectId === ALL ? null : subjectId} onChange={(v) => setSubjectId(v ?? ALL)} columns={1}
                  className={schoolLevel ? "max-h-[19.5rem]" : "max-h-[27rem]"}
                  options={(subjects?.data ?? []).map((x: any) => ({ value: String(x.id), label: x.name }))} />
              </FilterField>
            </div>
          </FilterButton>
          {mayCreate ? (
            <Button type="button" variant="outline" className="ms-auto" onClick={() => setCreating(true)}>
              <Plus />
              Thêm vào danh mục
            </Button>
          ) : (
            // Trường không ghi danh mục của Sở nhưng thêm được thiết bị ngoài danh mục của riêng mình.
            <span className="ms-auto flex items-center gap-1.5">
              <Button type="button" variant="outline" onClick={() => setAddingOwn(true)}>
                <Plus />
                Thêm ngoài danh mục
              </Button>
              <HelpHint>
                Dùng khi thiết bị không có trong danh mục của Sở.
              </HelpHint>
            </span>
          )}
        </div>

        {/* Chiều cao cố định để hộp không co lại khi lọc ra ít dòng. */}
        <div className="min-h-0 flex-1 overflow-x-hidden overflow-y-auto rounded-md border [&>[data-slot=table-container]]:overflow-visible [&_tbody_tr:last-child]:border-b">
          <Table className="table-fixed">
            <TableHeader className="bg-surface-subtle sticky top-0 z-10">
              <TableRow>
                <TableHead className="w-10">
                  {/* Chỉ chọn hoặc bỏ các dòng đang hiện, giữ các dòng đã chọn ngoài danh sách này. */}
                  <Checkbox
                    checked={pickable.length > 0 && pickable.every((r) => selected.has(r.id))}
                    onCheckedChange={(v) =>
                      setSelected((prev) => {
                        const next = new Map(prev);
                        if (v) pickable.forEach((r) => next.set(r.id, r));
                        else pickable.forEach((r) => next.delete(r.id));
                        return next;
                      })
                    }
                  />
                </TableHead>
                <TableHead className="w-36">Mã DM thiết bị</TableHead>
                <TableHead>Thiết bị</TableHead>
                <TableHead className="w-24">ĐVT</TableHead>
                <TableHead className="w-28">Quản lý</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {rows.length === 0 ? (
                // Tìm không ra thì mời thêm làm thiết bị ngoài danh mục, tên điền sẵn từ khoá vừa gõ.
                <TableEmpty colSpan={5} loading={query.isLoading} filtered={!!applied}
                  title={applied ? <>Không có “{applied}” trong danh mục</> : <>Không có thiết bị nào phù hợp.</>}
                  action={mayCreate ? undefined : (
                    <Button type="button" variant="outline" onClick={() => setAddingOwn(true)}>
                      <Plus />
                      Thêm ngoài danh mục
                    </Button>
                  )} />
              ) : (
                rows.map((row) => {
                  const already = exclude.has(row.id);
                  const tr = (
                    <TableRow
                      key={row.id}
                      className={cn("group/row", LIFT_ROW, already ? "text-warning-text" : "cursor-pointer")}
                      onClick={() => toggle(row)}
                    >
                      <TableCell onClick={(e) => e.stopPropagation()}>
                        <Checkbox
                          disabled={already}
                          checked={selected.has(row.id)}
                          onCheckedChange={() => toggle(row)}
                        />
                      </TableCell>
                      <TableCell className="truncate font-mono text-xs" title={row.code}>{row.code}</TableCell>
                      <TableCell>
                        <div className="flex min-w-0 items-center gap-2">
                          <span className="truncate" title={row.name}>{row.name}</span>
                          {row.ownerSchool ? (
                            <Badge variant="warning" className="shrink-0" title={`Thiết bị riêng của ${row.ownerSchool.name}`}>
                              Ngoài danh mục{row.origin ? ` · ${CATALOG_ORIGIN_LABELS[row.origin] ?? row.origin}` : ""}
                            </Badge>
                          ) : null}
                        </div>
                      </TableCell>
                      <TableCell className="truncate" title={row.unit?.name}>{row.unit?.name ?? <span className="text-muted-foreground">Chưa khai</span>}</TableCell>
                      <TableCell>
                        {row.trackingType ? (
                          <Badge variant={already ? "warning" : row.trackingType === "bulk" ? "info" : "neutral"}>
                            {TRACKING_TYPE_LABELS[row.trackingType] ?? row.trackingType}
                          </Badge>
                        ) : (
                          <span className="text-muted-foreground">Chưa khai</span>
                        )}
                      </TableCell>
                    </TableRow>
                  );
                  if (!already) return tr;
                  return (
                    <Tooltip key={row.id}>
                      <TooltipTrigger asChild>{tr}</TooltipTrigger>
                      <TooltipContent side="top">Thiết bị này đã có trong phiếu. Vui lòng tăng số lượng ở đơn giá tương ứng.</TooltipContent>
                    </Tooltip>
                  );
                })
              )}
            </TableBody>
          </Table>
          {result.hasNextPage ? (
            <div ref={loadMoreRef} className="text-muted-foreground py-3 text-center text-xs">
              {query.isFetchingNextPage ? "Đang tải thêm…" : "Cuộn để tải thêm"}
            </div>
          ) : null}
        </div>

        <div className="flex flex-wrap items-center gap-3 border-t pt-4">
          {total > 0 ? (
            <span className="text-muted-foreground text-sm">
              <span className="tabular-nums">{rows.length}</span> / <span className="text-foreground font-medium tabular-nums">{total}</span> thiết bị
            </span>
          ) : null}
          <div className="ms-auto flex items-center gap-3">
            {single ? null : (
              <span className="text-muted-foreground text-sm">
                Đã chọn <span className="text-foreground font-semibold tabular-nums">{selected.size}</span>
              </span>
            )}
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Huỷ
            </Button>
            {single ? null : (
              <Button
                type="button"
                className="min-w-28"
                disabled={selected.size === 0}
                onClick={() => {
                  onPick([...selected.values()], roomId ? Number(roomId) : null);
                  reset();
                }}
              >
                Thêm {selected.size > 0 ? selected.size : ""} thiết bị
              </Button>
            )}
          </div>
        </div>

        <SchoolItemDialog
          open={addingOwn}
          onOpenChange={setAddingOwn}
          initialName={applied}
          onCreated={(row) => {
            setAddingOwn(false);
            // Vừa thêm xong thì chọn luôn.
            if (single) { onPick([row], null); reset(); }
            else setSelected((prev) => new Map(prev).set(row.id, row));
            void query.refetch?.();
          }}
        />
        <NewCatalogDialog
          open={creating}
          onOpenChange={setCreating}
          types={types?.data ?? []}
          onCreated={(row) => {
            setCreating(false);
            // Vừa thêm xong thì chọn luôn.
            if (single) { onPick([row], null); reset(); }
            else setSelected((prev) => new Map(prev).set(row.id, row));
            void query.refetch?.();
          }}
        />
        </>
        )}
      </DialogContent>
    </Dialog>
  );
}

/**
 * Hộp tạo nhanh một thiết bị danh mục trong lúc lập phiếu, chỉ hỏi mã, tên, đơn vị tính, cách quản lý, loại thiết
 * bị.
 * Đơn vị tính và cách quản lý bắt buộc vì lúc trình phiếu sẽ cần (`Equipment.missingProfile()`).
 */
function NewCatalogDialog({
  open,
  onOpenChange,
  types,
  onCreated,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  types: any[];
  onCreated: (row: PickedCatalog) => void;
}) {
  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [unitId, setUnitId] = useState<string>("");
  const [typeId, setTypeId] = useState<string>(ALL);
  const [tracking, setTracking] = useState("serial");
  const [category, setCategory] = useState<string>(ALL);
  const [error, setError] = useState<string | null>(null);

  const [busy, setBusy] = useState(false);
  const { mutateAsync } = useCreate();
  const { result: units } = useList<any>({
    resource: "units",
    pagination: { pageSize: 200 },
    queryOptions: { enabled: open },
  });

  const codeError = textError("CODE", "Mã DM thiết bị", code);
  const nameError = textError("NAME", "Tên", name);

  const reset = () => {
    setCode(""); setName(""); setUnitId(""); setTypeId(ALL);
    setTracking("serial"); setCategory(ALL); setError(null);
  };

  async function submit() {
    setError(null);
    setBusy(true);
    try {
      const created: any = await mutateAsync({
        resource: "equipment_catalogs",
        values: {
          code: code.trim(),
          name: name.trim(),
          unit: unitId ? { id: Number(unitId) } : undefined,
          equipmentType: typeId !== ALL ? { id: Number(typeId) } : undefined,
          trackingType: tracking,
          assetCategory: category !== ALL ? category : undefined,
          physicalOrDigital: "PHYSICAL",
          active: true,
        },
        successNotification: false,
      });
      const row = created?.data ?? created;
      reset();
      onCreated({
        id: row.id,
        code: row.code,
        name: row.name,
        trackingType: row.trackingType,
        assetCategory: row.assetCategory ?? null,
        physicalOrDigital: row.physicalOrDigital ?? null,
        unit: row.unit ?? null,
        equipmentType: row.equipmentType ?? null,
        subject: row.subject ?? null,
      });
    } catch (e) {
      setError(await errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog open={open} onOpenChange={(o) => { if (!o) reset(); onOpenChange(o); }}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Thêm thiết bị vào danh mục</DialogTitle>
          <DialogDescription>
            Thiết bị này sẽ dùng chung cho mọi trường. Thông tin còn lại bổ sung sau ở màn Danh mục thiết bị.
          </DialogDescription>
        </DialogHeader>

        <div className="grid gap-4 sm:grid-cols-2">
          <div className="space-y-1.5">
            <Label>Mã DM thiết bị <span className="text-destructive">*</span></Label>
            <Input value={code} onChange={(e) => setCode(e.target.value)} placeholder="VD: TB-MAYCHIEU" maxLength={maxLengthOf("CODE")} />
            {codeError ? <p className="text-destructive text-sm">{codeError}</p> : null}
          </div>
          <div className="space-y-1.5">
            <Label>Tên <span className="text-destructive">*</span></Label>
            <Input value={name} onChange={(e) => setName(e.target.value)} placeholder="VD: Máy chiếu đa năng" maxLength={maxLengthOf("NAME")} />
            {nameError ? <p className="text-destructive text-sm">{nameError}</p> : null}
          </div>
          <div className="space-y-1.5">
            <Label>Đơn vị tính <span className="text-destructive">*</span></Label>
            <Select value={unitId} onValueChange={setUnitId}>
              <SelectTrigger className="w-full"><SelectValue placeholder="Vui lòng chọn đơn vị tính" /></SelectTrigger>
              <SelectContent className="max-h-64">
                {(units?.data ?? []).map((u: any) => (
                  <SelectItem key={u.id} value={String(u.id)}>{u.name}</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="space-y-1.5">
            <Label>Loại thiết bị</Label>
            <Select value={typeId === ALL ? "" : typeId} onValueChange={setTypeId}>
              <SelectTrigger className="w-full"><SelectValue placeholder="Vui lòng chọn loại thiết bị" /></SelectTrigger>
              <SelectContent className="max-h-64">
                {typeId === ALL ? null : <SelectItem value={ALL} className="text-muted-foreground">Bỏ chọn</SelectItem>}
                {types.map((t: any) => (
                  <SelectItem key={t.id} value={String(t.id)}>{t.name}</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="space-y-1.5">
            <Label>Cách quản lý <span className="text-destructive">*</span></Label>
            <Select value={tracking} onValueChange={setTracking}>
              <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
              <SelectContent className="max-h-64">
                {Object.entries(TRACKING_TYPE_LABELS).map(([v, l]) => (
                  <SelectItem key={v} value={v}>{l}</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="space-y-1.5">
            <Label>Phân loại kế toán</Label>
            <Select value={category === ALL ? "" : category} onValueChange={setCategory}>
              <SelectTrigger className="w-full"><SelectValue placeholder="Vui lòng chọn phân loại kế toán" /></SelectTrigger>
              <SelectContent className="max-h-64">
                {category === ALL ? null : <SelectItem value={ALL} className="text-muted-foreground">Bỏ chọn</SelectItem>}
                {Object.entries(ASSET_CATEGORY_LABELS).map(([v, l]) => (
                  <SelectItem key={v} value={v}>{l}</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
        </div>

        <p className="text-muted-foreground text-xs">
          Chọn đúng cách quản lý ngay từ đầu. Đã nhập hàng rồi thì không đổi được.
        </p>
        {error ? <p className="text-destructive text-sm">{error}</p> : null}

        <DialogFooter>
          <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>Huỷ</Button>
          <Button
            type="button"
            disabled={busy || !code.trim() || !name.trim() || !unitId || !!codeError || !!nameError}
            onClick={submit}
          >
            Lưu và chọn
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
