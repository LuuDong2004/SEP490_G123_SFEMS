import { useSyncExternalStore } from "react";

import { getPerspective, subscribeToAuthorities, type Perspective } from "@/shared/api/session";

/** Góc nhìn của tài khoản đang đăng nhập (xem `getPerspective`). Quyền đổi qua kênh live thì menu vẽ lại ngay. */
export function usePerspective(): { perspective: Perspective } {
  return { perspective: useSyncExternalStore(subscribeToAuthorities, getPerspective) };
}
