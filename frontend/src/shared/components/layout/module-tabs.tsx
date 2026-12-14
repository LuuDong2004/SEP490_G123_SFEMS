import { useMenu, useResourceParams } from "@refinedev/core";
import type { TreeMenuItem } from "@refinedev/core";
import { Check, ChevronDown, ChevronLeft, ChevronRight } from "lucide-react";
import { Fragment, useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router";

import { useAccessibleMenuItems, useManagementMenu } from "@/shared/components/layout/sidebar";
import { useLiquid } from "@/shared/hooks/use-liquid";
import { usePerspective } from "@/shared/hooks/use-perspective";
import { TAB_ACTIVE, TAB_HINT, TAB_IDLE, TAB_ITEM, TAB_STRIP } from "@/shared/lib/tab-style";
import { cn } from "@/shared/lib/utils";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuSeparator, DropdownMenuTrigger } from "@/shared/ui/dropdown-menu";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

/**
 * Một lựa chọn trong menu xổ của tab (`meta.tabMenu`), mở màn của tab với `?{param}={value}`.
 * `short` là chữ ghi kèm trên tab khi đang chọn, không có thì dùng `label`.
 */
export type TabMenuItem = { param: string; value: string; label: string; short?: string; separatorBefore?: boolean };

import { tabHint } from "./tab-hints";

/**
 * Thanh tab của phân hệ đang mở, nằm trên đầu vùng nội dung. Chỉ hiện các tab tài khoản mở được.
 * Phân hệ lấy theo `meta.parent` của resource hiện tại nên màn ẩn khỏi menu vẫn có thanh tab.
 */
export function ModuleTabs() {
  const { menuItems } = useMenu();
  const items = useAccessibleMenuItems(menuItems);
  const { resource, action } = useResourceParams();
  const { perspective } = usePerspective();
  const managementMenu = useManagementMenu(items);
  const [search] = useSearchParams();
  const parent = resource?.meta?.parent as string | undefined;
  if (!resource) return null;
  // Màn danh sách mở chi tiết bằng tham số địa chỉ (`meta.detailParam`, ví dụ `?school=`) thì cũng ẩn thanh tab.
  const detailParam = resource.meta?.detailParam as string | undefined;
  if (detailParam && search.get(detailParam)) return null;
  // Đang lập hoặc sửa thì ẩn thanh tab, tránh bấm nhầm sang màn khác làm mất dữ liệu đang nhập.
  if (action === "create" || action === "edit" || action === "clone") return null;
  // Màn chi tiết đã có nút quay lại và đường dẫn nên không hiện thanh tab.
  if (action === "show") return null;

  const find = (nodes: TreeMenuItem[]): TreeMenuItem | undefined => {
    for (const n of nodes) {
      if (n.meta?.module && (n.name === parent || (n.children ?? []).some((c) => c.name === resource.name))) return n;
      const deeper = find((n.children ?? []) as TreeMenuItem[]);
      if (deeper) return deeper;
    }
  };
  // Góc nhìn quản lý: mỗi nhóm trên menu là một dòng, các mục của nhóm là thanh tab ở đây.
  if (perspective === "management") {
    const group = managementMenu.find((g) => g.meta?.mgmtTabs && (g.children ?? []).some((c) => c.name === resource.name));
    // Dùng tên trên menu quản lý, không dùng `tabLabel` của phân hệ trường.
    const groupTabs = ((group?.children ?? []) as TreeMenuItem[])
      .filter((c) => c.route)
      .map((c) => ({ ...c, meta: { ...c.meta, tabLabel: undefined } }) as TreeMenuItem);
    if (group && groupTabs.length > 1) return <TabStrip label={String(group.meta?.label ?? group.name)} tabs={groupTabs} current={resource.name} management />;
  }

  const module = find(items);
  // Phân hệ chỉ dùng cho góc nhìn trường, trừ nhóm khai `tabsEverywhere` (danh mục dùng chung).
  if (!module || (perspective === "management" && !module.meta?.tabsEverywhere)) return null;

  // Tab có `meta.audience: "management"` không hiện với tài khoản của trường.
  const tabs = ([...(module.children ?? [])] as TreeMenuItem[])
    .filter((c) => c.route && !(perspective === "school" && c.meta?.audience === "management"))
    .sort((a, b) => ((a.meta?.tabOrder as number) ?? 99) - ((b.meta?.tabOrder as number) ?? 99));

  // Chỉ một tab thì không vẽ.
  if (tabs.length <= 1) return null;
  return <TabStrip label={String(module.meta?.label ?? module.name)} tabs={tabs} current={resource.name} management={perspective === "management"} />;
}

/**
 * Dải tab, cuộn ngang khi không đủ chỗ. Tab đang mở luôn được cuộn vào tầm nhìn, mép nào còn tab khuất thì
 * có nút mũi tên.
 */
