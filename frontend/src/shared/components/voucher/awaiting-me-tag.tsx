/**
 * Nhãn "Chờ tôi duyệt" cạnh số phiếu, hiện khi backend trả `approve` trong `_actions`.
 * Ô chứa phải `flex-wrap` để số phiếu dài thì nhãn xuống dòng.
 */
export function AwaitingMeTag({ voucher }: { voucher: { _actions?: string[] } }) {
  if (!voucher._actions?.includes("approve")) return null;
  return (
    <span className="bg-foreground/75 text-background shrink-0 rounded px-1.5 py-px text-[0.6875rem] leading-4 font-medium whitespace-nowrap">
      Chờ tôi duyệt
    </span>
  );
}
