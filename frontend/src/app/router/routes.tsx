import { Authenticated } from "@refinedev/core";
import { lazy, Suspense, useEffect, useState } from "react";
import { Navigate, Outlet, Route, Routes } from "react-router";

import { ForgotPassword, Login, ResetPassword } from "@/features/identity";
import { homePath } from "@/shared/api/session";
import { FullPageSpinner } from "@/shared/components/spinner";

/** Phần route cần đăng nhập, nằm ở một chunk riêng. */
type ProtectedComponent = (typeof import("@/app/router/protected-routes"))["default"];
/** Bản đã tải sẵn từ màn đăng nhập. Có sẵn thì vẽ thẳng, vì `lazy` vẫn hiện màn chờ khoảng 300ms. */
let preloaded: ProtectedComponent | null = null;
const loadProtected = () => import("@/app/router/protected-routes").then((m) => {
  preloaded = m.default;
  return m;
});
const ProtectedRoutes = lazy(loadProtected);

/** Tải sẵn phần cần đăng nhập khi đang ở màn đăng nhập, để đăng nhập xong vào thẳng. */
function PreloadApp() {
  useEffect(() => {
    const t = setTimeout(() => void loadProtected(), 300);
    return () => clearTimeout(t);
  }, []);
  return <Outlet />;
}

/**
 * Cây route chính. Đường dẫn phải khớp với `resources`. `<Authenticated>` gọi `authProvider.check` để kiểm
 * phiên.
 */
export function AppRoutes({ ready }: { ready: boolean }) {
  return (
    <Routes>
      {/* Phần chưa đăng nhập. Đã đăng nhập thì chuyển về trang chủ.
          Phải cùng đích với `authProvider.login`, vì lớp bọc này chuyển hướng trước lệnh của authProvider. */}
      <Route
        element={
          <Authenticated key="unauthenticated-routes" fallback={<PreloadApp />}>
            <Navigate to={homePath()} replace />
          </Authenticated>
        }
      >
        <Route path="/login" element={<Login />} />
        {/* Đăng xuất xong về gốc, gốc là màn đăng nhập và không mang `?to=` của trang cũ. */}
        <Route index element={<Login />} />
        <Route path="/forgot-password" element={<ForgotPassword />} />
        <Route path="/reset-password" element={<ResetPassword />} />
      </Route>
      <Route
        path="*"
        element={
          <Suspense fallback={<FullPageSpinner label="Đang tải" />}>
            <SignedInRoutes ready={ready} />
          </Suspense>
        }
      />
    </Routes>
  );
}

/** Chọn một lần lúc mount. Đổi giữa chừng thì cả ứng dụng bị dựng lại. */
function SignedInRoutes({ ready }: { ready: boolean }) {
  const [Signed] = useState<ProtectedComponent | typeof ProtectedRoutes>(() => preloaded ?? ProtectedRoutes);
  return <Signed ready={ready} />;
}
