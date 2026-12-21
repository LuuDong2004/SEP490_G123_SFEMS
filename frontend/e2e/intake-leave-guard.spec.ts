import { readFileSync } from "node:fs";

import { expect, test, type Page } from "@playwright/test";

const API = process.env.E2E_API_URL ?? "http://localhost:8888";

/**
 * Đăng nhập cán bộ thiết bị trường, thông tin lấy từ biến môi trường:
 * - `E2E_SCHOOL_TOKEN_FILE`: tệp chứa access token, hoặc
 * - `E2E_SCHOOL_USER` và `E2E_SCHOOL_PASSWORD`: gõ vào màn đăng nhập.
 */
async function loginAsSchoolStaff(page: Page) {
  const tokenFile = process.env.E2E_SCHOOL_TOKEN_FILE;
  await page.goto("/login");
  await page.evaluate(() => { localStorage.clear(); sessionStorage.clear(); });
  if (tokenFile) {
    const token = readFileSync(tokenFile, "utf8").trim();
    const me = await (await page.request.get(`${API}/api/auth/me`, { headers: { Authorization: `Bearer ${token}` } })).json();
    await page.evaluate(([t, identity]) => {
      localStorage.setItem("dth-auth-access-token", t);
      localStorage.setItem("dth-auth-identity", identity);
    }, [token, JSON.stringify(me)] as const);
    await page.goto("/");
  } else {
    test.skip(!process.env.E2E_SCHOOL_USER || !process.env.E2E_SCHOOL_PASSWORD, "Thiếu tài khoản cán bộ thiết bị");
    await page.fill("#username", process.env.E2E_SCHOOL_USER!);
    await page.fill("#password", process.env.E2E_SCHOOL_PASSWORD!);
    await page.click('button[type="submit"]');
  }
  await page.waitForURL((u) => !u.pathname.endsWith("/login"), { timeout: 20_000 });
  await page.waitForLoadState("networkidle");
}

/**
 * Đang lập phiếu ghi tăng, vừa thêm một dòng từ danh mục mà bấm mục khác ở thanh bên thì phải hỏi lại (PN-01).
 * Không ghi dữ liệu.
 */
test("rời màn lập phiếu ghi tăng khi vừa thêm dòng từ danh mục thì hỏi lại", async ({ page }) => {
  await loginAsSchoolStaff(page);
  await page.goto("/equipment-intakes/create");

  // Hộp chọn ghi giá trị bằng `setValue`, không qua sự kiện gõ phím.
  const origin = page.locator("form").getByRole("combobox").first();
  await origin.click();
  await page.getByRole("option", { name: "Trường tự mua sắm" }).click();

  await page.getByRole("button", { name: "Thêm thiết bị", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.locator("tbody tr").first().click();
  await dialog.getByRole("button", { name: /^Thêm \d+ thiết bị$/ }).click();
  await expect(page.locator("form tbody tr[data-row]")).toHaveCount(1);

  // Bấm mục khác ở thanh bên thì hiện hộp hỏi và vẫn ở màn lập phiếu.
  await page.getByText("Mua sắm", { exact: true }).first().click();
  await expect(page.getByRole("alertdialog")).toContainText("Thông tin phiếu ghi tăng chưa được lưu");
  await expect(page).toHaveURL(/\/equipment-intakes\/create/);

  // "Tiếp tục nhập" thì dòng vừa thêm vẫn còn.
  await page.getByRole("button", { name: "Tiếp tục nhập" }).click();
  await expect(page.locator("form tbody tr[data-row]")).toHaveCount(1);
});
