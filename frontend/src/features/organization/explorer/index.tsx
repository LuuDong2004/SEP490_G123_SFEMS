import { useCan, useCustom } from "@refinedev/core";
import { ChevronRight, Search } from "lucide-react";
import { useInfiniteQuery } from "@tanstack/react-query";
import { useEffect, useMemo, useRef, useState } from "react";

import { Button } from "@/shared/ui/button";
import { FillBox } from "@/shared/components/layout/fill-box";
import { Card } from "@/shared/ui/card";
import { Input } from "@/shared/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/shared/ui/select";
import { Skeleton } from "@/shared/ui/skeleton";
import { DataTablePagination } from "@/shared/components/data-table/data-table-pagination";
import { customResult } from "@/shared/hooks/use-custom-result";
import { usePersistentState } from "@/shared/hooks/use-persistent-state";
import { Spinner } from "@/shared/components/spinner";
import { useInfiniteScroll } from "@/shared/hooks/use-infinite-scroll";
import { API_URL } from "@/shared/api/constants";
import { kyInstance } from "@/shared/api/data";
import {
  BodyGrid,
  SchoolGrid,
  bodyTone,
  type BodyStats,
} from "@/features/organization/explorer/body-grid";
import {
  KpiRow,
  type SchoolStats,
} from "@/features/organization/explorer/panels";
import {
  ManagingBodyBranch,
  nodeKey,
  SchoolBranch,
  TREE_NAME_OFFSET,
  TreeStatsHeader,
  type TreeNode,
} from "@/features/organization/explorer/tree";
import { SchoolDialog } from "@/features/organization/schools/school-dialog";
import { SchoolViewSwitch } from "@/features/organization/schools/school-view-switch";
import { SchoolWorkspace } from "@/features/organization/explorer/school-workspace";

type Overview = {
  /** Chỉ một trang, không phải toàn bộ. */
  schools: SchoolStats[];
  /** Số gộp trên toàn phạm vi, không phải của trang. */
  totals: SchoolStats;
  /** Tổng số trường trong phạm vi. */
  total: number;
};

type SortKey = "name" | "schools" | "equipment" | "rooms" | "staff";
const SORTS: { value: SortKey; label: string }[] = [
  { value: "name", label: "Xếp theo tên" },
  { value: "schools", label: "Nhiều trường nhất" },
  { value: "equipment", label: "Nhiều thiết bị nhất" },
  { value: "rooms", label: "Nhiều phòng nhất" },
  { value: "staff", label: "Nhiều cán bộ nhất" },
];

/** Số trường tải mỗi lần khi đang tìm. */
const PAGE = 50;

type View = "tree" | "grid";

/**
 * Màn "Tổng quan trường học": đi từ cơ quan quản lý xuống trường, cơ sở, khối nhà, phòng.
 * Có hai dạng: cây (xem quan hệ trên dưới) và khối (mỗi cơ quan một thẻ, bấm thẻ thì mở các trường trong lưới).
 * Phạm vi theo phân quyền dòng. Tài khoản chỉ thấy một trường thì mở thẳng trường đó.
 */
