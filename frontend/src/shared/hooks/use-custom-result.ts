/**
 * Trả `undefined` khi `useCustom` chưa có dữ liệu. Refine trả về một đối tượng rỗng thay vì `undefined`, nên `if
 * (!data) return null` không chặn được và đọc thuộc tính bên trong sẽ lỗi, nhất là khi truy vấn `enabled: false`.
 * @param probe một khoá luôn có trong dữ liệu thật, dùng để phân biệt với đối tượng rỗng
 */
export function customResult<T extends object>(
  data: T | undefined,
  probe: keyof T
): T | undefined {
  if (!data || data[probe] === undefined) {
    return undefined;
  }
  return data;
}
