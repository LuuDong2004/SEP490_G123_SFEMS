/**
 * Ngày cuối không được trước ngày đầu, cùng luật `@DateRange` ở backend. Dùng làm `validate` của ô ngày cuối.
 * Ô ngày đầu khai `deps: ["<ô cuối>"]` để đổi ngày đầu thì kiểm lại ngày cuối. Thiếu một trong hai ngày thì không
 * xét.
 */
export const notBefore = (from: string, message: string) => (value: unknown, all: Record<string, unknown>) =>
  !value || !all?.[from] || String(value).slice(0, 10) >= String(all[from]).slice(0, 10) || message;
