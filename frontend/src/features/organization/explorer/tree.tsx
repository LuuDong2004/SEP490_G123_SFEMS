import { useCan, useInfiniteList } from "@refinedev/core";
import {
  Building2,
  ChevronRight,
  DoorOpen,
  Hotel,
  IdCard,
  Landmark,
  Loader2,
  PackageSearch,
  School,
} from "lucide-react";
import { useState, type ReactNode } from "react";
import { Link } from "react-router";

import { useInfiniteScroll } from "@/shared/hooks/use-infinite-scroll";
import { count } from "@/shared/lib/chart-palette";
import { cn } from "@/shared/lib/utils";

/* eslint-disable @typescript-eslint/no-explicit-any */

export type NodeKind =
  | "root"
  /** Cơ quan quản lý, tầng giữa của cây. */
  | "body"
  | "school"
  | "campus"
  | "building"
  | "room"
  | "staff"
  | "equipment";

/**
 * Màu của một nhánh theo cấp quản lý: Sở đỏ, cơ quan quản lý địa phương xanh, trường vàng, nhóm chưa xác định màu
 * cảnh báo.
 * Cơ sở, khối nhà, phòng giữ màu trung tính. Màu lấy từ token, không dùng nền trong suốt vì sẽ đổi màu khi dòng
 * được chọn.
 */
type Tone = "so" | "gov" | "school" | "warn" | "plain";

const TONES: Record<Tone, { icon: string; badge: string }> = {
  so: { icon: "text-destructive", badge: "text-destructive" },
  gov: { icon: "text-info", badge: "text-info-text bg-info-subtle" },
  school: { icon: "text-gold-600", badge: "text-gold-text bg-gold-subtle" },
  warn: { icon: "text-warning", badge: "text-warning-text bg-warning-subtle" },
  plain: { icon: "text-muted-foreground", badge: "text-muted-foreground" },
};

export type TreeNode = {
  kind: NodeKind;
  id: number | null;
  label: string;
  schoolId: number | null;
  /** Bản ghi gốc (trường, cơ sở, khối nhà, phòng). */
  record?: any;
  /** Màu của tầng. Không có thì suy từ `kind`. */
  tone?: Tone;
};

export const nodeKey = (n: TreeNode) => `${n.kind}:${n.id ?? ""}:${n.schoolId ?? ""}`;

/**
 * Đường dẫn tới trang riêng của nút, rỗng nếu không có trang nào.
 * Nút Cán bộ và Thiết bị là danh sách của một trường nên dẫn tới tab của trang trường.
 */
export function nodeHref(n: TreeNode): string | null {
  switch (n.kind) {
    case "body":
      // Nhóm "chưa xác định" không phải cơ quan nên không có trang.
      return n.id == null ? null : `/departments-of-education/show/${n.id}`;
    case "school":
      return `/schools/show/${n.id}`;
    case "campus":
      return `/campuses/show/${n.id}`;
    case "building":
      return `/buildings/show/${n.id}`;
    case "room":
      return `/rooms/show/${n.id}`;
    case "staff":
      return `/schools/show/${n.schoolId}?tab=staff`;
    case "equipment":
      return `/schools/show/${n.schoolId}?tab=equipment`;
    default:
      return null;
  }
}

/** Màu mặc định của mỗi tầng. Nhánh cơ quan tự đặt lại theo loại cơ quan. */
const KIND_TONE: Record<NodeKind, Tone> = {
  root: "so",
  body: "gov",
  school: "school",
  campus: "plain",
  building: "plain",
  room: "plain",
  staff: "plain",
  equipment: "plain",
};

/** Một dòng cây chia theo tỉ lệ: tên hai phần, dải số liệu ba phần, để các số thẳng hàng giữa mọi dòng. */
const NAME_BOX = "min-w-0 flex-[2] truncate";
const STAT_CELL = "min-w-0 flex-1 text-right tabular-nums";

/** Bề ngang phần đứng trước ô tên (nút mở, biểu tượng, khoảng cách). Hàng tiêu đề lùi đúng bằng số này để thẳng cột. */
export const TREE_NAME_OFFSET = 62;

