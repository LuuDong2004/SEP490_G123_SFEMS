import type { ReactNode } from "react";
import { CornerUpLeft, X } from "lucide-react";

import { APPROVAL_STEP_LABELS, type VoucherEventAction } from "@/domains/voucher/types";
import { useVoucherEvents } from "@/shared/hooks/use-voucher-events";
import { formatDateTime } from "@/shared/lib/format";
import { cn } from "@/shared/lib/utils";

const TONES = {
  returned: {
    box: "border-returned/25 bg-returned-subtle", icon: "bg-returned", title: "text-returned-text", quote: "border-returned",
  },
  rejected: {
    box: "border-destructive/25 bg-destructive-subtle", icon: "bg-destructive", title: "text-destructive-text", quote: "border-destructive",
  },
};

/** Khung chung của khối "bị trả lại" và "bị từ chối". */
function DecisionNotice({ tone, icon, title, meta, note }: {
  tone: keyof typeof TONES;
  icon: ReactNode;
  title: string;
  meta?: string | null;
  note: string;
}) {
  const t = TONES[tone];
  return (
    <section className={cn("flex gap-3 rounded-xl border p-4", t.box)}>
      <span aria-hidden className={cn("flex size-9 shrink-0 items-center justify-center rounded-full text-white [&_svg]:size-4.5", t.icon)}>
        {icon}
      </span>
      <div className="min-w-0 flex-1 space-y-2">
        <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-0.5">
          <h2 className={cn("font-semibold", t.title)}>{title}</h2>
          {meta ? <span className="text-muted-foreground text-xs">{meta}</span> : null}
        </div>
        <p className={cn("text-foreground border-l-[3px] ps-3 text-sm break-words whitespace-pre-line", t.quote)}>{note}</p>
      </div>
    </section>
  );
}

const capitalize = (s: string) => s.charAt(0).toUpperCase() + s.slice(1);

/** Ai quyết định và lúc nào, lấy lần gần nhất trong nhật ký duyệt. Chưa có nhật ký thì không hiện. */
function useDecisionMeta(resource: string | undefined, id: number | undefined, action: VoucherEventAction, verb: string) {
  const { data: events } = useVoucherEvents(resource ?? "", resource ? id : undefined);
  const last = [...(events ?? [])].reverse().find((e) => e.action === action);
  if (!last) return null;
  const by = last.step ? APPROVAL_STEP_LABELS[last.step] : null;
  return `${by ? `${capitalize(by)} ${verb}` : capitalize(verb)} · ${formatDateTime(last.createdAt)}`;
}

type NoticeProps = {
  /** Resource có nhật ký duyệt (`voucher_events`). Không có thì để trống và truyền `by`. */
  resource?: string;
  id?: number;
  note: string;
  /** Chữ đầu câu tiêu đề, ví dụ "Phiếu", "Biên bản". */
  noun?: string;
  /** Người trả lại hoặc từ chối, dùng khi không có nhật ký duyệt. */
  by?: string;
};

/**
 * Khối "bị trả lại, cần sửa" ở đầu màn xem phiếu nháp. Màu tím giống nhãn "Bị trả về".
 * Chỉ ghi vai trò của người trả, không ghi tên.
 */
export function ReturnedNotice({ resource, id, note, noun = "Phiếu", by }: NoticeProps) {
  const meta = useDecisionMeta(resource, id, "RETURN", "trả lại");
  return (
    <DecisionNotice tone="returned" icon={<CornerUpLeft />} title={`${noun} bị trả lại, cần sửa`}
      meta={meta ?? (by ? `${by} trả lại` : null)} note={note} />
  );
}

/** Khối "bị từ chối", màu đỏ. Phiếu dừng hẳn, không sửa để trình lại được. */
export function RejectedNotice({ resource, id, note, noun = "Phiếu", by }: NoticeProps) {
  const meta = useDecisionMeta(resource, id, "REJECT", "từ chối");
  return (
    <DecisionNotice tone="rejected" icon={<X />} title={`${noun} bị từ chối`}
      meta={meta ?? (by ? `${by} từ chối` : null)} note={note} />
  );
}
