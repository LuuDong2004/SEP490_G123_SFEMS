import { watchSignOutElsewhere } from "@/shared/api/session";
import { Refine, type I18nProvider, type ResourceProps } from "@refinedev/core";
import { portalBase } from "@/shared/api/portal";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";

import { BrowserRouter } from "react-router";
import routerProvider from "@refinedev/react-router";
import { AppDocumentTitle } from "@/app/providers/document-title";
import { dataProvider } from "@/shared/api/data";
import { queryClient } from "@/shared/api/query-client";
import { authProvider } from "@/app/providers/auth";
import { accessControlProvider } from "@/app/providers/access-control";
import { AuthoritiesSync } from "@/app/providers/authorities-sync";
import { useNotificationProvider } from "@/shared/components/notification/use-notification-provider";
import { Toaster } from "@/shared/components/notification/toaster";
import { ThemeProvider } from "@/shared/components/theme/theme-provider";
// Không dùng `UnsavedChangesNotifier` của Refine vì nó hỏi bằng `window.confirm`.
import { UnsavedChangesGuard } from "@/shared/components/form/unsaved-changes-guard";
import { AppRoutes } from "@/app/router/routes";
// Khởi tạo i18next, phải đứng trước mọi component gọi `useTranslation`.
import "@/app/providers/i18n";
import "@/styles/index.css";

/** Danh sách resource nặng nên tải song song với màn đầu tiên, màn đăng nhập không cần tới. */
const resourcesModule = import("@/app/resources");

function App() {
  const { t, i18n } = useTranslation();
  const [resources, setResources] = useState<ResourceProps[] | null>(null);
  useEffect(() => {
    let alive = true;
    void resourcesModule.then((m) => alive && setResources(m.resources));
    return () => {
      alive = false;
    };
  }, []);
  // Tab khác đăng xuất thì về màn đăng nhập và tải lại trang.
  useEffect(() => watchSignOutElsewhere(() => {
    if (window.location.pathname !== "/login") window.location.replace("/login");
  }), []);

  /**
   * Refine gọi `translate` theo hai cách: `(key, defaultMessage)` và `(key, options, defaultMessage)`.
   * Không bọc `useMemo` vì `t` đổi theo ngôn ngữ và phải làm giao diện vẽ lại.
   * `as string` vì i18next khai kiểu trả về là `string | object`.
   */
  const i18nProvider: I18nProvider = {
    translate: (key, options?, defaultMessage?) => {
      if (typeof options === "string") {
        return t(key, { defaultValue: options }) as string;
      }
      return t(key, {
        ...(options ?? {}),
        defaultValue: defaultMessage ?? key,
      }) as string;
    },
    changeLocale: (lang: string) => i18n.changeLanguage(lang),
    getLocale: () => i18n.language,
  };

  return (
    // Gốc router là cổng của tài khoản (`/school`, `/so`, `/admin`), nên các liên kết trong ứng dụng không cần ghi
    // cổng.
    <BrowserRouter basename={portalBase() || undefined}>
        <ThemeProvider>
          <Refine
            dataProvider={dataProvider}
            authProvider={authProvider}
            // Chỉ để ẩn hiện menu và nút theo quyền, backend vẫn kiểm tra lại.
            accessControlProvider={accessControlProvider}
            notificationProvider={useNotificationProvider()}
            // Thiếu provider này thì mọi `translate(...)` rơi về câu tiếng Anh mặc định của Refine.
            i18nProvider={i18nProvider}
            routerProvider={routerProvider}
            resources={resources ?? []}
            options={{
              syncWithLocation: true,
              warnWhenUnsavedChanges: true,
              projectId: "OjKL83-Rc63sQ-E2vtK1",
              // Refine mặc định gọi telemetry.refine.dev mỗi lần mở ứng dụng.
              disableTelemetry: true,
              reactQuery: { clientConfig: queryClient },
              title: {
                icon: <img src="/logo-so-gddt-hcm.png" alt="Sở GD&ĐT TP.HCM" />,
                text: "Quản lý cơ sở vật chất và thiết bị trường học",
              },
            }}
          >
            <UnsavedChangesGuard>
              <AppRoutes ready={resources !== null} />
            </UnsavedChangesGuard>

            <Toaster />
            <AuthoritiesSync />
            {/* Đổi `key` để tính lại tiêu đề khi `resources` tải xong, vì tiêu đề chỉ tính khi địa chỉ thay
                đổi. */}
            <AppDocumentTitle key={resources ? "ready" : "loading"} />
          </Refine>
        </ThemeProvider>
    </BrowserRouter>
  );
}

export default App;
