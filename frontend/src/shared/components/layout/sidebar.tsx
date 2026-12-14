"use client";

import { currentPortal } from "@/shared/api/portal";
import { menuAllows, portalAllows } from "@/domains/portal/types";
import React from "react";
import {
  useMenu,
  useLink,
  useRefineOptions,
  usePermissions,
  useResourceParams,
  useTranslate,
  type IResourceItem,
  type TreeMenuItem,
} from "@refinedev/core";
import {
  ChevronRight,
  ListIcon,
  PanelLeftIcon,
} from "lucide-react";
import { permissionFor } from "@/shared/lib/permissions";
import { usePerspective } from "@/shared/hooks/use-perspective";
import { AwaitingCountsContext, useAwaitingCounts, useAwaitingCountsContext } from "@/shared/hooks/use-awaiting-counts";

import {
  Sidebar as ShadcnSidebar,
  SidebarContent as ShadcnSidebarContent,
  SidebarFooter as ShadcnSidebarFooter,
  SidebarHeader as ShadcnSidebarHeader,
  SidebarRail as ShadcnSidebarRail,
  useSidebar as useShadcnSidebar,
} from "@/shared/ui/sidebar";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu";
import {
  Collapsible,
  CollapsibleContent,
  CollapsibleTrigger,
} from "@/shared/ui/collapsible";
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@/shared/ui/tooltip";
import { Button } from "@/shared/ui/button";
import { cn } from "@/shared/lib/utils";

/* Mọi dòng menu (liên kết, nhóm mở ra được, menu xổ) dùng chung `navRowClass`. */

/** Cỡ chữ theo cấp menu: gốc to và đậm nhất, cấp sâu hơn nhỏ dần. */
function depthClass(depth: number) {
  if (depth <= 0) return "text-[0.9375rem] font-semibold";
  if (depth === 1) return "text-sm font-medium";
  return "text-[0.8125rem] font-medium";
}

function navRowClass({
  isSelected,
  isCollapsed,
  depth = 0,
}: {
  isSelected?: boolean;
  isCollapsed?: boolean;
  depth?: number;
}) {
  return cn(
    "group/nav relative flex w-full items-center gap-3 rounded-xl",
    depthClass(depth),
    "transition-[color,background-color,box-shadow,scale] duration-200 active:scale-[0.98]",
    // Không vẽ viền focus, dòng đang focus được đổi nền.
    "focus-visible:outline-none focus-visible:bg-sidebar-accent/60",
    isCollapsed ? "h-10 justify-center px-0" : depth >= 2 ? "px-3 py-1.5" : "px-3 py-2",
    isSelected
      ? [
          // Dòng đang chọn có nền đặc, màu nhấn đặt ở biểu tượng vì trên nền sáng chữ màu nhấn khó đọc.
          "bg-sidebar-accent text-sidebar-accent-foreground nav-active font-semibold",
          "shadow-[inset_0_1px_0_rgb(255_255_255/.1),0_6px_16px_-6px_rgb(0_0_0/.35)]",
          "[&_svg]:text-sidebar-primary",
        ]
      : "text-sidebar-foreground/75 hover:bg-sidebar-accent/60 hover:text-sidebar-accent-foreground"
  );
}

function getDisplayName(item: TreeMenuItem) {
  return item.meta?.label ?? item.label ?? item.name;
}

function getIcon(item: TreeMenuItem) {
  return item.meta?.icon ?? item.icon ?? <ListIcon />;
}

/* `useMenu` không lọc theo quyền nên phải lọc ở đây, cùng mã quyền với access control provider. */

/**
 * Cây menu đã bỏ các mục tài khoản không mở được. Mục lá cần quyền `list`, nhóm giữ lại khi còn ít nhất một mục con.
 * Không có access control provider thì `permissions` là undefined và không lọc gì.
 */
export function useAccessibleMenuItems(items: TreeMenuItem[]): TreeMenuItem[] {
  const { data: permissions } = usePermissions<string[]>({});
  const portal = currentPortal();

  return React.useMemo(() => {
    if (!permissions) return items;

    const filter = (nodes: TreeMenuItem[]): TreeMenuItem[] =>
      nodes.flatMap((node) => {
        const children = filter((node.children ?? []) as TreeMenuItem[]);
        // Trang đi kèm (`meta.companion`, ví dụ Quy trình) không có mã quyền riêng nên luôn qua bộ lọc.
        // Nhóm chỉ còn toàn trang đi kèm thì ẩn cả nhóm.
        if (children.length > 0 && children.every((c) => c.meta?.companion)) return [];
        if (children.length > 0) {
          return [{ ...node, children }];
        }
        // Mục không còn con chỉ giữ lại khi tự nó là một màn và tài khoản được mở.
        if (!node.route) return [];

        const required = permissionFor(node.name, "list");
        // Màn không thuộc cổng của loại tài khoản này thì không lên menu.
        if (!menuAllows(portal, node.name, required)) return [];
        return !required || (permissions.includes(required) && portalAllows(portal, required)) ? [node] : [];
      });

    return filter(items);
  }, [items, permissions, portal]);
}

