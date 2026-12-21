import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { execSync } from "child_process";
import { readFileSync } from "fs";
import path from "path";
import { defineConfig } from "vite";

/** Mã commit ngắn của bản đang chạy, không có git thì để trống. */
function gitCommit(): string {
  try {
    return execSync("git rev-parse --short HEAD", { stdio: ["ignore", "pipe", "ignore"] }).toString().trim();
  } catch {
    return "";
  }
}

const pkg = JSON.parse(readFileSync(path.resolve(__dirname, "package.json"), "utf-8")) as { version: string };
const built = new Date();
const pad = (n: number) => String(n).padStart(2, "0");

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  // Phiên bản hiện ở chân thanh bên.
  define: {
    __APP_VERSION__: JSON.stringify(pkg.version),
    __APP_COMMIT__: JSON.stringify(gitCommit()),
    __APP_BUILT__: JSON.stringify(`${pad(built.getDate())}/${pad(built.getMonth() + 1)}/${built.getFullYear()}`),
  },
  // Cổng 5555 đang bận thì Vite tự lấy cổng trống tiếp theo.
  server: {
    port: 5555,
    // Phải nghe trên IPv4. Từ Node 17 `localhost` ưu tiên `::1`, Chrome trên Windows lại thử `127.0.0.1` trước nên
    // không kết nối được.
    host: "127.0.0.1",
    // Bỏ qua kết quả của Playwright, nếu không Vite thấy tệp mới sẽ tải lại trang giữa lúc test đang chạy.
    watch: { ignored: ["**/e2e-results/**", "**/e2e-report/**", "**/e2e-onboarding/**"] },
  },
  resolve: {
    alias: {
      "@": path.resolve(__dirname, "./src"),
    },
  },
});
