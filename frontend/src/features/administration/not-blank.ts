/** Ô bắt buộc chỉ gõ dấu cách thì báo trống ngay ở form (MSG01), dùng cho ô dựng tay bằng `FormField`. */
export const notBlank = (message: string) => (v: unknown) =>
  typeof v === "string" && v.trim() === "" ? message : true;
