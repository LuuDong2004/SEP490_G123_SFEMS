import React from "react";
import { createRoot } from "react-dom/client";

import App from "@/app/App";
import { reloadForStaleChunk } from "@/shared/lib/stale-chunk";
import { normalizePortalPath } from "@/shared/api/portal";

// Tab cũ sau khi triển khai bản mới không tải được chunk thì tải lại trang.
window.addEventListener("vite:preloadError", (event) => {
  if (reloadForStaleChunk()) event.preventDefault();
});

// Đưa địa chỉ về đúng cổng của tài khoản trước khi dựng router.
normalizePortalPath();

const container = document.getElementById("root") as HTMLElement;
const root = createRoot(container);

root.render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);
