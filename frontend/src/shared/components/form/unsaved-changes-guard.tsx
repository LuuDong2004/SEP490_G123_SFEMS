"use client";

import * as React from "react";
import { useTranslate, useWarnAboutChange } from "@refinedev/core";
import {
  UNSAFE_NavigationContext,
  useLocation,
  type Navigator,
} from "react-router";

import { AlertDialog } from "@/shared/ui/alert-dialog";
import { ConfirmContent } from "@/shared/components/confirm/confirm-content";
import { useScreenName } from "@/shared/hooks/use-screen-name";

/**
 * Thao tác làm mất dữ liệu đang nhập, giữ lại tới khi người dùng trả lời hộp hỏi.
 * `run` gọi `push`, `go` gốc hoặc hàm truyền qua `useConfirmDiscard`.
 */
type PendingAction = {
  run: () => void;
};

/** Trả `null` khi phía trên không có guard, lúc đó `useConfirmDiscard` chạy thẳng thao tác. */
const ConfirmDiscardContext = React.createContext<
  ((run: () => void) => void) | null
>(null);

/**
 * Hỏi trước khi chạy một thao tác nếu form đang có dữ liệu chưa lưu. Guard chỉ tự chặn `push` và `go`,
 * nơi dùng `replace` (`route-dialog.tsx`) phải gọi hook này.
 */
export function useConfirmDiscard() {
  const confirm = React.useContext(ConfirmDiscardContext);
  return React.useMemo(() => confirm ?? ((run: () => void) => run()), [confirm]);
}

/**
 * Màn đang mở khai thêm cho hộp hỏi khi rời màn:
 * - `save`: hộp có thêm nút "Lưu nháp", lưu rồi đi tiếp. Trả `false` (lưu hỏng) thì ở lại.
 * - `discard`: việc cần làm khi chọn thoát không lưu, ví dụ xoá phiếu nháp hệ thống vừa lập sẵn.
 * - `force`: hỏi cả khi form chưa sửa gì. Là hàm để đọc đúng lúc rời màn.
 */
export type LeaveOptions = {
  save?: () => Promise<boolean>;
  discard?: () => Promise<void> | void;
  force?: () => boolean;
  title?: React.ReactNode;
  message?: React.ReactNode;
};

const LeaveOptionsContext = React.createContext<((options: LeaveOptions | null) => void) | null>(null);

/** Khai lựa chọn rời màn cho màn đang mở, tự gỡ khi màn đóng. */
export function useLeaveOptions(options: LeaveOptions | null) {
  const register = React.useContext(LeaveOptionsContext);
  const latest = React.useRef(options);
  latest.current = options;
  const active = options != null;
  React.useEffect(() => {
    if (!register || !active) return;
    // Bọc qua ref để guard luôn gọi bản mới nhất mà màn không phải khai lại.
    register({
      save: latest.current?.save ? () => latest.current?.save?.() ?? Promise.resolve(false) : undefined,
      discard: () => latest.current?.discard?.(),
      force: () => latest.current?.force?.() ?? false,
      get title() { return latest.current?.title; },
      get message() { return latest.current?.message; },
    });
    return () => register(null);
  }, [register, active]);
}

type UnsavedChangesGuardProps = React.PropsWithChildren<{
  /** Tiêu đề thay cho mặc định. */
  title?: React.ReactNode;
  /** Nội dung thay cho mặc định. */
  message?: React.ReactNode;
  /** Nhãn của nút bỏ thay đổi. */
  discardLabel?: React.ReactNode;
  /** Nhãn của nút ở lại. */
  stayLabel?: React.ReactNode;
}>;


/**
 * Hỏi trước khi rời màn có dữ liệu chưa lưu, bằng hộp thoại của dự án thay cho `window.confirm` của Refine.
 * App dùng `<BrowserRouter>` nên không có `useBlocker`. Guard thay `push` và `go` của navigator: chặn lại,
 * giữ trong `pending`, người dùng chọn rời đi thì chạy lại. Không chặn `replace`, vì `useTable`
 * (`syncWithLocation`) và các `<Navigate replace>` dùng nó để tự cập nhật địa chỉ. Đóng tab thì vẫn là hộp
 * hỏi của trình duyệt (`beforeunload`), không thay được.
 */