/*
 * Hai góc nhìn: trường dùng cây của Refine trừ các mục `meta.audience: "management"`, quản lý dùng cây riêng dựng từ
 * `meta.mgmt` và `meta.mgmtParent`. Cấu hình nằm ở `app/resources/index.tsx`.
 */

function withoutAudience(nodes: TreeMenuItem[], audience: string): TreeMenuItem[] {
  return nodes.flatMap((node) => {
    if (node.meta?.audience === audience) return [];
    const children = withoutAudience((node.children ?? []) as TreeMenuItem[], audience);
    if ((node.children ?? []).length > 0 && children.length === 0) return [];
    return [{ ...node, children }];
  });
}

/**
 * Cây của góc nhìn quản lý. Khoá mỗi dòng là tên resource, vì một resource có thể nằm ở hai chỗ khác nhau
 * trong hai cây.
 */
export function useManagementMenu(accessible: TreeMenuItem[]): TreeMenuItem[] {
  const { resources } = useResourceParams();
  const { data: permissions } = usePermissions<string[]>({});
  const t = useTranslate();

  return React.useMemo(() => {
    const allowed = (name: string) => {
      const code = permissionFor(name, "list");
      return !permissions || !code || permissions.includes(code);
    };
    const byName = new Map<string, TreeMenuItem>();
    const walk = (nodes: TreeMenuItem[]) =>
      nodes.forEach((n) => { byName.set(n.name, n); walk((n.children ?? []) as TreeMenuItem[]); });
    walk(accessible);
    const rekey = (n: TreeMenuItem): TreeMenuItem =>
      ({ ...n, key: n.name, children: ((n.children ?? []) as TreeMenuItem[]).map(rekey) });
    const label = (r: IResourceItem) =>
      (r.meta?.mgmtLabel as string) ?? (r.meta?.label as string) ?? t(`${r.name}.${r.name}`, r.name);
    const leaf = (r: IResourceItem): TreeMenuItem =>
      ({ ...r, key: r.name, route: r.list as string, label: label(r), meta: { ...r.meta, label: label(r) }, children: [] }) as TreeMenuItem;

    return resources
      .filter((r) => typeof r.meta?.mgmt === "number")
      .sort((a, b) => (a.meta!.mgmt as number) - (b.meta!.mgmt as number))
      .flatMap((r): TreeMenuItem[] => {
        const existing = byName.get(r.name);
        if (existing) {
          const node = rekey(existing);
          return [r.meta?.mgmtLabel ? { ...node, meta: { ...node.meta, label: r.meta.mgmtLabel } } : node];
        }
        if (r.meta?.group) {
          const children = resources
            .filter((c) => c.meta?.mgmtParent === r.name && c.list && allowed(c.name))
            // `meta.mgmtOrder` xếp lại thứ tự trong nhóm khi khác thứ tự khai báo resource.
            .sort((a, b) => ((a.meta?.mgmtOrder as number) ?? 1) - ((b.meta?.mgmtOrder as number) ?? 1))
            .map(leaf);
          // Nhóm của góc nhìn quản lý là một dòng menu (`meta.mgmtTabs`), các mục con là thanh tab ở
          // `module-tabs.tsx`.
          const group = leaf(r);
          return children.length ? [{ ...group, meta: { ...group.meta, mgmtTabs: true }, route: undefined, children }] : [];
        }
        return r.list && allowed(r.name) ? [leaf(r)] : [];
      });
  }, [accessible, resources, permissions, t]);
}

/** Thứ tự các mục gốc trên menu của góc nhìn trường và quản trị viên. */
const TOP_ORDER: Record<string, number> = {
  dashboard: 0,
  organization: 1,
  equipment_mgmt: 2,
  mod_procurement: 6,
  mod_inventory: 7,
  reports: 8,
  catalog: 9,
  administration: 10,
  notifications: 11,
};
function sortTopLevel(items: TreeMenuItem[]): TreeMenuItem[] {
  // Mục không có trong bảng đứng sau các nhóm nghiệp vụ, giữ thứ tự tương đối.
  return items
    .map((it, i) => ({ it, i }))
    .sort((a, b) => (TOP_ORDER[a.it.name] ?? 7.5) - (TOP_ORDER[b.it.name] ?? 7.5) || a.i - b.i)
    .map((x) => x.it);
}