function TabStrip({ label, tabs, current, management = false }: { label: string; tabs: TreeMenuItem[]; current: string; management?: boolean }) {
  // Nền của tab đang mở trượt sang tab mới (`useLiquid`). Dùng chung phần tử với khung cuộn.
  const [params] = useSearchParams();
  const [ref, indRef] = useLiquid<HTMLElement>(current, { memory: `tabs:${label}` });
  const [edge, setEdge] = useState({ left: false, right: false });
  const pinned = current.startsWith("report_");
  const [scrolled, setScrolled] = useState(false);
  useEffect(() => {
    if (!pinned) return;
    const onScroll = () => setScrolled(window.scrollY > 4);
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, [pinned]);

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    const measure = () => {
      // Mép phải tính theo tab cuối, không theo `scrollWidth`: viên màu trượt quá tab cuối một lúc làm
      // `scrollWidth` tăng, nút ">" sẽ hiện ra và không tự mất.
      const tabsInStrip = el.querySelectorAll<HTMLElement>("a, [data-tab]");
      const lastTab = tabsInStrip[tabsInStrip.length - 1];
      const end = lastTab ? lastTab.offsetLeft + lastTab.offsetWidth : el.scrollWidth;
      const left = el.scrollLeft > 4;
      const right = el.scrollLeft + el.clientWidth < end - 4;
      setEdge((e) => (e.left === left && e.right === right ? e : { left, right }));
    };
    measure();
    el.addEventListener("scroll", measure, { passive: true });
    // Đo lại khi viên màu dừng trượt, vì lúc trượt trình duyệt có thể đã cuộn dải tab.
    el.addEventListener("transitionend", measure);
    const observer = new ResizeObserver(measure);
    observer.observe(el);
    return () => {
      el.removeEventListener("scroll", measure);
      el.removeEventListener("transitionend", measure);
      observer.disconnect();
    };
  }, [ref, tabs.length, current]);

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    // Không dùng `scrollIntoView` vì nó cuộn cả các khung cha. Phải tính lại sau khi phông tải xong và khi dải tab
    // đổi bề rộng, vì bề rộng các tab lúc đầu chưa đúng.
    const reveal = () => {
      const tab = el.querySelector<HTMLElement>('[aria-current="page"]');
      if (!tab) return;
      const pad = 40; // chừa chỗ cho nút mũi tên ở mép
      const left = tab.offsetLeft - pad;
      const right = tab.offsetLeft + tab.offsetWidth + pad;
      if (left < el.scrollLeft) el.scrollLeft = Math.max(0, left);
      else if (right > el.scrollLeft + el.clientWidth) el.scrollLeft = right - el.clientWidth;
    };
    reveal();
    let alive = true;
    void document.fonts?.ready.then(() => alive && reveal());
    const observer = new ResizeObserver(reveal);
    observer.observe(el);
    return () => {
      alive = false;
      observer.disconnect();
    };
  }, [ref, current]);

  const scroll = (dir: -1 | 1) =>
    ref.current?.scrollBy({ left: dir * Math.max(ref.current.clientWidth * 0.6, 160), behavior: "smooth" });

  return (
    // Màn báo cáo dài thì ghim thanh tab dưới đầu trang. Chỉ có nền khi đang cuộn, để che nội dung trôi phía sau.
    <div className={cn(pinned && "sticky top-14 z-20 -mx-2 -my-2 px-2 py-2", pinned && scrolled && "bg-background/95 backdrop-blur-sm")} data-print="hide">
    <div className={cn(TAB_STRIP, "block")}>
      {edge.left ? (
        <button type="button" aria-label="Xem các tab phía trước" onClick={() => scroll(-1)}
          className="from-muted via-muted text-muted-foreground hover:text-foreground absolute inset-y-0 left-0 z-10 flex w-10 items-center justify-start rounded-l-full bg-gradient-to-r to-transparent ps-2.5">
          <ChevronLeft className="size-4" />
        </button>
      ) : null}
      {edge.right ? (
        <button type="button" aria-label="Xem các tab phía sau" onClick={() => scroll(1)}
          className="from-muted via-muted text-muted-foreground hover:text-foreground absolute inset-y-0 right-0 z-10 flex w-10 items-center justify-end rounded-r-full bg-gradient-to-l to-transparent pe-2.5">
          <ChevronRight className="size-4" />
        </button>
      ) : null}
      <nav
        ref={ref}
        aria-label={`Chức năng của phân hệ ${label}`}
        // Cần `overflow-y-hidden`, nếu không trình duyệt tự bật cuộn dọc khi tràn một điểm ảnh.
        className="relative flex gap-1 overflow-x-auto overflow-y-hidden rounded-full [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
      >
        {/* Nền của tab đang mở, một phần tử trượt giữa các tab. */}
        <span ref={indRef} aria-hidden
          className="pill-on pointer-events-none absolute rounded-full opacity-0" />
        {tabs.map((t) => {
          const active = t.name === current;
          const fullLabel = String(t.meta?.label ?? t.label ?? t.name);
          // Rê chuột hiện câu giải thích (`tab-hints.ts`), không có thì hiện tên đầy đủ của tab mang tên ngắn.
          const hint = tabHint(t.name, management) ?? (TAB_SHORT[t.name] ? fullLabel : undefined);
          // Tab có menu xổ (`meta.tabMenu`): mỗi lựa chọn là một liên kết với tham số riêng. Tab đang mở ghi kèm
          // lựa chọn hiện tại.
          const menu = t.meta?.tabMenu as TabMenuItem[] | undefined;
          if (menu?.length) {
            const picked = active ? menu.find((m) => params.get(m.param) === m.value) : undefined;
            return (
              <DropdownMenu key={t.name}>
                <DropdownMenuTrigger asChild>
                  <button type="button" data-tab aria-current={active ? "page" : undefined} title={hint}
                    className={cn(TAB_ITEM, active ? TAB_ACTIVE : TAB_IDLE)}>
                    {t.meta?.icon ? (
                      <span className={cn("shrink-0 transition-colors duration-300 [&_svg]:size-4", active ? "text-primary-foreground delay-75" : "text-muted-foreground")} aria-hidden>
                        {t.meta.icon as React.ReactNode}
                      </span>
                    ) : null}
                    {TAB_SHORT[t.name] ?? (t.meta?.tabLabel as string) ?? (t.meta?.label as string) ?? t.label}
                    <ChevronDown className="size-3.5 shrink-0 opacity-70" aria-hidden />
                  </button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="start" sideOffset={6} className="min-w-[14rem]"
                  // Không trả focus về tab khi đóng menu, tránh vòng focus quanh tab đang mở.
                  onCloseAutoFocus={(e) => e.preventDefault()}>
                  {menu.map((m) => (
                    <Fragment key={m.value}>
                      {m.separatorBefore ? <DropdownMenuSeparator /> : null}
                      <DropdownMenuItem asChild>
                        <Link to={`${t.route}?${m.param}=${encodeURIComponent(m.value)}`}>
                          {m.label}
                          {picked?.value === m.value ? <Check className="text-primary ms-auto size-4" aria-hidden /> : null}
                        </Link>
                      </DropdownMenuItem>
                    </Fragment>
                  ))}
                </DropdownMenuContent>
              </DropdownMenu>
            );
          }
          const link = (
            <Link
              key={t.name}
              to={t.route!}
              aria-current={active ? "page" : undefined}
              className={cn(
                // Chữ đổi màu trễ một chút để khớp lúc nền trượt tới.
                TAB_ITEM,
                active ? TAB_ACTIVE : TAB_IDLE
              )}
            >
              {t.meta?.icon ? (
                <span className={cn("shrink-0 transition-colors duration-300 [&_svg]:size-4", active ? "text-primary-foreground delay-75" : "text-muted-foreground")} aria-hidden>
                  {t.meta.icon as React.ReactNode}
                </span>
              ) : null}
              {TAB_SHORT[t.name] ?? (t.meta?.tabLabel as string) ?? (t.meta?.label as string) ?? t.label}
            </Link>
          );
          if (!hint) return link;
          return (
            <Tooltip key={t.name} delayDuration={300}>
              <TooltipTrigger asChild>{link}</TooltipTrigger>
              <TooltipContent side="bottom" sideOffset={4} tone="light"
                className={TAB_HINT}>
                {hint}
              </TooltipContent>
            </Tooltip>
          );
        })}
      </nav>
    </div>
    </div>
  );
}

/** Tên ngắn trên tab, tối đa ba chữ. Tiêu đề trang và menu vẫn dùng tên đầy đủ. */
const TAB_SHORT: Record<string, string> = {
  // Quản trị: cấu hình
  code_rules: "Quy tắc sinh mã",
  school_code_rules: "Mã của trường",
  approval_flows: "Luồng duyệt",
  // Quản trị: tài khoản, dữ liệu, giám sát
  row_level_policies: "Phạm vi dữ liệu",
  school_users: "Tài khoản trường",
  staff_accounts: "Tài khoản cán bộ",
  data_transfer: "Nhập / xuất",
  data_changes: "Lịch sử dữ liệu",
  // Thiết bị
  equipment: "Thiết bị",
  // Mua sắm
  equipment_adequacy: "Định mức",
  purchase_proposals: "Đề xuất",
  procurement_plans: "Kế hoạch",
  // Danh mục chung
  equipment_standards: "Danh mục tối thiểu",
  equipment_norms: "Định mức",
  acquisition_methods: "Hình thức mua",
  room_types: "Loại CSVC",
  facility_groups: "Khối CSVC",
  facility_standard_rules: "Chuẩn CSVC",
};
