import { CheckCircle2, CircleDot, CornerUpLeft, Ban, History, Send, XCircle, PackageCheck } from "lucide-react";
import type { ReactNode } from "react";

import { useVoucherEvents } from "@/shared/hooks/use-voucher-events";
import { formatDateTime } from "@/shared/lib/format";
import { Timeline, TimelineItem, type TimelineTone } from "@/shared/components/timeline";
import { Badge } from "@/shared/ui/badge";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import {
  APPROVAL_STEP_LABELS,
  VOUCHER_EVENT_LABELS,
  type VoucherEventAction,
} from "@/domains/voucher/types";
import { LoadingText } from "@/shared/components/spinner";

const ICON: Record<VoucherEventAction, ReactNode> = {
  SUBMIT: <Send />,
  APPROVE: <CheckCircle2 />,
  RETURN: <CornerUpLeft />,
  REJECT: <XCircle />,
  CANCEL: <Ban />,
  COMPLETE: <PackageCheck />,
};

const TONE: Record<VoucherEventAction, TimelineTone> = {
  SUBMIT: "info",
  APPROVE: "success",
  RETURN: "warning",
  REJECT: "destructive",
  CANCEL: "neutral",
  COMPLETE: "success",
};

/** Chữ riêng của một loại phiếu cho phần quá trình. Ô không khai thì dùng chữ mặc định. */
export type TimelineWording = {
  /** Tên phần, mặc định "Quá trình duyệt". */
  title?: string;
  /** Nhãn mốc gửi trên thẻ tóm tắt, mặc định "Trình lúc". */
  submittedAt?: string;
  /** Chữ khi chưa có bước nào, mặc định "Chưa trình lần nào". */
  notSubmitted?: string;
  /** Cả câu khi chưa có bước nào. */
  empty?: string;
  /** Tên từng việc trên dòng thời gian, đè lên `VOUCHER_EVENT_LABELS`. */
  events?: Partial<Record<VoucherEventAction, string>>;
};

export const DEFAULT_TIMELINE_WORDING = {
  title: "Quá trình duyệt",
  submittedAt: "Trình lúc",
  notSubmitted: "Chưa trình lần nào",
} as const;

/** Danh sách sự kiện của phiếu theo thứ tự thời gian. */
function TimelineBody({ resource, id, wording }: { resource: string; id: number | undefined; wording?: TimelineWording }) {
  const { data, isLoading } = useVoucherEvents(resource, id);
  const events = Array.isArray(data) ? data : [];
  return (
    <>
    {isLoading ? (
      <LoadingText />
    ) : events.length === 0 ? (
      <p className="text-muted-foreground flex items-center gap-2 text-sm">
        <CircleDot className="size-4" />
        {wording?.empty ?? `Phiếu còn là nháp, ${(wording?.notSubmitted ?? DEFAULT_TIMELINE_WORDING.notSubmitted).toLowerCase()}.`}
      </p>
    ) : (
      <Timeline>
        {events.map((event) => (
          <TimelineItem
            key={event.id}
            icon={ICON[event.action]}
            tone={TONE[event.action]}
            title={
              <>
                {wording?.events?.[event.action] ?? VOUCHER_EVENT_LABELS[event.action]}
                {event.step ? <Badge variant="neutral">{APPROVAL_STEP_LABELS[event.step]}</Badge> : null}
              </>
            }
            time={formatDateTime(event.createdAt)}
            by={event.actorName ?? "Hệ thống"}
          >
            {/* Hiện nguyên văn lời nhắn để người lập đọc và sửa. */}
            {event.note ? <p className="mt-1 text-sm whitespace-pre-line">{event.note}</p> : null}
          </TimelineItem>
        ))}
      </Timeline>
    )}
    </>
  );
}

/** Quá trình duyệt trong hộp thoại. */
export function VoucherTimelineDialog({ resource, id, open, onOpenChange, wording }: {
  resource: string;
  id: number | undefined;
  wording?: TimelineWording;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="gap-5 overflow-y-auto">
        <DialogHeader>
          <DialogTitle className="flex items-center gap-2">
            <History className="text-muted-foreground size-4" />
            {wording?.title ?? DEFAULT_TIMELINE_WORDING.title}
          </DialogTitle>
          <DialogDescription className="sr-only">Ai đã làm gì với phiếu, vào lúc nào.</DialogDescription>
        </DialogHeader>
        <TimelineBody resource={resource} id={id} wording={wording} />
      </DialogContent>
    </Dialog>
  );
}

/** Số lần phiếu đổi trạng thái. Cùng khoá truy vấn với danh sách nên không gọi API thêm. */
export function useVoucherEventCount(resource: string, id: number | undefined): number | undefined {
  const { data } = useVoucherEvents(resource, id);
  return Array.isArray(data) ? data.length : undefined;
}
