/**
 * Danh sách `resources` truyền cho `<Refine>`. Đường dẫn phải khớp với cây route ở
 * `app/router/protected-routes.tsx`.
 */
import type { ResourceProps } from "@refinedev/core";
import {
  Activity,
  Archive,
  Bell,
  BellRing,
  BookOpen,
  Boxes,
  Building2,
  CalendarRange,
  ClipboardCheck,
  ClipboardList,
  Cog,
  FileBarChart,
  FileInput,
  FileSpreadsheet,
  Gauge,
  GraduationCap,
  Hash,
  KeyRound,
  Landmark,
  LayoutDashboard,
  LibraryBig,
  Megaphone,
  Network,
  Plug,
  School,
  School as SchoolIcon,
  Settings2,
  ShieldCheck,
  ShoppingCart,
  Stethoscope,
  University,
  Users,
  CalendarCheck,
  Wallet,
  Workflow,
  UserCog,
  MonitorCog,
  Mail,
} from "lucide-react";
import { CATALOGS as SHARED_CATALOGS } from "@/features/catalogs";
import { ENUM_CATALOGS } from "@/features/catalogs";
import { ORG_RESOURCES } from "@/features/organization";
import { withModules } from "@/app/resources/modules";
import { withHelp } from "@/app/resources/help";


/** Vị trí trong menu phía Sở của các resource sinh từ registry của feature. */
const MGMT_PLACEMENT: Record<string, Record<string, unknown>> = {
  equipment: { mgmtParent: "mgmt_equipment", mgmtLabel: "Thiết bị hiện có", mgmtOrder: 1 },
};

/** Mọi resource dùng bộ màn danh mục: danh mục dùng chung và dữ liệu trường. */
export const CATALOGS = [...SHARED_CATALOGS, ...ORG_RESOURCES];

/**
 * Khai báo resource. Tên resource vừa là đoạn đường dẫn API (`/api/{name}`) vừa là nửa đầu mã quyền (`{name}:read`),
 * đổi tên ở đây thì phải đổi cả API và quyền.
 * Các khoá `meta` riêng của dự án:
 *   - `group`: hiện thành tiêu đề nhóm ở thanh bên.
 *   - `module`: mở ra trang có thanh tab.
 *   - `mgmt`, `mgmtParent`: vị trí trong menu phía Sở.
 *   - `canDelete`: không nơi nào đọc, nút xoá do quyền `{name}:delete` quyết định.
 */
