"use client";

import type { CSSProperties, PropsWithChildren } from "react";
import { useTranslate } from "@refinedev/core";

import { Header } from "@/shared/components/layout/header";
import { Sidebar } from "@/shared/components/layout/sidebar";
import { ModuleTabs } from "@/shared/components/layout/module-tabs";
import { HubShell } from "@/shared/components/layout/hub-shell";
import { Breadcrumb } from "@/shared/components/layout/breadcrumb";
import { RecordNotFoundGate, ScreenErrorBoundary, ServerDownGate } from "@/shared/components/layout/error-guards";
import { SidebarInset, SidebarProvider } from "@/shared/ui/sidebar";
import { cn } from "@/shared/lib/utils";

/**
 * Bề rộng thanh bên khi mở. Export cho các hộp thoại vẽ qua portal, vì chúng nằm ngoài phần tử khai
 * `--sidebar-width`.
 */
export const SHELL_SIDEBAR_WIDTH = "16rem";

/** Rộng hơn mặc định 3rem của shadcn cho vừa lề của các dòng menu. */
export const SHELL_SIDEBAR_WIDTH_ICON = "4.25rem";

/**
 * Khung ứng dụng: thanh bên, thanh đầu trang, vùng nội dung. `ThemeProvider` nằm ở `App.tsx` để màn đăng
 * nhập cũng có theme.
 */
export function Layout({ children }: PropsWithChildren) {
  const t = useTranslate();
  return (
    <SidebarProvider
      style={
        {
          "--sidebar-width": SHELL_SIDEBAR_WIDTH,
          "--sidebar-width-icon": SHELL_SIDEBAR_WIDTH_ICON,
        } as CSSProperties
      }
    >
      <a
        href="#main-content"
        className={cn(
          "sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50",
          "focus:rounded-lg focus:bg-primary focus:px-4 focus:py-2",
          "focus:text-sm focus:font-medium focus:text-primary-foreground"
        )}
      >
        {t("layout.skipToContent", "Skip to content")}
      </a>

      <Sidebar />

      <SidebarInset className="min-w-0 bg-background">
        <Header />

        <main
          id="main-content"
          className={cn(
            "@container/main",
            "mx-auto flex w-full max-w-(--shell-max-w) flex-1 flex-col",
            // Lề khai ở `styles/theme.css`, dùng chung với thanh đầu trang và đổi theo mật độ hiển thị.
            "gap-4 px-(--shell-gutter-x) py-(--shell-gutter-y)"
          )}
        >
          {/* Từ `lg` trở lên đường dẫn nằm trên thanh đầu trang, hẹp hơn thì nằm ở đây. */}
          {/* Điện thoại không hiện đường dẫn vì màn nào cũng có nút quay lại. */}
          <div className="empty:hidden max-md:hidden lg:hidden">
            <Breadcrumb />
          </div>
          <ModuleTabs />
          {/* Màn 500 khi màn bị lỗi lúc vẽ, màn 503 khi backend không phản hồi, màn 404 khi bản ghi không có. */}
          <ScreenErrorBoundary>
            <ServerDownGate>
              <RecordNotFoundGate>
                <HubShell>{children}</HubShell>
              </RecordNotFoundGate>
            </ServerDownGate>
          </ScreenErrorBoundary>
        </main>
      </SidebarInset>
    </SidebarProvider>
  );
}

Layout.displayName = "Layout";