/** Cây menu tài khoản này đang thấy, đã lọc theo quyền. Thanh bên và ô tìm kiếm ở đầu trang dùng chung. */
export function useVisibleMenuItems(): TreeMenuItem[] {
  const { menuItems } = useMenu();
  const accessible = useAccessibleMenuItems(menuItems);
  const { perspective } = usePerspective();
  const schoolItems = React.useMemo(() => withoutAudience(accessible, "management"), [accessible]);
  const managementItems = useManagementMenu(accessible);
  // Quản trị viên (`full`) thấy cây đầy đủ.
  const items = perspective === "management" ? managementItems : perspective === "full" ? accessible : schoolItems;
  // Góc nhìn quản lý đã có thứ tự riêng (`mgmt`) nên không xếp lại.
  return perspective === "management" ? items : sortTopLevel(items);
}

export function Sidebar() {
  const { open, isMobile } = useShadcnSidebar();
  const { selectedKey: menuKey } = useMenu();
  const { perspective } = usePerspective();
  const { resource } = useResourceParams();
  const visibleItems = useVisibleMenuItems();
  const selectedKey = perspective === "management" ? resource?.name : menuKey;
  const isCollapsed = !open && !isMobile;
  const awaiting = useAwaitingCounts();

  return (
    <AwaitingCountsContext.Provider value={awaiting}>
    <ShadcnSidebar
      collapsible="icon"
      className="border-none"
      data-slot="app-sidebar"
    >
      <ShadcnSidebarRail />
      <SidebarBrand />

      <ShadcnSidebarContent
        className={cn(
          "scrollbar-fade gap-3 overflow-x-hidden border-r border-sidebar-border py-4",
          isCollapsed ? "px-2" : "px-3"
        )}
      >
        {visibleItems.map((item: TreeMenuItem) => (
          <SidebarItem
            key={item.key || item.name}
            item={item}
            selectedKey={selectedKey}
            isCollapsed={isCollapsed}
          />
        ))}
      </ShadcnSidebarContent>

      <SidebarVersion isCollapsed={isCollapsed} />
    </ShadcnSidebar>
    </AwaitingCountsContext.Provider>
  );
}

/** Tên của mục menu và mọi mục con, để cộng số việc chờ lên mục cha. */
function namesUnder(item: TreeMenuItem): string[] {
  return [item.name, ...((item.children ?? []) as TreeMenuItem[]).flatMap(namesUnder)];
}

/** Số phiếu chờ người đang đăng nhập duyệt nằm dưới mục menu này. */
function useAwaitingOf(item: TreeMenuItem): number {
  const counts = useAwaitingCountsContext();
  return [...new Set(namesUnder(item))].reduce((sum, name) => sum + (counts[name] ?? 0), 0);
}

/** Số phiếu chờ duyệt cạnh tên mục menu. Menu thu gọn thì nằm ở góc biểu tượng. */
function AwaitingBadge({ count, collapsed }: { count: number; collapsed?: boolean }) {
  if (!count) return null;
  const text = count > 99 ? "99+" : String(count);
  return collapsed ? (
    <span className="bg-warning text-warning-foreground ring-sidebar absolute top-1 right-1 flex h-4 min-w-4 items-center justify-center rounded-full px-1 text-[0.625rem] leading-none font-semibold tabular-nums ring-2">
      {text}
    </span>
  ) : (
    <span className="bg-warning text-warning-foreground flex h-5 min-w-5 shrink-0 items-center justify-center rounded-full px-1.5 text-[0.6875rem] leading-none font-semibold tabular-nums">
      {text}
      <span className="sr-only"> việc đang chờ bạn duyệt</span>
    </span>
  );
}

