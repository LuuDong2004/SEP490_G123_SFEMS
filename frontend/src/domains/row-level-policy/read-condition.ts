import { NULLARY_OPERATORS, operatorLabel, type ScopeNode } from "@/domains/row-level-policy/types";

/**
 * Viết cây điều kiện thành một câu tiếng Việt, đúng như người dùng đã soạn, kể cả `not`.
 * Khác với `/explain`, nơi backend trả về dạng đã đẩy phủ định xuống từng điều kiện con.
 */
export function readCondition(node: ScopeNode | undefined): string {
  if (!node) return "—";

  if ("all" in node) {
    if (node.all.length === 0) return "mọi dòng";
    return node.all.map(readCondition).join(" và ");
  }
  if ("any" in node) {
    if (node.any.length === 0) return "không dòng nào";
    return `(${node.any.map(readCondition).join(" hoặc ")})`;
  }
  if ("not" in node) {
    return `không (${readCondition(node.not)})`;
  }

  if (NULLARY_OPERATORS.has(node.op)) {
    return `${node.field} ${operatorLabel(node.op)}`;
  }

  const value = node.value;
  if (value && "ctx" in value) {
    return `${node.field} ${operatorLabel(node.op)} ${value.ctx} của người gọi`;
  }
  if (value && "lit" in value) {
    const literal = Array.isArray(value.lit)
      ? value.lit.join(", ")
      : String(value.lit);
    return `${node.field} ${operatorLabel(node.op)} ${literal}`;
  }
  return `${node.field} ${operatorLabel(node.op)}`;
}
