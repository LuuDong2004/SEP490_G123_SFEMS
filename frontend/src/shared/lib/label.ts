/** Viết thường nhãn để ghép giữa câu ("Chọn loại CSVC"), giữ nguyên từ viết tắt (CSVC, GV, HS). */
export function lowerLabel(label: string): string {
  return label
    .split(" ")
    .map((w) => (w.length > 1 && w === w.toLocaleUpperCase("vi") && w !== w.toLocaleLowerCase("vi") ? w : w.toLocaleLowerCase("vi")))
    .join(" ");
}