const ICONS: Record<NodeKind, typeof School> = {
  root: Landmark,
  body: Landmark,
  school: School,
  campus: Building2,
  building: Hotel,
  room: DoorOpen,
  staff: IdCard,
  equipment: PackageSearch,
};

function Row({
  node,
  depth,
  selected,
  onSelect,
  expandable,
  open,
  onToggle,
  loading,
  badge,
}: {
  node: TreeNode;
  depth: number;
  selected: boolean;
  onSelect: (n: TreeNode) => void;
  expandable: boolean;
  open: boolean;
  onToggle: () => void;
  loading?: boolean;
  badge?: ReactNode;
}) {
  const Icon = ICONS[node.kind];
  const tone = TONES[node.tone ?? KIND_TONE[node.kind]];
  const href = nodeHref(node);
  return (
    <div
      role="treeitem"
      aria-selected={selected}
      aria-expanded={expandable ? open : undefined}
      // Nút cây (vai treeitem) phải nhận được tiêu điểm. Dùng -1 để không thêm điểm dừng khi bấm Tab.
      tabIndex={-1}
      onKeyDown={(e) => {
        if (e.target !== e.currentTarget || (e.key !== "Enter" && e.key !== " ")) return;
        e.preventDefault();
        if (expandable) onToggle();
        else onSelect(node);
      }}
      className={cn(
        "group flex h-8 cursor-pointer items-center gap-1 rounded-md pr-2 text-sm outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50",
        selected ? "bg-primary/10 text-primary font-medium" : "hover:bg-muted",
      )}
      style={{ paddingLeft: 4 + depth * 14 }}
      /* Bấm dòng thì mở, thu nhánh. Bấm tên mới sang trang riêng. */
      onClick={() => (expandable ? onToggle() : onSelect(node))}
    >
      <button
        type="button"
        aria-label={open ? "Thu gọn" : "Mở rộng"}
        className={cn("text-muted-foreground flex size-5 shrink-0 items-center justify-center rounded", !expandable && "invisible")}
        onClick={(e) => {
          e.stopPropagation();
          onToggle();
        }}
      >
        {loading ? (
          <Loader2 className="size-3.5 animate-spin" />
        ) : (
          <ChevronRight className={cn("size-3.5 transition-transform", open && "rotate-90")} />
        )}
      </button>
      <Icon className={cn("size-4 shrink-0", tone.icon)} />
      {href ? (
        <Link
          to={href}
          className={cn(NAME_BOX, "hover:underline")}
          onClick={(e) => {
            e.stopPropagation();
            onSelect(node);
          }}
        >
          {node.label}
        </Link>
      ) : (
        <span className={NAME_BOX}>{node.label}</span>
      )}
      {badge}
    </div>
  );
}

type Props = {
  selectedKey: string | null;
  onSelect: (n: TreeNode) => void;
};

/** Số con nạp mỗi lần khi mở một nhánh, cuộn tới cuối nhánh thì nạp tiếp. */
const CHILD_PAGE = 30;

/**
 * Nút chỉ gọi API lấy con khi được mở, mỗi lần {@link CHILD_PAGE} dòng, cuộn tới cuối nhánh thì tải tiếp.
 * Phạm vi dòng của API quyết định ai thấy gì.
 */
