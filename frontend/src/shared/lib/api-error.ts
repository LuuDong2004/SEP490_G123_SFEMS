/** Câu báo lỗi của backend, thay cho "Request failed with status code 422". */
export async function errorMessage(error: unknown): Promise<string> {
  const response = (error as { response?: Response })?.response;
  if (response) {
    try {
      const body = (await response.clone().json()) as { message?: string };
      if (body?.message) return body.message;
    } catch {
      // không phải JSON thì dùng câu mặc định bên dưới
    }
  }
  // `kyInstance` ném đối tượng `{message, statusCode, errors}` (xem `shared/api/data.ts`), không phải `Error`, nên
  // phải đọc riêng.
  const message = (error as { message?: unknown })?.message;
  if (typeof message === "string" && message) return message;
  return "Không thực hiện được";
}
