import { Badge } from "@/shared/ui/badge";
import { VOUCHER_STATUS_VARIANTS } from "@/shared/lib/status-variants";
import { voucherStatusText, type ApprovalStep, type VoucherStatus } from "@/domains/voucher/types";

/**
 * Nhãn trạng thái phiếu, ghi cả cấp đang chờ: "Chờ lãnh đạo trường duyệt".
 * `short` dùng cho cột của bảng, chỉ ghi "Chờ duyệt", rê chuột thấy câu đầy đủ.
 */
export function VoucherStatusBadge({
  status,
  step,
  short,
  returned,
}: {
  status: VoucherStatus;
  step?: ApprovalStep | null;
  short?: boolean;
  /** Phiếu nháp do bị trả lại (có `returnNote`), hiện "Bị trả về" màu tím. */
  returned?: boolean;
}) {
  const full = voucherStatusText(status, step ?? null, returned);
  const text = short ? voucherStatusText(status, null, returned) : full;
  const variant = status === "DRAFT" && returned ? "returned" : (VOUCHER_STATUS_VARIANTS[status] ?? "neutral");
  return (
    <Badge variant={variant} title={text === full ? undefined : full}>
      {text}
    </Badge>
  );
}
