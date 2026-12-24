/** Bỏ dấu và viết thường để so khớp khi tìm: gõ "dong" thấy cả "Đồng". */
export const fold = (s: string) => s.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().replace(/đ/g, "d");