function LazyNode({
  node,
  depth,
  childResource,
  childFilterField,
  childKind,
  selectedKey,
  onSelect,
  renderChild,
  extraChildren,
  badge,
  childFilterValue,
  childSort = "sortOrder",
}: Props & {
  node: TreeNode;
  depth: number;
  childResource: string;
  childFilterField: string;
  /**
   * Giá trị lọc, mặc định là id của nút. Nhóm "chưa xác định" truyền `"null"`, `SchoolSpecifications` ở backend
   * hiểu là `IS NULL`.
   */
  childFilterValue?: unknown;
  childKind: NodeKind;
  renderChild?: (child: TreeNode, depth: number) => ReactNode;
  extraChildren?: (depth: number) => ReactNode;
  badge?: ReactNode;
  /** Trường để sắp con. Danh mục dùng `sortOrder`, trường học dùng `name`. */
  childSort?: string;
}) {
  const [open, setOpen] = useState(false);
  const mayRead = useCan({ resource: childResource, action: "list" }).data?.can ?? false;
  const { result, query } = useInfiniteList<any>({
    resource: childResource,
    filters: [{ field: childFilterField, operator: "eq", value: childFilterValue ?? node.id }],
    sorters: [{ field: childSort, order: "asc" }],
    pagination: { pageSize: CHILD_PAGE },
    queryOptions: { enabled: open && mayRead },
  });
  const pages = result.data?.pages ?? [];
  const total = pages[0]?.total;
  const hasMore = result.hasNextPage ?? false;
  const loadMoreRef = useInfiniteScroll({
    hasMore,
    isFetching: query.isFetchingNextPage,
    onLoadMore: () => void query.fetchNextPage(),
  });
  const children: TreeNode[] = pages.flatMap((p) => p.data ?? []).map((r: any) => ({
    kind: childKind,
    id: r.id,
    label: r.name,
    schoolId: node.schoolId,
    record: r,
  }));

  return (
    <div role="group">
      <Row
        node={node}
        depth={depth}
        selected={selectedKey === nodeKey(node)}
        onSelect={onSelect}
        expandable
        open={open}
        onToggle={() => setOpen((o) => !o)}
        loading={open && query.isLoading && mayRead}
        badge={badge}
      />
      {open ? (
        <>
          {children.map((c) =>
            renderChild ? (
              <div key={nodeKey(c)}>{renderChild(c, depth + 1)}</div>
            ) : (
              <Leaf key={nodeKey(c)} node={c} depth={depth + 1} selectedKey={selectedKey} onSelect={onSelect} />
            ),
          )}
          {hasMore ? (
            <div
              ref={loadMoreRef}
              className="text-muted-foreground flex h-8 items-center gap-2 text-xs"
              style={{ paddingLeft: 4 + (depth + 1) * 14 + 26 }}
            >
              {query.isFetchingNextPage ? <Loader2 className="size-3.5 animate-spin" /> : null}
              {query.isFetchingNextPage ? "Đang tải thêm…" : "Cuộn để tải thêm"}
              {total != null ? <span className="tabular-nums">· đã hiện {children.length}/{total}</span> : null}
            </div>
          ) : null}
          {extraChildren?.(depth + 1)}
        </>
      ) : null}
    </div>
  );
}

function Leaf({ node, depth, selectedKey, onSelect, badge }: Props & { node: TreeNode; depth: number; badge?: ReactNode }) {
  return (
    <Row
      node={node}
      depth={depth}
      selected={selectedKey === nodeKey(node)}
      onSelect={onSelect}
      expandable={false}
      open={false}
      onToggle={() => {}}
      badge={badge}
    />
  );
}

/** Một ô của dải số liệu ở cuối dòng cây. */
function StatCell({ value, label, tone, empty = "Chưa khai" }: { value?: number; label: string; tone?: string; empty?: string | null }) {
  // Chưa có số liệu thì để trống. Bằng 0 thì ghi chữ `empty`. `empty = null` nghĩa là số 0 là số thật.
  if (value == null) return <span className={STAT_CELL} aria-hidden />;
  if (value === 0 && empty) return <span className={cn(STAT_CELL, "text-muted-foreground text-xs font-normal italic")}>{empty}</span>;
  return (
    <span className={cn(STAT_CELL, "text-primary font-semibold", value ? tone : undefined)} title={label}>
      {count.format(value)}
    </span>
  );
}

/** Hàng tiêu đề của dải số liệu. `schoolCount = false` khi các dòng là trường, cột đầu là số lớp. */
export function TreeStatsHeader({ schoolCount = true }: { schoolCount?: boolean }) {
  return (
    <div className="text-sm font-bold tracking-wide uppercase text-muted-foreground flex flex-[3] items-center gap-4 pr-2">
      {/* Cột đầu: số trường ở dòng cơ quan, số lớp ở dòng trường. */}
      <span className={STAT_CELL}>{schoolCount ? "Trường" : "Lớp"}</span>
      <span className={STAT_CELL}>Cán bộ</span>
      <span className={STAT_CELL}>Phòng</span>
      <span className={STAT_CELL}>Thiết bị</span>
    </div>
  );
}

