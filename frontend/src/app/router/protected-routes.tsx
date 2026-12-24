import { Authenticated, CanAccess } from "@refinedev/core";
import { getIdentity, homePath } from "@/shared/api/session";
import { Suspense } from "react";
import { FullPageSpinner } from "@/shared/components/spinner";
import { WelcomeSplash } from "@/shared/components/layout/welcome-splash";
import { Navigate, Outlet, Route, Routes, useParams } from "react-router";
import { ProcessPage } from "@/shared/components/process/process-page";
import { PROCESS_BY_ROUTE } from "@/app/resources/modules";

import { WriteGuard } from "@/app/router/write-guard";
import { Dashboard } from "@/features/dashboard";
import { ReportSnapshotList, ReportSnapshotShow, Reports } from "@/features/reports";
import {
  EducationLevelList,
  EducationLevelCreate,
  EducationLevelEdit,
  EducationLevelShow,
} from "@/features/catalogs";
import { CATALOGS } from "@/app/resources";
import { ENUM_CATALOGS } from "@/features/catalogs";

import { EnumCatalogList } from "@/features/catalogs";
import {
  EquipmentAdequacy,
  EquipmentMinimum,
  StaffAssignmentsPage,
  SchoolYearProfilePage,
  SchoolExplorer,
  SchoolCodeRulesPage,
  SchoolUsersPage,
  ProcurementPlanList,
  ProcurementPlanCreate,
  ProcurementPlanEdit,
  ProcurementPlanShow,
  PurchaseProposalList,
  PurchaseProposalCreate,
  PurchaseProposalEdit,
  PurchaseProposalShow,
  InventoryCampaignList,
  InventoryCampaignCreate,
  InventoryCampaignEdit,
  InventoryCampaignShow,
  InventorySessionList,
  InventorySessionCreate,
  InventorySessionEdit,
  InventorySessionShow,
  MobilePreview,
} from "@/features/organization";
import {
  CatalogCreate,
  CatalogEdit,
  CatalogList,
  CatalogShow,
} from "@/shared/components/catalog/pages";
import {
  DepartmentOfEducationList,
  DepartmentOfEducationCreate,
  DepartmentOfEducationEdit,
  DepartmentOfEducationShow,
} from "@/features/organization";
import {
  SchoolList,
  SchoolCreate,
  SchoolEdit,
  SchoolShow,
} from "@/features/organization";
import {
  EquipmentIntakeList,
  EquipmentIntakeCreate,
  EquipmentIntakeEdit,
  EquipmentIntakeShow,
} from "@/features/organization";
import { NotificationList } from "@/features/notifications";
import { UserList, UserCreate, UserEdit, UserShow } from "@/features/administration";
import { RoleList, RoleCreate, RoleEdit, RoleShow } from "@/features/administration";
import { PermissionList, PermissionShow } from "@/features/administration";
import {
  DataImports,
  DataImportBatch,
  NotificationSettingsPage,
  ApprovalFlowsPage,
  MailConfigPage,
} from "@/features/administration";
import { AdminMfaSetup, Profile } from "@/features/identity";
import { ErrorComponent } from "@/shared/components/layout/error-component";
import { Forbidden } from "@/shared/components/layout/forbidden";
import { Layout } from "@/shared/components/layout/layout";


/**
 * Phần route cần đăng nhập, tách khỏi `routes.tsx` để màn đăng nhập không phải tải theo. `ready`:
 * `resources` đã tải xong chưa. Chưa xong mà vẽ khung thì menu trống và `useTable` không suy ra được resource.
 */
