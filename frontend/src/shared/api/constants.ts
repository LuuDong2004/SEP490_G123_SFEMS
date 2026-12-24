/**
 * Địa chỉ gốc của API, lấy từ `VITE_API_URL`.
 * Giá trị mặc định phải khớp với `server.port` trong `application.properties` của backend.
 */
export const API_URL: string =
  import.meta.env.VITE_API_URL ?? "http://localhost:8888/api";