export function TreeStats({
  schools,
  staff,
  rooms,
  equipment,
}: {
  /** Số trường (dòng cơ quan) hoặc số lớp (dòng trường). */
  schools?: number;
  staff?: number;
  rooms?: number;
  equipment?: number;
}) {
  return (
    <span className="text-foreground hidden flex-[3] items-center gap-4 text-sm font-medium sm:flex">
      <StatCell value={schools} label="Trường" />
      <StatCell value={staff} label="Cán bộ" />
      <StatCell value={rooms} label="Phòng" />
      <StatCell value={equipment} label="Thiết bị" />
    </span>
  );
}

function CountBadge({ value, tone = "plain" }: { value?: number; tone?: Tone }) {
  if (value == null) return null;
  return (
    <span className={cn("rounded px-1.5 py-0.5 text-xs tabular-nums", TONES[tone].badge)}>
      {value}
    </span>
  );
}

/**
 * Nhánh của một cơ quan quản lý. Danh sách trường chỉ tải khi mở nhánh, lọc `schools` theo
 * `departmentOfEducation.id`.
 */
export function ManagingBodyBranch({
  body,
  depth,
  selectedKey,
  onSelect,
}: Props & {
  body: {
    id: number | null;
    name: string;
    type: string;
    schools: number;
    staff?: number;
    rooms?: number;
    equipment?: number;
  };
  depth: number;
}) {
  const tone: Tone =
    body.type === "SO" ? "so" : body.type === "UNASSIGNED" ? "warn" : "gov";
  const node: TreeNode = {
    kind: "body",
    id: body.id,
    label: body.name,
    schoolId: null,
    record: body,
    tone,
  };
  return (
    <LazyNode
      node={node}
      depth={depth}
      childResource="schools"
      childFilterField="departmentOfEducation.id"
      // Nhóm chưa xác định không có id, API hiểu "null" là IS NULL.
      childFilterValue={body.id ?? "null"}
      childKind="school"
      childSort="name"
      selectedKey={selectedKey}
      onSelect={onSelect}
      badge={
        <TreeStats
          schools={body.schools}
          staff={body.staff}
          rooms={body.rooms}
          equipment={body.equipment}
        />
      }
      renderChild={(school, d) => (
        <SchoolBranch
          school={school.record}
          depth={d}
          selectedKey={selectedKey}
          onSelect={onSelect}
        />
      )}
    />
  );
}

/** Cây của một trường: cơ sở, khối nhà, phòng, và hai nút Cán bộ, Thiết bị. */
export function SchoolBranch({
  school,
  stats,
  depth,
  selectedKey,
  onSelect,
}: Props & { school: any; stats?: any; depth: number }) {
  const node: TreeNode = { kind: "school", id: school.id, label: school.name, schoolId: school.id, record: school };
  return (
    <LazyNode
      node={node}
      depth={depth}
      childResource="campuses"
      childFilterField="school.id"
      childKind="campus"
      selectedKey={selectedKey}
      onSelect={onSelect}
      /* Cùng các cột với dòng cơ quan để số thẳng hàng. */
      badge={
        <TreeStats
          schools={stats?.classes}
          staff={stats?.staff}
          rooms={stats?.rooms}
          equipment={stats?.equipment}
        />
      }
      renderChild={(campus, d) => (
        <LazyNode
          node={campus}
          depth={d}
          childResource="buildings"
          childFilterField="campus.id"
          childKind="building"
          selectedKey={selectedKey}
          onSelect={onSelect}
          renderChild={(building, d2) => (
            <LazyNode
              node={building}
              depth={d2}
              childResource="rooms"
              childFilterField="building.id"
              childKind="room"
              selectedKey={selectedKey}
              onSelect={onSelect}
            />
          )}
        />
      )}
      extraChildren={(d) => (
        <>
          <Leaf
            node={{ kind: "staff", id: null, label: "Cán bộ, giáo viên", schoolId: school.id, record: school }}
            depth={d}
            selectedKey={selectedKey}
            onSelect={onSelect}
            badge={<CountBadge value={stats?.staff} />}
          />
          <Leaf
            node={{ kind: "equipment", id: null, label: "Thiết bị", schoolId: school.id, record: school }}
            depth={d}
            selectedKey={selectedKey}
            onSelect={onSelect}
            badge={<CountBadge value={stats?.equipment} />}
          />
        </>
      )}
    />
  );
}