export function UnsavedChangesGuard({
  children,
  title,
  message,
  discardLabel,
  stayLabel,
}: UnsavedChangesGuardProps) {
  const translate = useTranslate();
  const { pathname } = useLocation();
  const { warnWhen, setWarnWhen } = useWarnAboutChange();
  const { navigator } = React.useContext(UNSAFE_NavigationContext);

  const [pending, setPending] = React.useState<PendingAction | null>(null);
  const [leave, setLeave] = React.useState<LeaveOptions | null>(null);
  const leaveRef = React.useRef(leave);
  leaveRef.current = leave;
  const [saving, setSaving] = React.useState(false);
  // Hộp hỏi ghi đúng tên màn đang mở và phân biệt đang nhập mới hay đang sửa.
  const screen = useScreenName();
  const editing = screen.action === "edit";

  // Đọc hai giá trị qua ref để effect không chạy lại mỗi lần vẽ và `hold` giữ nguyên tham chiếu.
  const warnWhenRef = React.useRef(warnWhen);
  warnWhenRef.current = warnWhen;
  const setWarnWhenRef = React.useRef(setWarnWhen);
  setWarnWhenRef.current = setWarnWhen;

  // Bật trong lúc chạy lại thao tác đã giữ, để nó không bị chặn lần nữa.
  const replaying = React.useRef(false);

  const hold = React.useCallback((run: () => void) => {
    if (replaying.current || !(warnWhenRef.current || leaveRef.current?.force?.())) {
      run();
      return;
    }
    // Hộp đang mở mà có thêm thao tác thì giữ thao tác đầu tiên.
    setPending((current) => current ?? { run });
  }, []);

  // Đổi đường dẫn thì xoá cờ, để màn mới không bị cảnh báo thay cho form cũ.
  React.useEffect(() => {
    return () => setWarnWhenRef.current?.(false);
  }, [pathname]);

  // Rời hẳn ứng dụng: trình duyệt tự hỏi.
  React.useEffect(() => {
    if (!warnWhen) return;

    const listener = (event: BeforeUnloadEvent) => {
      event.preventDefault();
      // Trình duyệt cũ chỉ hỏi khi có gán `returnValue`, nội dung chuỗi không được dùng.
      event.returnValue = "";
      return "";
    };

    window.addEventListener("beforeunload", listener);
    return () => window.removeEventListener("beforeunload", listener);
  }, [warnWhen]);

  // Chuyển màn trong ứng dụng. Màn khai `force` thì luôn cài, `hold` quyết định có hỏi không.
  const watching = warnWhen || !!leave?.force;
  React.useEffect(() => {
    if (!watching) return;

    const { push, go } = navigator;

    navigator.push = (...args: Parameters<Navigator["push"]>) => {
      hold(() => push(...args));
    };
    navigator.go = (...args: Parameters<Navigator["go"]>) => {
      hold(() => go(...args));
    };

    return () => {
      navigator.push = push;
      navigator.go = go;
    };
  }, [navigator, watching, hold]);

  const replay = (run: (() => void) | undefined) => {
    if (!run) return;
    replaying.current = true;
    try {
      run();
    } finally {
      replaying.current = false;
    }
  };

  /** "Lưu nháp": lưu bằng hàm màn khai. Lưu được thì đi tiếp, hỏng thì ở lại. */
  const saveAndLeave = async () => {
    const run = pending?.run;
    const save = leaveRef.current?.save;
    if (!save) return;
    setSaving(true);
    try {
      const ok = await save();
      if (!ok) {
        setPending(null);
        return;
      }
      setPending(null);
      setWarnWhenRef.current?.(false);
      replay(run);
    } finally {
      setSaving(false);
    }
  };

  const discard = async () => {
    const run = pending?.run;
    setPending(null);
    setWarnWhenRef.current?.(false);
    try {
      await leaveRef.current?.discard?.();
    } catch {
      // Dọn dẹp hỏng thì vẫn cho rời màn.
    }
    if (!run) return;

    // State chưa cập nhật xong nên `push`, `go` vẫn đang bị thay, phải bật cờ này trước khi gọi `run`.
    replaying.current = true;
    try {
      run();
    } finally {
      replaying.current = false;
    }
  };

  return (
    <ConfirmDiscardContext.Provider value={hold}>
      <LeaveOptionsContext.Provider value={setLeave}>
      {children}
      </LeaveOptionsContext.Provider>

      <AlertDialog
        open={pending !== null}
        onOpenChange={(open) => {
          // Bấm Esc coi như chọn ở lại.
          if (!open) setPending(null);
        }}
      >
        {leave?.save ? (
          // Màn có lưu nháp thì hộp có ba lựa chọn: ở lại, thoát không lưu, lưu nháp rồi thoát.
          <ConfirmContent
            tone="warning"
            title={leave.title ?? title ?? (screen.title ? `Lưu nháp trước khi thoát khỏi màn “${screen.title}”?` : "Lưu nháp trước khi thoát?")}
            description={leave.message ?? message ?? "Thông tin đang nhập chưa được lưu. Lưu nháp để làm tiếp sau, hoặc thoát và bỏ những gì vừa nhập."}
            cancelLabel={stayLabel ?? (editing ? "Tiếp tục sửa" : "Tiếp tục nhập")}
            secondary={{ label: discardLabel ?? "Thoát, không lưu", onClick: () => void discard(), destructive: true }}
            confirmLabel="Lưu nháp"
            busy={saving}
            keepOpen
            onConfirm={() => void saveAndLeave()}
          />
        ) : (
          <ConfirmContent
            tone="warning"
            title={title ?? (screen.title ? `Thoát khỏi màn “${screen.title}”?` : translate("unsavedChangesTitle", "Thoát mà không lưu?"))}
            description={message ?? (editing
              ? "Những gì vừa sửa chưa được lưu. Thoát bây giờ thì mất các thay đổi đó."
              : "Thông tin đang nhập chưa được lưu. Thoát bây giờ thì phải nhập lại từ đầu.")}
            cancelLabel={stayLabel ?? (editing ? "Tiếp tục sửa" : "Tiếp tục nhập")}
            confirmLabel={discardLabel ?? "Thoát, không lưu"}
            destructive
            onConfirm={() => void discard()}
          />
        )}
      </AlertDialog>
    </ConfirmDiscardContext.Provider>
  );
}

UnsavedChangesGuard.displayName = "UnsavedChangesGuard";