function SidebarBrand() {
  const { title } = useRefineOptions();
  const { open, isMobile, toggleSidebar } = useShadcnSidebar();
  const t = useTranslate();
  const isCollapsed = !open && !isMobile;

  return (
    <ShadcnSidebarHeader
      className={cn(
        "h-14 shrink-0 flex-row items-center gap-3 overflow-hidden",
        "border-b border-r border-sidebar-border p-0",
        isCollapsed ? "justify-center px-2" : "px-4"
      )}
    >
      {/* Khi thu gọn, bấm logo để mở lại thanh bên. */}
      <BrandMark
        icon={title.icon}
        isCollapsed={isCollapsed}
        onExpand={toggleSidebar}
      />

      {!isCollapsed && (
        <>
          {/* Tên đầy đủ quá dài nên hiện tên ngắn và đơn vị chủ quản, tên đầy đủ hiện khi rê chuột. */}
          <div className="flex min-w-0 flex-1 flex-col gap-0.5" title={typeof title.text === "string" ? title.text : undefined}>
            <span className="truncate text-base font-bold leading-tight tracking-tight text-sidebar-foreground">
              CSVC &amp; Thiết bị
            </span>
            <span className="truncate text-xs leading-tight font-medium text-sidebar-foreground/60">
              Sở GD&amp;ĐT TP.HCM
            </span>
          </div>

          <Button
            variant="ghost"
            size="icon"
            onClick={toggleSidebar}
            aria-label={t("layout.collapseSidebar", "Collapse sidebar")}
            className={cn(
              "size-8 shrink-0 rounded-lg text-sidebar-foreground/60",
              "hover:bg-sidebar-accent hover:text-sidebar-foreground"
            )}
          >
            <PanelLeftIcon className="size-4" />
          </Button>
        </>
      )}
    </ShadcnSidebarHeader>
  );
}

function BrandMark({
  icon,
  isCollapsed,
  onExpand,
}: {
  icon: React.ReactNode;
  isCollapsed: boolean;
  onExpand: () => void;
}) {
  const t = useTranslate();
  const mark = (
    <div
      className={cn(
        // Nền trắng để logo nổi trên thanh bên tối.
        "flex size-10 shrink-0 items-center justify-center rounded-full bg-white p-0.5",
        "shadow-[0_4px_14px_-4px_rgb(0_0_0/.45)] ring-2 ring-white/20",
        "[&_img]:size-full [&_img]:object-contain"
      )}
    >
      {icon}
    </div>
  );

  if (!isCollapsed) return mark;

  return (
    <Tooltip>
      <TooltipTrigger asChild>
        <button
          type="button"
          onClick={onExpand}
          aria-label={t("layout.expandSidebar", "Expand sidebar")}
          className="rounded-lg transition-opacity hover:opacity-85 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sidebar-ring"
        >
          {mark}
        </button>
      </TooltipTrigger>
      <TooltipContent side="right">{t("layout.expandSidebar", "Expand sidebar")}</TooltipContent>
    </Tooltip>
  );
}

type MenuItemProps = {
  item: TreeMenuItem;
  selectedKey?: string;
  isCollapsed: boolean;
  depth?: number;
};

function SidebarItem(props: MenuItemProps) {
  const { item, isCollapsed } = props;

  // Nhóm có trang chung (`meta.hub`, ví dụ Danh mục dùng chung) là một dòng mở trang đó.
  if (item.meta?.hub && !item.meta?.module) {
    const selected = containsKey(item, props.selectedKey);
    return (
      <SidebarLink
        {...props}
        item={{ ...item, route: item.meta.hub as string, key: (selected ? props.selectedKey : item.key) ?? item.name }}
      />
    );
  }

  // Nhóm của góc nhìn quản lý: một dòng mở mục đầu tiên, sáng khi đang ở bất kỳ mục nào của nhóm.
  if (item.meta?.mgmtTabs) {
    const first = ((item.children ?? []) as TreeMenuItem[]).find((c) => c.route);
    if (!first) return null;
    const selected = containsKey(item, props.selectedKey);
    return <SidebarLink {...props} item={{ ...item, route: first.route, key: (selected ? props.selectedKey : item.key) ?? item.name }} />;
  }

  // Phân hệ (`meta.module`) là một dòng mở tab chính, các chức năng con nằm ở thanh tab (`module-tabs.tsx`).
  if (item.meta?.module) {
    return <SidebarModule {...props} />;
  }

  // Nhóm chỉ còn một mục sau khi lọc quyền thì mở thẳng mục đó.
  const only = (item.children ?? []) as TreeMenuItem[];
  if (only.length === 1 && only[0].route && !(only[0].children ?? []).length) {
    const selected = containsKey(item, props.selectedKey);
    return (
      <SidebarLink
        {...props}
        item={{ ...item, route: only[0].route, key: (selected ? props.selectedKey : item.key) ?? item.name }}
      />
    );
  }

  // `meta.group: true` là tiêu đề nhóm, không phải màn.
  if (item.meta?.group) {
    return <SidebarGroup {...props} />;
  }

  if (item.children && item.children.length > 0) {
    // Thanh bên thu gọn không đủ chỗ xổ cây con nên dùng menu bật ra.
    return isCollapsed ? (
      <SidebarSubmenuFlyout {...props} />
    ) : (
      <SidebarSubmenu {...props} />
    );
  }

  return <SidebarLink {...props} />;
}

