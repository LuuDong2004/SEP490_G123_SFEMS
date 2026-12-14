/**
 * Câu lỗi hiện cho người dùng. Câu tiếng Việt của backend giữ nguyên, câu kỹ thuật hoặc quá dài thì thay
 * bằng câu chung theo mã HTTP.
 */

const BY_STATUS: Record<number, string> = {
  0: "Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại.",
  400: "Yêu cầu chưa hợp lệ. Kiểm tra lại thông tin đã nhập.",
  401: "Phiên đăng nhập đã hết. Vui lòng đăng nhập lại.",
  403: "Bạn không có quyền làm thao tác này.",
  404: "Không tìm thấy dữ liệu, có thể đã bị xoá.",
  408: "Máy chủ phản hồi quá lâu. Vui lòng thử lại.",
  409: "Dữ liệu bị trùng hoặc vừa được người khác sửa. Tải lại rồi thử lại.",
  413: "Tệp quá lớn.",
  415: "Định dạng tệp không được hỗ trợ.",
  422: "Dữ liệu chưa hợp lệ. Kiểm tra lại các ô.",
  429: "Thao tác quá nhanh. Vui lòng chờ giây lát.",
  503: "Dịch vụ tạm thời không sẵn sàng. Vui lòng thử lại sau.",
};
const SERVER_ERROR = "Hệ thống đang gặp sự cố. Vui lòng thử lại sau.";
const MAX_LENGTH = 220;

const TECHNICAL =
  /exception|java\.|org\.|jakarta\.|hibernate|sql|constraint|violat|stack|null|undefined|\bat [a-z]+\.|ERROR:|could not|failed to|networkerror|status code|unexpected token|json|internal server error|bad gateway|gateway timeout|service unavailable|timeout|\{|\}|<[a-z]/i;
/** Có dấu tiếng Việt thì coi là câu do backend viết cho người dùng. */
const VIETNAMESE = /[àáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵđ]/i;

export function statusOf(text: string | undefined): number | undefined {
  const m = text ? /\(mã (\d{3})\)/.exec(text) : null;
  return m ? Number(m[1]) : undefined;
}

/** Bỏ phần "(mã 422)" trong tiêu đề. */
export function withoutStatus(text: string): string {
  // Cắt chuỗi thay cho regex để không bị quay lui khi có dải khoảng trắng dài.
  return text.split(/\(mã[^()]*\)/).map((part, i, all) => (i < all.length - 1 ? part.trimEnd() : part)).join("").trim();
}

/** Lỗi mạng: fetch báo lỗi mà không có mã HTTP. */
const NETWORK = /failed to fetch|networkerror|load failed|network request failed|err_internet_disconnected|err_connection/i;

export function isNetworkFailure(message: string | undefined, status?: number): boolean {
  return (status == null || status === 0) && NETWORK.test(message ?? "");
}

export function friendlyError(message: string | undefined, status?: number): string {
  const text = (message ?? "").replace(/\s+/g, " ").trim();
  // MSG04: mất kết nối tới hệ thống.
  if (isNetworkFailure(text, status)) return BY_STATUS[0];
  const fallback = status == null ? SERVER_ERROR : (BY_STATUS[status] ?? (status >= 500 ? SERVER_ERROR : BY_STATUS[400]));
  if (!text) return fallback;
  if (status != null && status >= 500) return fallback;
  if (TECHNICAL.test(text) || !VIETNAMESE.test(text)) return fallback;
  return text.length > MAX_LENGTH ? `${text.slice(0, MAX_LENGTH - 1).trimEnd()}…` : text;
}
