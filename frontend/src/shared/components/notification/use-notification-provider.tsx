import type { NotificationProvider } from "@refinedev/core";
import { toast } from "sonner";
import { friendlyError, isNetworkFailure, statusOf, withoutStatus } from "@/shared/lib/error-message";
import { UndoableNotification } from "@/shared/components/notification/undoable-notification";

// Khoá thông báo lỗi Refine đặt cho hook đọc (useList, useOne, useMany, useInfiniteList, useCustom GET)
const LOAD_KEY = /(-useList|-getOne|-getMany|-useInfiniteList)-notification$|^get-notification$/;
const isLoadKey = (key?: string) => !!key && LOAD_KEY.test(key);

export function useNotificationProvider(): NotificationProvider {
  return {
    open: ({
      key,
      type,
      message,
      description,
      undoableTimeout,
      cancelMutation,
    }) => {
      switch (type) {
        case "success":
          toast.success(message, {
            id: key,
            // Refine gắn dòng phụ `notifications.success` cho mọi lần lưu. Khoá đó để rỗng trong vi.json nhưng i18n
            // (`returnEmptyString: false`) trả về chữ tiếng Anh mặc định, nên bỏ dòng đó.
            description: description && description !== "Success" && description !== "Successful" ? description : undefined,
            richColors: true,
          });
          return;

        case "error":
          {
            // Nơi gọi truyền `message` là câu lỗi của backend và `description` là kết quả, còn Refine truyền ngược
            // lại. Câu ngắn hơn làm tiêu đề, câu dài làm dòng giải thích. Câu kỹ thuật được đổi thành câu dễ hiểu.
            const a = message ?? "";
            const b = description ?? "";
            const status = statusOf(a) ?? statusOf(b);
            // Mất kết nối: giữ câu kết quả làm tiêu đề, dòng dưới là MSG04.
            if (isNetworkFailure(a, status) || isNetworkFailure(b, status)) {
              const result = withoutStatus(isNetworkFailure(a, status) ? b : a);
              toast.error(result && result !== "Lỗi" ? result : "Không kết nối được máy chủ", {
                id: key,
                description: friendlyError("Failed to fetch"),
                duration: 8000,
              });
              return;
            }
            const [head, detail] = !b ? [a, ""] : a.length <= b.length ? [a, b] : [b, a];
            const title = withoutStatus(head);
            const reason = detail ? friendlyError(detail, status) : "";
            // "Lỗi" của Refine chỉ là lỗi tải dữ liệu khi khoá thông báo thuộc hook đọc, còn lại là lỗi thao tác.
            const titleText = title === "Lỗi" && isLoadKey(key) ? "Không tải được dữ liệu"
              : title && title !== "Lỗi" && friendlyError(title, status) === title ? title : "Không thực hiện được";
            toast.error(titleText, {
              id: key,
              description: reason && reason !== titleText ? reason : !detail && titleText !== title ? friendlyError(title, status) : undefined,
              duration: 8000,
            });
          }
          return;

        case "progress": {
          const toastId = key || Date.now();

          toast(
            () => (
              <UndoableNotification
                message={message}
                description={description}
                undoableTimeout={undoableTimeout}
                cancelMutation={cancelMutation}
                onClose={() => toast.dismiss(toastId)}
              />
            ),
            {
              id: toastId,
              duration: (undoableTimeout || 5) * 1000,
              unstyled: true,
            }
          );
          return;
        }

        default:
          return;
      }
    },
    close: (id) => {
      toast.dismiss(id);
    },
  };
}