function SidebarGroup({ item, selectedKey, isCollapsed }: MenuItemProps) {
  const children = item.children ?? [];

  // Thu gọn thì nhóm là một biểu tượng, bấm mở menu con bên cạnh.
  if (isCollapsed) {
    return <SidebarSubmenuFlyout item={item} selectedKey={selectedKey} isCollapsed />;
  }

  /* Nhóm cấp một cũng thu gọn được. Chỉ mở sẵn nhóm chứa trang đang xem. */
  return (
    <Collapsible
      defaultOpen={containsKey(item, selectedKey)}
      className="group/section flex flex-col"
    >
      <CollapsibleTrigger className={navRowClass({ depth: 0 })}>
        <NavIcon item={item} />
        <span className="flex-1 truncate text-left leading-snug" title={getDisplayName(item)}>
          {getDisplayName(item)}
        </span>
        <ChevronRight
          className={cn(
            "size-4 shrink-0 transition-transform duration-200",
            "group-data-[state=open]/section:rotate-90"
          )}
        />
      </CollapsibleTrigger>
      <CollapsibleContent className="overflow-hidden data-[state=closed]:animate-collapsible-up data-[state=open]:animate-collapsible-down">
        <div className="ms-4 mt-0.5 flex flex-col gap-0.5 ps-2">
          {children.map((child) => (
            <SidebarItem
              key={child.key || child.name}
              item={child}
              selectedKey={selectedKey}
              isCollapsed={false}
              depth={1}
            />
          ))}
        </div>
      </CollapsibleContent>
    </Collapsible>
  );
}

/** Nhánh này có chứa trang đang xem không, xét mọi cấp vì menu danh mục có ba cấp. */
function containsKey(item: TreeMenuItem, key: string | undefined): boolean {
  if (!key) return false;
  return (item.children ?? []).some(
    (child) => child.key === key || containsKey(child, key)
  );
}

function SidebarSubmenu({ item, selectedKey, depth = 0 }: MenuItemProps) {
  const children = item.children ?? [];
  const hasSelectedChild = containsKey(item, selectedKey);

  return (
    <Collapsible defaultOpen={hasSelectedChild} className="group/collapsible">
      <CollapsibleTrigger className={navRowClass({ isCollapsed: false, depth })}>
        <NavIcon item={item} />
        <span className="flex-1 truncate text-left leading-snug" title={getDisplayName(item)}>
          {getDisplayName(item)}
        </span>
        <ChevronRight
          className={cn(
            "size-4 shrink-0 transition-transform duration-200",
            "group-data-[state=open]/collapsible:rotate-90"
          )}
        />
      </CollapsibleTrigger>

      <CollapsibleContent className="overflow-hidden data-[state=closed]:animate-collapsible-up data-[state=open]:animate-collapsible-down">
        <div className="ms-3 mt-0.5 flex flex-col gap-0.5 ps-2">
          {children.map((child) => (
            <SidebarItem
              key={child.key || child.name}
              item={child}
              selectedKey={selectedKey}
              isCollapsed={false}
              depth={depth + 1}
            />
          ))}
        </div>
      </CollapsibleContent>
    </Collapsible>
  );
}

