
// Ngày dạng "20/09/2026", có giờ thì "20/09/2026 08:45". Luôn dùng `vi-VN`, không theo ngôn ngữ của trình duyệt.
const DATE: Intl.DateTimeFormatOptions = {
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
};

const TIME: Intl.DateTimeFormatOptions = {
  hour: "2-digit",
  minute: "2-digit",
  hour12: false,
};

/** Hiện dấu gạch thay cho ô trống. */
export const EMPTY = "—";

export function formatDate(value?: string | null): string {
  if (!value) return EMPTY;
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? EMPTY
    : date.toLocaleDateString("vi-VN", DATE);
}

export function formatDateTime(value?: string | null): string {
  if (!value) return EMPTY;
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? EMPTY
    : `${date.toLocaleDateString("vi-VN", DATE)} ${date.toLocaleTimeString("vi-VN", TIME)}`;
}

/** Đổi "2025-09-05" thành "05/09/2025", không qua `new Date` để tránh lệch múi giờ. */
export function formatPlainDate(value?: string | null): string {
  if (!value) return "—";
  const [y, m, d] = value.split("-");
  return y && m && d ? `${d}/${m}/${y}` : value;
}

/** Ngày của một thời điểm theo giờ máy người dùng, dạng "YYYY-MM-DD". */
export function localIsoDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  const d = String(date.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

/**
 * Hôm nay (cộng `offsetDays` ngày) theo giờ địa phương, dạng "YYYY-MM-DD". `toISOString()` trả ngày theo UTC
 * nên ở Việt Nam từ 0 giờ tới 7 giờ sáng sẽ ra ngày hôm qua. Gọi lúc cần, không lưu vào hằng vì tab có thể
 * mở qua ngày.
 */
export function todayLocal(offsetDays = 0): string {
  const date = new Date();
  if (offsetDays) date.setDate(date.getDate() + offsetDays);
  return localIsoDate(date);
}

/** Số dòng mỗi trang mặc định của các màn nghiệp vụ. */
export const DEFAULT_PAGE_SIZE = 20;

/**
 * Lúc bản ghi được sửa lần cuối, `undefined` khi chưa từng sửa. Backend ghi `updatedAt` ngay lúc tạo,
 * nên lệch `createdAt` dưới hai giây thì coi là chưa sửa.
 */
export function editedAt(record: { createdAt?: string | null; updatedAt?: string | null } | null | undefined) {
  if (!record?.updatedAt) return undefined;
  if (!record.createdAt) return record.updatedAt;
  const gap = new Date(record.updatedAt).getTime() - new Date(record.createdAt).getTime();
  return Number.isFinite(gap) && Math.abs(gap) < 2000 ? undefined : record.updatedAt;
}

/** Chữ cho dòng "Sửa lần cuối": giờ sửa hoặc "chưa sửa". */
export function formatEditedAt(record: Parameters<typeof editedAt>[0]) {
  const at = editedAt(record);
  return at ? formatDateTime(at) : "chưa sửa";
}

/**
 * Chữ đầu của từ đầu và từ cuối trong tên, cho ô ảnh tài khoản. Bỏ phần trong ngoặc và từ không bắt đầu bằng
 * chữ.
 */
export function initialsOf(name = ""): string {
  const parts = name.replace(/\([^()]*\)/g, " ").trim().split(/\s+/).filter((w) => /^\p{L}/u.test(w));
  if (parts.length === 0) return "?";
  return (parts[0][0] + (parts.length > 1 ? parts[parts.length - 1][0] : "")).toUpperCase();
}

/**
 * Bỏ đuôi "(demo)" của tài khoản thử. Cắt chuỗi thay cho regex để không bị quay lui khi có dải khoảng trắng
 * dài.
 */
export function withoutDemoTag(name: string): string {
  const trimmed = name.trimEnd();
  if (trimmed.slice(-6).toLowerCase() !== "(demo)") return name;
  return trimmed.slice(0, -6).trimEnd();
}

/** Đơn vị nhỏ và đơn vị lớn gấp nghìn lần. Khoá là tên đơn vị viết thường trong danh mục Đơn vị tính. */
const THOUSANDFOLD: Record<string, string> = { gam: "Kg", g: "Kg", "mililít": "Lít", ml: "Lít" };

/**
 * Đổi gam, mililít sang kg, lít khi từ 1.000 trở lên. Chỉ đổi cách hiện, số lưu và phép so với định mức vẫn
 * theo đơn vị gốc. `basis` là con số quyết định (ví dụ cột Tổng) để mọi cột của một dòng cùng đơn vị.
 */
export function readableUnit(basis: number, unit: string | null | undefined): { factor: number; unit: string | null } {
  const big = unit ? THOUSANDFOLD[unit.trim().toLowerCase()] : undefined;
  return big && Math.abs(basis) >= 1000 ? { factor: 1000, unit: big } : { factor: 1, unit: unit ?? null };
}

/** Số lượng để hiện: viết liền, phần lẻ tối đa hai chữ số. */
export const quantityFormat = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2, useGrouping: false });


const DIGITS = ["không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"];
const GROUPS = ["", "nghìn", "triệu", "tỷ", "nghìn tỷ", "triệu tỷ"];

/** Đọc một nhóm ba chữ số. `full` là không phải nhóm cao nhất nên vẫn đọc "không trăm". */
function readTriple(n: number, full: boolean): string {
  const hundred = Math.floor(n / 100);
  const ten = Math.floor((n % 100) / 10);
  const unit = n % 10;
  const out: string[] = [];
  if (hundred > 0 || full) out.push(`${DIGITS[hundred]} trăm`);
  if (ten > 1) {
    out.push(`${DIGITS[ten]} mươi`);
    if (unit === 1) out.push("mốt");
    else if (unit === 5) out.push("lăm");
    else if (unit === 4) out.push("tư");
    else if (unit > 0) out.push(DIGITS[unit]);
  } else if (ten === 1) {
    out.push("mười");
    if (unit === 5) out.push("lăm");
    else if (unit > 0) out.push(DIGITS[unit]);
  } else if (unit > 0) {
    if (hundred > 0 || full) out.push("lẻ");
    out.push(DIGITS[unit]);
  }
  return out.join(" ");
}

/**
 * Số tiền bằng chữ cho chứng từ: 297000000 thành "Hai trăm chín mươi bảy triệu đồng chẵn". Số âm hoặc không
 * phải số thì trả chuỗi rỗng.
 */
export function moneyInWords(value: number | null | undefined): string {
  if (value == null || !Number.isFinite(value) || value < 0) return "";
  let n = Math.floor(value);
  if (n === 0) return "Không đồng";
  const groups: number[] = [];
  while (n > 0) {
    groups.push(n % 1000);
    n = Math.floor(n / 1000);
  }
  const parts: string[] = [];
  for (let i = groups.length - 1; i >= 0; i--) {
    if (groups[i] === 0) continue;
    parts.push(`${readTriple(groups[i], i < groups.length - 1)} ${GROUPS[i]}`.trim());
  }
  const text = parts.join(" ");
  const exact = Math.floor(value) % 1000 === 0 ? " chẵn" : "";
  return `${text.charAt(0).toUpperCase()}${text.slice(1)} đồng${exact}`;
}