export function SchoolExplorer() {
  // Dạng xem lưu lâu dài (mặc định khối). Vị trí đang xem, trang, ô tìm lưu theo phiên của tab.
  const [view, setView] = usePersistentState<View>("explorer.view", "grid", "local");
  const [filter, setFilter] = usePersistentState("explorer.filter", "");
  const [dialog, setDialog] = useState(false);
  const [selectedKey, setSelectedKey] = usePersistentState<string | null>("explorer.selected", null);
  /** Cơ quan đang mở trong lưới, rỗng là đang ở tầng cơ quan. */
  const [pickedBody, setOpenBodyRaw] = usePersistentState<BodyStats | null>("explorer.openBody", null);

  const mayCreateSchool = useCan({ resource: "schools", action: "create" }).data?.can ?? false;
  const mayListSchools = useCan({ resource: "schools", action: "list" }).data?.can ?? false;

  // Chờ ngừng gõ rồi mới gọi API.
  const [search, setSearch] = useState(() => filter.trim());
  useEffect(() => {
    const id = setTimeout(() => setSearch(filter.trim()), 300);
    return () => clearTimeout(id);
  }, [filter]);

  // Sắp theo tên hoặc theo một con số, nhiều nhất trước. Cơ quan sắp ở trình duyệt, trường sắp ở backend vì tải theo
  // trang.
  const [savedSort, setSort] = usePersistentState<SortKey>("explorer.sort", "name", "local");
  // Cách sắp đã lưu mà không còn dùng thì về sắp theo tên.
  const sort: SortKey = SORTS.some((s) => s.value === savedSort) ? savedSort : "name";

  // Đo chiều cao thanh công cụ để tiêu đề cột dính ngay dưới nó khi cuộn.
  const toolbar = useRef<HTMLDivElement>(null);
  const [toolbarHeight, setToolbarHeight] = useState(57);
  useEffect(() => {
    const el = toolbar.current;
    if (!el) return;
    const observer = new ResizeObserver(() => setToolbarHeight(el.offsetHeight));
    observer.observe(el);
    return () => observer.disconnect();
  }, []);

  // Chỉ gồm cơ quan có trường trong phạm vi người gọi.
  const { result: bodyResult, query: bodyQuery } = useCustom<BodyStats[]>({
    url: `${API_URL}/school_overview/bodies`,
    method: "get",
  });
  const bodies = useMemo<BodyStats[]>(
    () => (Array.isArray(bodyResult?.data) ? (bodyResult.data as BodyStats[]) : []),
    [bodyResult]
  );
  const sortedBodies = useMemo(() => {
    if (sort === "name") return bodies;
    const key = { schools: "schools", equipment: "equipment", rooms: "rooms", staff: "staff" }[sort] as keyof BodyStats;
    return [...bodies].sort((a, b) => Number(b[key] ?? 0) - Number(a[key] ?? 0));
  }, [bodies, sort]);

  // Tài khoản chỉ thấy một cơ quan thì mở thẳng danh sách trường của cơ quan đó.
  const onlyBody = bodies.length === 1 && bodies[0].id != null ? bodies[0] : null;
  const openBody = onlyBody ?? pickedBody;

  // Phân trang ở trình duyệt vì danh sách cơ quan về đủ trong một lần gọi.
  const [bodyPage, setBodyPage] = usePersistentState("explorer.bodyPage", 1);
  const [bodySize, setBodySize] = usePersistentState("explorer.bodySize", 20);
  const bodyPageCount = Math.max(1, Math.ceil(bodies.length / bodySize));
  // Không đặt lại trang khi dữ liệu vừa về vì trang đã lưu đang được khôi phục. Chỉ lùi về trang cuối khi danh sách
  // ngắn đi.
  useEffect(() => {
    if (bodies.length && bodyPage > bodyPageCount) setBodyPage(bodyPageCount);
  }, [bodies.length, bodyPage, bodyPageCount, setBodyPage]);
  const visibleBodies = useMemo(
    () => sortedBodies.slice((bodyPage - 1) * bodySize, bodyPage * bodySize),
    [sortedBodies, bodyPage, bodySize]
  );

  // Tải theo trang và ghép lại, "Xem thêm" chỉ đọc trang kế.
  const listParams = { sort: sort === "schools" ? "name" : sort, ...(search ? { q: search } : {}) };
  const query = useInfiniteQuery({
    queryKey: ["school_overview", "pages", listParams],
    initialPageParam: 0,
    queryFn: ({ pageParam, signal }) =>
      kyInstance
        .get("school_overview", { searchParams: { ...listParams, _start: pageParam, _end: pageParam + PAGE }, signal })
        .json<Overview>(),
    getNextPageParam: (last, all) => {
      const loaded = all.reduce((n, p) => n + (p.schools?.length ?? 0), 0);
      return last.schools?.length && loaded < last.total ? loaded : undefined;
    },
  });
  const overview = useMemo<Overview | undefined>(() => {
    const first = query.data?.pages[0];
    return first ? { ...first, schools: query.data!.pages.flatMap((p) => p.schools ?? []) } : undefined;
  }, [query.data]);
  const schools = useMemo(() => overview?.schools ?? [], [overview]);
  const total = overview?.total ?? 0;
  const hasMore = query.hasNextPage;
  // Xét tổng số trường trong phạm vi, không xét số dòng của trang đang tải.
  const single = total === 1;

  // Trường của cơ quan đang mở phải gọi riêng và phân trang, vì danh sách kia chỉ là một trang của toàn ngành.
  const [drillPage, setDrillPage] = usePersistentState("explorer.drillPage", 1);
  const [drillSize, setDrillSize] = usePersistentState("explorer.drillSize", 20);
  // Về trang 1 ngay ở chỗ bấm, không trong effect, để không đặt lại trang khi khôi phục sau F5.
  const setOpenBody = (b: BodyStats | null) => {
    setOpenBodyRaw(b);
    setDrillPage(1);
  };

  // Đọc từ `school_overview` để có số liệu phòng, thiết bị của từng trường.
  const { result: drillResult, query: drillQuery } = useCustom<Overview>({
    url: `${API_URL}/school_overview`,
    method: "get",
    config: { query: { body: openBody?.id ?? "null", sort: sort === "schools" ? "name" : sort, _start: (drillPage - 1) * drillSize, _end: drillPage * drillSize } },
    queryOptions: { enabled: view === "grid" && openBody !== null && !search && !single && !onlyBody },
  });
  const drillOverview = customResult(drillResult?.data, "schools");
  const drillSchools = drillOverview?.schools ?? [];
  const drillTotal = drillOverview?.total ?? 0;

  const loadMoreRef = useInfiniteScroll({
    hasMore,
    isFetching: query.isFetching,
    onLoadMore: () => void query.fetchNextPage(),
  });

  // Chỉ để tô dòng vừa bấm, điều hướng do liên kết trên nhãn.
  const select = (n: TreeNode) => setSelectedKey(nodeKey(n));

  // Đang tìm, hoặc tài khoản chỉ có một cơ quan, thì hiện thẳng danh sách trường.
  const showingSchools = Boolean(search) || single || onlyBody != null;
  useEffect(() => {
    if (showingSchools) setOpenBody(null);
  }, [showingSchools]);

  const loading = query.isLoading || (view === "grid" && !showingSchools && bodyQuery.isLoading);

  // Tài khoản chỉ thấy một trường thì màn này là màn làm việc của trường đó.
  const own = single && !search ? schools[0] : null;
  if (own?.id) return <SchoolWorkspace stats={own} />;

  return (
    <div className="space-y-4">
      {/* Tiêu đề cho trình đọc màn hình vì màn không có ListViewHeader. */}
      <h1 className="sr-only">Trường học và cơ sở vật chất</h1>
      {/* Tên phạm vi, số trường và các chỉ số. */}
      {overview ? (
        <KpiRow
          s={overview.totals}
          schools={total}
          title={onlyBody ? onlyBody.name : "Sở Giáo dục và Đào tạo TP. Hồ Chí Minh"}
          // Chỉ đếm cơ quan đã xác định, bỏ dòng "chưa xác định".
          meta={onlyBody ? null : `${new Intl.NumberFormat("vi-VN", { useGrouping: false }).format(bodies.filter((b) => b.id != null).length)} cơ quan quản lý có trường`}
        />
      ) : null}

      <FillBox>
      <Card className="min-h-0 flex-1 gap-0 overflow-y-auto py-0">
        <div ref={toolbar} className="border-border bg-card sticky top-0 z-20 flex flex-wrap items-center gap-2 border-b p-3">
          <div className="relative w-full sm:w-96">
            <Search className="text-muted-foreground absolute top-1/2 left-2.5 size-4 -translate-y-1/2" />
            <Input
              value={filter}
              onChange={(e) => setFilter(e.target.value)}
              placeholder="Tìm trường..."
              className="h-8 pl-8"
            />
          </div>
          <Select value={sort} onValueChange={(v) => { setSort(v as SortKey); setBodyPage(1); setDrillPage(1); }}>
            <SelectTrigger className="h-8 w-52" aria-label="Sắp xếp"><SelectValue /></SelectTrigger>
            <SelectContent>
              {SORTS.filter((o) => o.value !== "schools" || !showingSchools).map((o) => (
                <SelectItem key={o.value} value={o.value}>{o.label}</SelectItem>
              ))}
            </SelectContent>
          </Select>
          <div className="flex items-center gap-2 sm:ms-auto">
            <SchoolViewSwitch current={view} showList={mayListSchools}
              onPick={(v) => { setView(v); setBodyPage(1); }} />
            {mayCreateSchool ? (
              <Button size="sm" onClick={() => setDialog(true)}>
                Thêm trường
              </Button>
            ) : null}
          </div>
        </div>

        {/* Đường dẫn của lưới, chỉ hiện khi đã mở một cơ quan. */}
        {view === "grid" && openBody && !onlyBody ? (
          <div className="border-border text-muted-foreground flex items-center gap-1 border-b px-3 py-2 text-sm">
            <button
              type="button"
              onClick={() => setOpenBody(null)}
              className="hover:text-foreground hover:underline"
            >
              Cơ quan quản lý
            </button>
            <ChevronRight className="size-3.5" />
            <span className={bodyTone(openBody.type)}>{openBody.name}</span>
            <span className="ms-2 text-xs">
              {new Intl.NumberFormat("vi-VN", { useGrouping: false }).format(openBody.schools)} trường
            </span>
          </div>
        ) : null}

        {loading ? (
          <div className="space-y-2 p-4">
            <Skeleton className="h-6 w-full" />
            <Skeleton className="h-6 w-4/5" />
            <Skeleton className="h-6 w-3/5" />
          </div>
        ) : view === "grid" ? (
          showingSchools ? (
            <SchoolGrid schools={schools} emptyText={emptyText(search)} />
          ) : openBody ? (
            drillQuery.isLoading ? (
              <div className="flex items-center justify-center gap-2 p-10 text-sm">
                <Spinner size="sm" />
                Đang tải...
              </div>
            ) : (
              <SchoolGrid schools={drillSchools} emptyText="Cơ quan này chưa có trường nào." />
            )
          ) : (
            <BodyGrid
              bodies={visibleBodies}
              onOpen={setOpenBody}
              emptyText={emptyText(search)}
            />
          )
        ) : (
          <>
            {/* Tiêu đề cột nằm ngoài khung cây. Đệm trái, phải cộng thêm phần đệm của khung cây để thẳng với các
                cột số bên dưới. */}
            {/* Có cả khi đang liệt kê thẳng trường. */}
            {!single ? (
              <div
                // Cần `shrink-0`, nếu không hàng tiêu đề bị co và che dòng đầu.
                className="border-border bg-table-head text-table-head-text [&_span]:text-table-head-text sticky z-10 hidden h-12 shrink-0 items-center gap-1 border-b sm:flex"
                style={{ top: toolbarHeight, paddingLeft: TREE_NAME_OFFSET + 8, paddingRight: 16 }}
              >
                {/* Đặt tuyệt đối để nằm sát mép trái mà không làm lệch bốn cột số. */}
                <span className="text-sm font-bold tracking-wide uppercase absolute left-3">
                  {showingSchools ? "Trường" : "Cơ quan quản lý"}
                </span>
                <span className="min-w-0 flex-[2]" />
                <TreeStatsHeader schoolCount={!showingSchools} />
              </div>
            ) : null}

            <div role="tree" className="p-2">
            {/* Không có dòng gốc vì Sở đã là một dòng cơ quan quản lý. */}
            {showingSchools
              ? schools.map((s) => (
                  <SchoolBranch
                    key={s.id}
                    school={s}
                    stats={s}
                    depth={single ? 0 : 1}
                    selectedKey={selectedKey}
                    onSelect={select}
                  />
                ))
              : visibleBodies.map((b) => (
                  <ManagingBodyBranch
                    key={b.code}
                    body={b}
                    depth={1}
                    selectedKey={selectedKey}
                    onSelect={select}
                  />
                ))}
            {showingSchools && schools.length === 0 ? (
              <p className="text-muted-foreground p-3 text-sm">{emptyText(search)}</p>
            ) : null}
          </div>
          </>
        )}

        {/* Phân trang cho cả tầng cơ quan và tầng trường. */}
        {!loading && !showingSchools && !openBody && bodies.length > 0 ? (
          <div className="border-border bg-card sticky bottom-0 z-20 mt-auto border-t px-3 py-2">
            <DataTablePagination
              currentPage={bodyPage}
              pageCount={bodyPageCount}
              setCurrentPage={setBodyPage}
              pageSize={bodySize}
              setPageSize={(n) => {
                setBodySize(n);
                setBodyPage(1);
              }}
              total={bodies.length}
            />
          </div>
        ) : null}

        {view === "grid" && openBody && !drillQuery.isLoading && drillTotal > 0 ? (
          <div className="border-border bg-card sticky bottom-0 z-20 mt-auto border-t px-3 py-2">
            <DataTablePagination
              currentPage={drillPage}
              pageCount={Math.max(1, Math.ceil(drillTotal / drillSize))}
              setCurrentPage={setDrillPage}
              pageSize={drillSize}
              setPageSize={(n) => {
                setDrillSize(n);
                setDrillPage(1);
              }}
              total={drillTotal}
            />
          </div>
        ) : null}

        {/* Phần tử này lọt vào khung nhìn thì tải trang sau. */}
        {showingSchools && hasMore ? (
          <div
            ref={loadMoreRef}
            className="text-muted-foreground border-border flex items-center justify-center gap-2 border-t p-3 text-center text-xs"
          >
            {query?.isFetching ? (
              <>
                <Spinner size="sm" />
                Đang tải...
              </>
            ) : (
              `${schools.length}/${total} trường, cuộn để tải thêm`
            )}
          </div>
        ) : null}
      </Card>
      </FillBox>

      <SchoolDialog open={dialog} onOpenChange={setDialog} onSaved={() => query.refetch()} />
    </div>
  );
}

function emptyText(search: string) {
  return search
    ? "Không có trường nào khớp."
    : "Tài khoản chưa được gán trường nào, hoặc chưa có trường.";
}