export const resources: ResourceProps[] = withHelp(withModules([
  // Trang chủ. Chỉ khai để có mục menu và tiêu đề, không có API hay quyền riêng.
  {
    name: "dashboard",
    list: "/dashboard",
    meta: {
      icon: <LayoutDashboard className="h-4 w-4" />,
      mgmt: 1,
      mgmtLabel: "Tổng hợp",
    },
  },
  // Menu phía Sở dựng từ `meta.mgmt` (thứ tự mục gốc) và `meta.mgmtParent` (mục con), xem `sidebar.tsx`.
  // Các nhóm này chỉ hiện ở phía Sở. `meta.audience: "management"` là ẩn khỏi phía trường.
  { name: "mgmt_schools", meta: { group: true, mgmt: 2, label: "Trường học", icon: <School className="h-4 w-4" /> } },
  { name: "mgmt_equipment", meta: { group: true, mgmt: 3, label: "Thiết bị", icon: <Boxes className="h-4 w-4" /> } },
  { name: "mgmt_procurement", meta: { group: true, mgmt: 4, label: "Mua sắm", icon: <ShoppingCart className="h-4 w-4" /> } },
  { name: "mgmt_inventory", meta: { group: true, mgmt: 5, label: "Kiểm kê", icon: <ClipboardList className="h-4 w-4" /> } },
  // Các báo cáo dùng chung một màn, quyền `reports:read`.
  {
    name: "reports",
    meta: {
      group: true,
      mgmt: 6,
      icon: <FileBarChart className="h-4 w-4" />,
    },
  },
  // Mỗi nhóm báo cáo là một dòng menu, các báo cáo trong nhóm là tab. Nhóm không còn báo cáo nào
  // sau khi lọc quyền thì không hiện.
  ...(
    [
      ["rpt_assets", "Thiết bị", <Boxes className="h-4 w-4" />],
      ["rpt_procurement", "Mua sắm & định mức", <ShoppingCart className="h-4 w-4" />],
      ["rpt_facilities", "Cơ sở vật chất", <School className="h-4 w-4" />],
    ] as const
  ).map(
    ([name, label, icon]): ResourceProps => ({
      name,
      meta: { label, icon, parent: "reports", module: true, tabsEverywhere: true },
    })
  ),
  // Giữ cùng thứ tự với `ReportService.DEFINITIONS` ở backend.
  {
    name: "report_equipment_by_school",
    list: "/reports/equipment-by-school",
    meta: { icon: <School className="h-4 w-4" />, parent: "rpt_assets" },
  },
  {
    name: "report_equipment_by_catalog",
    list: "/reports/equipment-by-catalog",
    meta: { icon: <Boxes className="h-4 w-4" />, parent: "rpt_assets" },
  },
  {
    name: "report_equipment_by_status",
    list: "/reports/equipment-by-status",
    meta: { icon: <Activity className="h-4 w-4" />, parent: "rpt_assets" },
  },
  {
    name: "report_equipment_by_condition",
    list: "/reports/equipment-by-condition",
    meta: { icon: <Stethoscope className="h-4 w-4" />, parent: "rpt_assets" },
  },
  {
    name: "report_equipment_ledger",
    list: "/reports/equipment-ledger",
    meta: { icon: <BookOpen className="h-4 w-4" />, parent: "rpt_assets" },
  },
  {
    name: "report_inventory",
    list: "/reports/inventory",
    meta: { icon: <ClipboardCheck className="h-4 w-4" />, parent: "rpt_assets" },
  },
  {
    name: "report_purchase",
    list: "/reports/purchase",
    meta: { icon: <ShoppingCart className="h-4 w-4" />, parent: "rpt_procurement" },
  },
  {
    name: "report_adequacy",
    list: "/reports/adequacy",
    meta: { icon: <Gauge className="h-4 w-4" />, parent: "rpt_procurement" },
  },
  {
    name: "report_facility_standard",
    list: "/reports/facility-standard",
    meta: { icon: <ShieldCheck className="h-4 w-4" />, parent: "rpt_facilities" },
  },
  // Bản số liệu đã lưu, mở từ màn báo cáo nên không có dòng menu.
  {
    name: "report_snapshots",
    list: "/report-snapshots",
    show: "/report-snapshots/show/:id",
    meta: { icon: <Archive className="h-4 w-4" />, hide: true },
  },

  // Nhóm không có route. `useMenu` giữ lại vì nhóm có mục con.
  {
    name: "organization",
    meta: {
      group: true,
      icon: <University className="h-4 w-4" />,
    },
  },
  // `withModules` chèn các phân hệ nghiệp vụ vào đây, xem `app/resources/modules.tsx`.
  { name: "__modules__" },
  {
    name: "purchase_proposals",
    list: "/purchase-proposals",
    create: "/purchase-proposals/create",
    edit: "/purchase-proposals/edit/:id",
    show: "/purchase-proposals/show/:id",
    meta: { icon: <ShoppingCart className="h-4 w-4" />, mgmtParent: "mgmt_procurement", mgmtLabel: "Đề xuất mua sắm của trường" },
  },
  {
    name: "procurement_plans",
    list: "/procurement-plans",
    create: "/procurement-plans/create",
    edit: "/procurement-plans/edit/:id",
    show: "/procurement-plans/show/:id",
    meta: { icon: <ClipboardCheck className="h-4 w-4" />, mgmtParent: "mgmt_procurement", mgmtLabel: "Kế hoạch mua sắm" },
  },
  {
    name: "equipment_intakes",
    list: "/equipment-intakes",
    create: "/equipment-intakes/create",
    edit: "/equipment-intakes/edit/:id",
    show: "/equipment-intakes/show/:id",
    meta: {
      canDelete: true,
      icon: <FileInput className="h-4 w-4" />,
    },
  },
  {
    name: "inventory_campaigns",
    list: "/inventory-campaigns",
    create: "/inventory-campaigns/create",
    edit: "/inventory-campaigns/edit/:id",
    show: "/inventory-campaigns/show/:id",
    // Đợt kiểm kê là việc của Sở. Trường thấy các đợt đang mở ở tab Kiểm kê (`CampaignStrip`).
    meta: { icon: <Megaphone className="h-4 w-4" />, audience: "management", mgmtParent: "mgmt_inventory", mgmtLabel: "Đợt kiểm kê" },
  },
  {
    name: "inventory_sessions",
    list: "/inventory-sessions",
    create: "/inventory-sessions/create",
    edit: "/inventory-sessions/edit/:id",
    show: "/inventory-sessions/show/:id",
    // Sở xem biên bản của các trường, đặt cạnh đợt kiểm kê.
    meta: { icon: <ClipboardList className="h-4 w-4" />, mgmtParent: "mgmt_inventory", mgmtLabel: "Biên bản của trường" },
  },
  // Màn gộp dữ liệu trường: cây Sở, trường, cơ sở, khối nhà, phòng, cán bộ, thiết bị. Các màn danh sách rời ẩn
  // khỏi menu.
  {
    name: "school_explorer",
    list: "/school-explorer",
    meta: {
      icon: <Network className="h-4 w-4" />,
      parent: "organization",
      mgmtParent: "mgmt_schools",
      mgmtLabel: "Tổng quan các trường",
    },
  },
  {
    name: "departments_of_education",
    list: "/departments-of-education",
    create: "/departments-of-education/create",
    edit: "/departments-of-education/edit/:id",
    show: "/departments-of-education/show/:id",
    meta: {
      hide: true,
      canDelete: true,
      icon: <Landmark className="h-4 w-4" />,
      parent: "organization",
      audience: "management",
      // Không lên thanh tab vì hệ thống chỉ có một Sở. Route giữ cho trang chi tiết và các liên kết.
    },
  },
  {
    name: "schools",
    list: "/schools",
    create: "/schools/create",
    edit: "/schools/edit/:id",
    show: "/schools/show/:id",
    meta: {
      hide: true,
      canDelete: true,
      icon: <SchoolIcon className="h-4 w-4" />,
      parent: "organization",
      // Không lên thanh tab vì màn Trường học đã có kiểu xem danh sách. Route giữ cho thêm, sửa, xem trường.
    },
  },

  // Danh mục dùng chung cho mọi trường, gồm ba cấp: nhóm lớn, nhóm con, danh mục.
  // Nhóm con không có route và sẽ ẩn khi không còn danh mục nào người dùng được xem.
  {
    name: "catalog",
    meta: {
      mgmt: 7,
      // Mỗi nhóm con mở danh mục đầu tiên, các danh mục trong nhóm là tab.
      label: "Danh mục chung",
      icon: <LibraryBig className="h-4 w-4" />,
    },
  },
  ...(
    [
      ["catalog_org", <Building2 className="h-4 w-4" />],
      ["catalog_academic", <CalendarRange className="h-4 w-4" />],
      ["catalog_equip", <Boxes className="h-4 w-4" />],
      ["catalog_finance", <Wallet className="h-4 w-4" />],
      ["catalog_system", <Cog className="h-4 w-4" />],
    ] as const
  ).map(
    ([name, icon]): ResourceProps => ({
      name,
      // `tabsEverywhere`: thanh tab hiện cả ở phía Sở, vì Sở khai danh mục.
      meta: { icon, parent: "catalog", module: true, tabsEverywhere: true },
    })
  ),
  {
    name: "education_levels",
    list: "/education-levels",
    create: "/education-levels/create",
    edit: "/education-levels/edit/:id",
    show: "/education-levels/show/:id",
    meta: {
      canDelete: true,
      icon: <GraduationCap className="h-4 w-4" />,
      parent: "catalog_org",
    },
  },
  // Phân công giáo viên theo năm học, nằm trong tab Nhân sự của trường. Đường dẫn riêng dùng cho liên kết.
  {
    name: "staff_assignments",
    list: "/staff-assignments",
    meta: { icon: <Users className="h-4 w-4" />, hide: true, label: "Phân công giáo viên" },
  },
  // Hồ sơ năm học, nằm ở tab "Năm học" của màn Trường học. Đường dẫn riêng giữ cho liên kết trong thông báo.
  {
    name: "school_year_profiles",
    list: "/school-year-profile",
    meta: { icon: <CalendarCheck className="h-4 w-4" />, hide: true, label: "Hồ sơ năm học" },
  },
  // Tổng hợp định mức và nhu cầu mua sắm, dùng quyền `purchase_proposals:read`.
  {
    name: "equipment_adequacy",
    list: "/equipment-adequacy",
    meta: { icon: <Gauge className="h-4 w-4" />, mgmtParent: "mgmt_procurement", mgmtLabel: "Tổng hợp đề xuất" },
  },
  // Thiết bị dạy học tối thiểu. Trường thấy chuẩn của mình, Sở thấy tổng hợp các trường và bấm vào một trường để
  // xem. Dùng quyền `purchase_proposals:read`.
  {
    name: "equipment_minimum",
    list: "/equipment-minimum",
    meta: {
      icon: <Gauge className="h-4 w-4" />,
      // Có `?school=` là đang xem chuẩn của một trường, khi đó ẩn thanh tab phân hệ.
      detailParam: "school",
      label: "Thiết bị tối thiểu",
      mgmtParent: "mgmt_equipment",
      mgmtLabel: "Đáp ứng tối thiểu",
      mgmtOrder: 2,
    },
  },
  // Sinh từ `CATALOGS`, cùng mảng mà cây route dùng, nên hai bên luôn khớp.
  ...CATALOGS.flatMap((c): ResourceProps[] => [
    {
      name: c.resource,
      list: c.path,
      create: `${c.path}/create`,
      edit: `${c.path}/edit/:id`,
      show: `${c.path}/show/:id`,
      meta: {
        canDelete: true,
        icon: <c.icon className="h-4 w-4" />,
        parent: c.group,
        hide: c.hidden,
        // Thứ tự tab nhóm Tài chính: nguồn hình thành, nguồn kinh phí, hình thức mua.
        tabOrder: c.resource === "origin_sources" ? 1 : c.resource === "acquisition_methods" ? 3 : undefined,
        countResource: c.countResource,
        countFilters: c.countFilters,
      },
    },
  ]),
  ...ENUM_CATALOGS.map(
    (c): ResourceProps => ({
      name: c.resource,
      list: c.path,
      meta: {
        icon: <c.icon className="h-4 w-4" />,
        parent: c.group,
        // Danh mục cố định, chỉ đọc. Phần lớn chỉ dùng trong ô chọn nên ẩn khỏi menu, có `visible` thì hiện thành
        // tab.
        fixed: true,
        hide: !c.visible,
        tabOrder: c.resource === "funding_sources" ? 2 : undefined,
      },
    })
  ),

  // Nhóm quản trị. `useMenu` không xét quyền nên `sidebar.tsx` tự lọc (`useAccessibleMenuItems`).
  {
    name: "administration",
    meta: {
      group: true,
      mgmt: 8,
      icon: <Settings2 className="h-4 w-4" />,
    },
  },
  // Nhập dữ liệu đầu vào của trường. Để một dòng menu riêng vì dùng thường xuyên.
  {
    name: "data_imports",
    list: "/data-imports",
    show: "/data-imports/:id",
    meta: { icon: <FileSpreadsheet className="h-4 w-4" />, parent: "administration" },
  },
  // Mỗi nhóm con là một dòng menu, các mục trong nhóm là tab (`module-tabs.tsx`).
  ...(
    [
      ["admin_accounts", "Tài khoản & phân quyền", <UserCog className="h-4 w-4" />],
      ["admin_config", "Cấu hình", <Cog className="h-4 w-4" />],
      ["admin_data", "Tích hợp", <Plug className="h-4 w-4" />],
      ["admin_monitor", "Giám sát hệ thống", <MonitorCog className="h-4 w-4" />],
    ] as const
  ).map(
    ([name, label, icon]): ResourceProps => ({
      name,
      meta: { label, icon, parent: "administration", module: true, tabsEverywhere: true },
    })
  ),
  // Tài khoản của trường do lãnh đạo trường quản lý (quyền `school_users:*`).
  {
    name: "school_users",
    list: "/school-users",
    meta: {
      icon: <Users className="h-4 w-4" />,
      parent: "admin_accounts",
    },
  },
  // Luồng phê duyệt của từng loại phiếu, chỉ quản trị viên cấu hình (quyền `approval_flows:*`).
  {
    name: "approval_flows",
    list: "/approval-flows",
    meta: {
      icon: <Workflow className="h-4 w-4" />,
      parent: "admin_config",
    },
  },
  {
    name: "school_code_rules",
    list: "/school-code-rules",
    meta: {
      icon: <Hash className="h-4 w-4" />,
      parent: "admin_config",
    },
  },
  {
    name: "users",
    list: "/users",
    create: "/users/create",
    edit: "/users/edit/:id",
    show: "/users/show/:id",
    meta: {
      canDelete: true,
      icon: <Users className="h-4 w-4" />,
      parent: "admin_accounts",
    },
  },
  {
    name: "roles",
    list: "/roles",
    create: "/roles/create",
    edit: "/roles/edit/:id",
    show: "/roles/show/:id",
    meta: {
      canDelete: true,
      icon: <ShieldCheck className="h-4 w-4" />,
      parent: "admin_accounts",
    },
  },
  // Danh mục quyền chỉ xem. Quyền mới được thêm bằng migration cùng với API kiểm tra nó.
  {
    name: "permissions",
    list: "/permissions",
    show: "/permissions/show/:id",
    meta: {
      canDelete: false,
      icon: <KeyRound className="h-4 w-4" />,
      parent: "admin_accounts",
    },
  },
  // Loại thông báo nào gửi trên hệ thống, qua email và gửi thư thử. Chỉ quản trị viên.
  {
    name: "notification_type_settings",
    list: "/notification-settings",
    meta: { icon: <BellRing className="h-4 w-4" />, parent: "admin_config" },
  },
  // Cấu hình máy chủ thư SMTP, chỉ quản trị viên.
  {
    name: "mail_config",
    list: "/mail-config",
    meta: { icon: <Mail className="h-4 w-4" />, parent: "admin_config" },
  },
  {
    name: "notifications",
    list: "/notifications",
    meta: {
      canDelete: true,
      mgmt: 9,
      icon: <Bell className="h-4 w-4" />,
    },
  },
], "__modules__").map((r) => (MGMT_PLACEMENT[r.name] ? { ...r, meta: { ...r.meta, ...MGMT_PLACEMENT[r.name] } } : r)));