function SidebarSubmenuFlyout({ item, selectedKey }: MenuItemProps) {
  const Link = useLink();
  const children = item.children ?? [];

  return (
    <DropdownMenu>
      <DropdownMenuTrigger className={navRowClass({ isCollapsed: true })}>
        <NavIcon item={item} />
        <span className="sr-only">{getDisplayName(item)}</span>
      </DropdownMenuTrigger>

      <DropdownMenuContent side="right" align="start" className="min-w-48">
        <DropdownMenuLabel>{getDisplayName(item)}</DropdownMenuLabel>
        <DropdownMenuSeparator />
        {children.map((child) => {
          const isSelected = child.key === selectedKey;

          return (
            <DropdownMenuItem key={child.key || child.name} asChild>
              <Link
                // Mục con là phân hệ hoặc nhóm không có route riêng thì mở tab chính của nó.
                to={child.route || moduleHome(child as TreeMenuItem)?.route || ""}
                className={cn(
                  "flex w-full items-center gap-2",
                  (isSelected || containsKey(child as TreeMenuItem, selectedKey)) && "bg-accent text-accent-foreground"
                )}
              >
                <span className="[&_svg]:size-4">{getIcon(child)}</span>
                <span className="truncate">{getDisplayName(child)}</span>
              </Link>
            </DropdownMenuItem>
          );
        })}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

/**
 * Tab mở ra khi bấm một phân hệ: `meta.home` nếu tài khoản mở được, không thì tab đầu tiên không phải Quy
 * trình.
 */
export function moduleHome(item: TreeMenuItem): TreeMenuItem | undefined {
  const children = (item.children ?? []) as TreeMenuItem[];
  return children.find((c) => c.name === item.meta?.home && c.route)
    ?? children.find((c) => !c.meta?.process && c.route)
    ?? children.find((c) => c.route);
}

function SidebarModule({ item, selectedKey, isCollapsed, depth = 0 }: MenuItemProps) {
  const home = moduleHome(item);
  if (!home) return null;
  // Sáng khi đang ở bất kỳ tab nào của phân hệ.
  const selected = containsKey(item, selectedKey);
  return (
    <SidebarLink
      item={{ ...item, route: home.route, key: (selected ? selectedKey : item.key) ?? item.name }}
      selectedKey={selectedKey}
      isCollapsed={isCollapsed}
      depth={depth}
    />
  );
}

function SidebarLink({ item, selectedKey, isCollapsed, depth = 0 }: MenuItemProps) {
  const Link = useLink();
  const { isMobile, setOpenMobile } = useShadcnSidebar();
  const isSelected = item.key === selectedKey;
  const label = getDisplayName(item);
  const badge = item.meta?.badge as React.ReactNode | undefined;
  const waiting = useAwaitingOf(item);

  const row = (
    <Link
      to={item.route || ""}
      aria-current={isSelected ? "page" : undefined}
      // Trên điện thoại, bấm một mục thì đóng thanh bên.
      onClick={() => isMobile && setOpenMobile(false)}
      className={cn(navRowClass({ isSelected, isCollapsed, depth }), isCollapsed && waiting > 0 && "relative")}
    >
      <NavIcon item={item} isSelected={isSelected} />
      {isCollapsed ? (
        <>
          <span className="sr-only">{label}{waiting ? ` (${waiting} việc chờ duyệt)` : ""}</span>
          <AwaitingBadge count={waiting} collapsed />
        </>
      ) : (
        <>
          {/* Tên dài bị cắt, rê chuột để xem đủ. */}
          <span className="flex-1 truncate leading-snug" title={label}>{label}</span>
          {badge != null && (
            <span
              className={cn(
                "flex h-5 min-w-5 items-center justify-center rounded-full px-1.5",
                "bg-sidebar-primary/15 text-[0.625rem] font-semibold text-sidebar-primary"
              )}
            >
              {badge}
            </span>
          )}
          <AwaitingBadge count={waiting} />
        </>
      )}
    </Link>
  );

  if (!isCollapsed) return row;

  return (
    <Tooltip>
      <TooltipTrigger asChild>{row}</TooltipTrigger>
      <TooltipContent side="right">{label}</TooltipContent>
    </Tooltip>
  );
}

function NavIcon({
  item,
  isSelected,
}: {
  item: TreeMenuItem;
  isSelected?: boolean;
}) {
  return (
    <span
      className={cn(
        "flex shrink-0 items-center justify-center [&_svg]:size-4",
        isSelected ? "text-sidebar-primary" : "text-current"
      )}
    >
      {getIcon(item)}
    </span>
  );
}

/* Chân thanh bên: phiên bản phần mềm. */

function SidebarVersion({ isCollapsed }: { isCollapsed: boolean }) {
  const short = [`Phiên bản ${__APP_VERSION__}`, __APP_COMMIT__].filter(Boolean).join(" · ");
  const full = `${short} · ${__APP_BUILT__}`;
  return (
    <ShadcnSidebarFooter className="border-r border-t border-sidebar-border px-3 py-2">
      <p
        className={cn("truncate text-[11px] tabular-nums text-sidebar-foreground/50", isCollapsed && "text-center")}
        title={full}
      >
        {isCollapsed ? `v${__APP_VERSION__}` : short}
      </p>
    </ShadcnSidebarFooter>
  );
}

Sidebar.displayName = "Sidebar";
