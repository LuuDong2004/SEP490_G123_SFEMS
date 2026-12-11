"use client";

import type { CSSProperties, PropsWithChildren } from "react";
import { useTranslate } from "@refinedev/core";

import { Header } from "@/shared/components/layout/header";
import { Sidebar } from "@/shared/components/layout/sidebar";
import { ModuleTabs } from "@/shared/components/layout/module-tabs";
import { HubShell } from "@/shared/components/layout/hub-shell";
import { Breadcrumb } from "@/shared/components/layout/breadcrumb";
import { RecordNotFoundGate, ScreenErrorBoundary, ServerDownGate } from "@/shared/components/layout/error-guards";
// import { SecurityReminder } from "@/shared/components/layout/security-reminder";
import { SidebarInset, SidebarProvider } from "@/shared/ui/sidebar";
import { cn } from "@/shared/lib/utils";

/**
 * How wide the rail is, expanded and collapsed.
 *
 * Exported because anything rendered through a portal — a dialog, a sheet —
 * lands on `document.body`, outside the element carrying `--sidebar-width`, and
 * so cannot read the variable however it is set. Something that wants to span
 * the content column rather than the viewport has to be told, and being told
 * from here is what keeps it in step when these change.
 */
export const SHELL_SIDEBAR_WIDTH = "16rem";

/**
 * Wider than the shadcn default (3rem): the icon rail needs room to breathe
 * once the nav rows are padded like Apex's.
 */
export const SHELL_SIDEBAR_WIDTH_ICON = "4.25rem";

/**
 * Application shell: fixed rail on the left, sticky header, scrolling content.
 *
 * `ThemeProvider` deliberately does not live here — it wraps the whole app in
 * `App.tsx` so the auth screens outside this layout are themed too.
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
            // Gutters come from `styles/theme.css` so the header sits on the
            // same column and the spacing tracks the density setting.
            "gap-4 px-(--shell-gutter-x) py-(--shell-gutter-y)"
          )}
        >
          {/* Breadcrumb nằm trên thanh header (lg trở lên); hẹp hơn header không đủ chỗ nên nó
              về đầu trang, trên thanh tab phân hệ. */}
          {/* Điện thoại: không có đường dẫn — màn nào cũng có mũi tên quay lại cạnh tiêu đề. */}
          <div className="empty:hidden max-md:hidden lg:hidden">
            <Breadcrumb />
          </div>
          {/* Tạm tắt dải nhắc bảo mật (xác thực qua email, đổi mật khẩu) — giai đoạn này chưa cần. Bật lại: bỏ comment. */}
          {/* <SecurityReminder /> */}
          <ModuleTabs />
          {/* Màn lỗi thay cho trang trắng (500), cho vùng "Đang tải…" mãi khi máy chủ không phản hồi (503), và cho bản ghi
              trên đường dẫn không có (404). */}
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