export default function ProtectedRoutes({ ready }: { ready: boolean }) {
  return (
    <Routes>
      {/* Khung xem thử trên điện thoại. Không bọc khung ứng dụng vì màn bên trong iframe tự vẽ. */}
      <Route path="/mobile-preview" element={<Suspense fallback={<FullPageSpinner label="Đang tải" />}><MobilePreview /></Suspense>} />
      <Route
        element={
          <Authenticated
            key="authenticated-routes"
            redirectOnFail="/login"
            // Mặc định Refine không vẽ gì trong lúc `check` đang chạy, nên phải tự hiện màn chờ.
            loading={<FullPageSpinner label="Đang kiểm tra đăng nhập" />}
          >
            {/* Lời chào đặt ngoài khung để che luôn lúc khung và trang chủ đang tải. */}
            <WelcomeSplash />
            {getIdentity()?.mfaSetupRequired ? (
              // Quản trị viên chưa bật xác thực qua email thì backend chặn mọi API khác, nên chỉ mở màn bật xác
              // thực.
              <Suspense fallback={<FullPageSpinner label="Đang tải" />}>
                <AdminMfaSetup />
              </Suspense>
            ) : ready ? (
              <Layout>
                {/* Màn hình là chunk tải khi mở tới, trong lúc chờ khung vẫn đứng yên. */}
                <Suspense fallback={<FullPageSpinner label="Đang tải" />}>
                  <WriteGuard>
                    <Outlet />
                  </WriteGuard>
                </Suspense>
              </Layout>
            ) : (
              <FullPageSpinner label="Đang tải" />
            )}
          </Authenticated>
        }
      >
        {/* Dùng `Navigate` vì trang chủ không phải màn danh sách của resource nào. */}
        <Route index element={<Navigate to={homePath()} replace />} />
        <Route path="/dashboard" element={<Dashboard />} />
        {/* Trang Quy trình của từng phân hệ, nội dung ở `app/resources/modules.tsx`. */}
        <Route path="/modules/:module" element={<ModuleProcess />} />
        <Route path="/catalogs" element={<Navigate to="/equipment-catalogs" replace />} />
        <Route path="/reports" element={<Navigate to="/reports/equipment-by-school" replace />} />
        <Route
          path="/report-snapshots"
          element={
            <CanAccess resource="reports" action="list" fallback={<Forbidden resource="reports" />}>
              <ReportSnapshotList />
            </CanAccess>
          }
        />
        <Route path="/report-snapshots/show/:id" element={<ReportSnapshotShow />} />
        <Route
          path="/reports/:name"
          element={
            <CanAccess resource="reports" action="list" fallback={<Forbidden resource="reports" />}>
              <Reports />
            </CanAccess>
          }
        />
        <Route path="/school-explorer" element={<SchoolExplorer />} />
        <Route
          path="/school-users"
          element={
            <CanAccess resource="school_users" action="list" fallback={<Forbidden resource="school_users" />}>
              <SchoolUsersPage />
            </CanAccess>
          }
        />
        <Route
          path="/approval-flows"
          element={
            <CanAccess resource="approval_flows" action="list" fallback={<Forbidden resource="approval_flows" />}>
              <ApprovalFlowsPage />
            </CanAccess>
          }
        />
        <Route
          path="/school-code-rules"
          element={
            <CanAccess resource="school_code_rules" action="list" fallback={<Forbidden resource="school_code_rules" />}>
              <SchoolCodeRulesPage />
            </CanAccess>
          }
        />

        {/* Danh mục dùng chung. Đường dẫn dùng gạch nối, còn tên resource dùng gạch dưới như mã quyền và API. */}
        <Route
          path="/education-levels"
          element={
            <CanAccess
              resource="education_levels"
              action="list"
              fallback={<Forbidden resource="education_levels" />}
            >
              <Outlet />
            </CanAccess>
          }
        >
          <Route index element={<EducationLevelList />} />
          <Route path="create" element={<EducationLevelCreate />} />
          <Route path="edit/:id" element={<EducationLevelEdit />} />
          <Route path="show/:id" element={<EducationLevelShow />} />
        </Route>
        {CATALOGS.map((c) => (
          <Route
            key={c.resource}
            path={c.path}
            element={
              <CanAccess
                resource={c.resource}
                action="list"
                fallback={<Forbidden resource={c.resource} />}
              >
                <Outlet />
              </CanAccess>
            }
          >
            <Route index element={<CatalogList config={c} />} />
            <Route path="create" element={<CatalogCreate config={c} />} />
            <Route path="edit/:id" element={<CatalogEdit config={c} />} />
            <Route path="show/:id" element={<CatalogShow config={c} />} />
          </Route>
        ))}

        {ENUM_CATALOGS.map((c) => (
          <Route key={c.resource} path={c.path} element={<EnumCatalogList config={c} />} />
        ))}

        <Route
          path="/departments-of-education"
          element={
            <CanAccess
              resource="departments_of_education"
              action="list"
              fallback={<Forbidden resource="departments_of_education" />}
            >
              <Outlet />
            </CanAccess>
          }
        >
          {/* Thêm và sửa là route con của danh sách, nên đóng hộp thoại thì bộ lọc và trang đang xem vẫn còn. */}
          <Route element={<DepartmentOfEducationList />}>
            <Route index element={null} />
            <Route path="create" element={<DepartmentOfEducationCreate />} />
            <Route path="edit/:id" element={<DepartmentOfEducationEdit />} />
          </Route>
          <Route path="show/:id" element={<DepartmentOfEducationShow />} />
        </Route>
        <Route
          path="/schools"
          element={
            <CanAccess
              resource="schools"
              action="list"
              fallback={<Forbidden resource="schools" />}
            >
              <Outlet />
            </CanAccess>
          }
        >
          {/* Thêm và sửa là hộp thoại mở trên danh sách. */}
          <Route element={<SchoolList />}>
            <Route index element={null} />
            <Route path="create" element={<SchoolCreate />} />
            <Route path="edit/:id" element={<SchoolEdit />} />
          </Route>
          <Route path="show/:id" element={<SchoolShow />} />
        </Route>

        {/* Nghiệp vụ thiết bị. */}
        <Route
          path="/equipment-intakes"
          element={
            <CanAccess
              resource="equipment_intakes"
              action="list"
              fallback={<Forbidden resource="equipment_intakes" />}
            >
              <Outlet />
            </CanAccess>
          }
        >
          <Route index element={<EquipmentIntakeList />} />
          <Route path="create" element={<EquipmentIntakeCreate />} />
          <Route path="edit/:id" element={<EquipmentIntakeEdit />} />
          <Route path="show/:id" element={<EquipmentIntakeShow />} />
        </Route>

        {/* Quản trị hệ thống. Menu đã ẩn các mục không có quyền, `<CanAccess>` dùng cho trường hợp gõ thẳng địa chỉ,
            để báo không có quyền thay vì hiện bảng trống. Backend vẫn kiểm tra quyền. */}
        <Route
          path="/users"
          element={
            <CanAccess
              resource="users"
              action="list"
              fallback={<Forbidden resource="users" />}
            >
              <Outlet />
            </CanAccess>
          }
        >
          {/* Thêm người dùng là hộp thoại mở trên danh sách. */}
          <Route element={<UserList />}>
            <Route index element={null} />
            <Route path="create" element={<UserCreate />} />
          </Route>
          <Route path="edit/:id" element={<UserEdit />} />
          <Route path="show/:id" element={<UserShow />} />
        </Route>
        <Route
          path="/roles"
          element={
            <CanAccess
              resource="roles"
              action="list"
              fallback={<Forbidden resource="roles" />}
            >
              <Outlet />
            </CanAccess>
          }
        >
          <Route index element={<RoleList />} />
          <Route path="create" element={<RoleCreate />} />
          <Route path="edit/:id" element={<RoleEdit />} />
          <Route path="show/:id" element={<RoleShow />} />
        </Route>
        <Route
          path="/inventory-sessions"
          element={
            <CanAccess resource="inventory_sessions" action="list" fallback={<Forbidden resource="inventory_sessions" />}>
              <Outlet />
            </CanAccess>
          }
        >
          <Route index element={<InventorySessionList />} />
          <Route path="create" element={<InventorySessionCreate />} />
          <Route path="edit/:id" element={<InventorySessionEdit />} />
          <Route path="show/:id" element={<InventorySessionShow />} />
        </Route>
        <Route
          path="/inventory-campaigns"
          element={
            <CanAccess resource="inventory_campaigns" action="list" fallback={<Forbidden resource="inventory_campaigns" />}>
              <Outlet />
            </CanAccess>
          }
        >
          {/* Thêm và sửa đợt là hộp thoại mở trên danh sách. */}
          <Route element={<InventoryCampaignList />}>
            <Route index element={null} />
            <Route path="create" element={<InventoryCampaignCreate />} />
            <Route path="edit/:id" element={<InventoryCampaignEdit />} />
          </Route>
          <Route path="show/:id" element={<InventoryCampaignShow />} />
        </Route>
        <Route
          path="/purchase-proposals"
          element={
            <CanAccess resource="purchase_proposals" action="list" fallback={<Forbidden resource="purchase_proposals" />}>
              <Outlet />
            </CanAccess>
          }
        >
          <Route index element={<PurchaseProposalList />} />
          <Route path="create" element={<PurchaseProposalCreate />} />
          <Route path="edit/:id" element={<PurchaseProposalEdit />} />
          <Route path="show/:id" element={<PurchaseProposalShow />} />
        </Route>
        <Route
          path="/procurement-plans"
          element={
            <CanAccess resource="procurement_plans" action="list" fallback={<Forbidden resource="procurement_plans" />}>
              <Outlet />
            </CanAccess>
          }
        >
          <Route index element={<ProcurementPlanList />} />
          <Route path="create" element={<ProcurementPlanCreate />} />
          <Route path="edit/:id" element={<ProcurementPlanEdit />} />
          <Route path="show/:id" element={<ProcurementPlanShow />} />
        </Route>
        <Route
          path="/equipment-adequacy"
          element={
            <CanAccess resource="equipment_adequacy" action="list" fallback={<Forbidden resource="purchase_proposals" />}>
              <EquipmentAdequacy />
            </CanAccess>
          }
        />
        <Route
          path="/staff-assignments"
          element={
            <CanAccess resource="staff_assignments" action="list" fallback={<Forbidden resource="staff_assignments" />}>
              <StaffAssignmentsPage />
            </CanAccess>
          }
        />
        <Route
          path="/school-year-profile"
          element={
            <CanAccess resource="school_year_profiles" action="list" fallback={<Forbidden resource="school_year_profiles" />}>
              <SchoolYearProfilePage />
            </CanAccess>
          }
        />
        {/* Địa chỉ cũ của màn Tiến độ hồ sơ năm học, chuyển về Trường học. */}
        <Route path="/school-year-progress" element={<Navigate to="/school-explorer" replace />} />
        <Route
          path="/equipment-minimum"
          element={
            <CanAccess resource="equipment_minimum" action="list" fallback={<Forbidden resource="purchase_proposals" />}>
              <EquipmentMinimum />
            </CanAccess>
          }
        />
        {/* Địa chỉ cũ của màn Số lượng tối thiểu, chuyển về Danh mục thiết bị tối thiểu. */}
        <Route path="/norm-matrix" element={<Navigate to="/equipment-standards" replace />} />
        <Route
          path="/data-imports"
          element={
            <CanAccess resource="data_imports" action="list" fallback={<Forbidden resource="data_imports" />}>
              <DataImports />
            </CanAccess>
          }
        />
        <Route
          path="/data-imports/:id"
          element={
            <CanAccess resource="data_imports" action="show" fallback={<Forbidden resource="data_imports" />}>
              <DataImportBatch />
            </CanAccess>
          }
        />
        <Route
          path="/notification-settings"
          element={
            <CanAccess
              resource="notification_type_settings"
              action="list"
              fallback={<Forbidden resource="notification_type_settings" />}
            >
              <NotificationSettingsPage />
            </CanAccess>
          }
        />
        <Route
          path="/mail-config"
          element={
            <CanAccess
              resource="mail_config"
              action="list"
              fallback={<Forbidden resource="mail_config" />}
            >
              <MailConfigPage />
            </CanAccess>
          }
        />
        <Route
          path="/permissions"
          element={
            <CanAccess
              resource="permissions"
              action="list"
              fallback={<Forbidden resource="permissions" />}
            >
              <Outlet />
            </CanAccess>
          }
        >
          <Route index element={<PermissionList />} />
          <Route path="show/:id" element={<PermissionShow />} />
        </Route>

        {/* Không cần `<CanAccess>` vì vai nào cũng có `notifications:read` và ai cũng chỉ thấy thông báo của
            mình. */}
        <Route path="/notifications" element={<NotificationList />} />

        <Route path="/profile" element={<Profile />} />

        <Route path="*" element={<ErrorComponent />} />
      </Route>
    </Routes>
  );
}


/** Trang Quy trình của một phân hệ. Tên phân hệ không đúng thì về trang chủ. */
function ModuleProcess() {
  const { module } = useParams();
  const m = module ? PROCESS_BY_ROUTE[module] : undefined;
  return m ? <ProcessPage config={m.process} /> : <Navigate to="/dashboard" replace />;
}
