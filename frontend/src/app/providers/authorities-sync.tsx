import { useEffect } from "react";
import { useQueryClient } from "@tanstack/react-query";

import { subscribeToAuthorities } from "@/shared/api/session";

/**
 * Làm mới menu và nút khi quyền thay đổi, không cần tải lại trang. Refine giữ kết quả `useCan` (khoá `access`) và
 * `usePermissions` (khoá `auth`) trong react-query, nên phải bỏ hai bộ đệm đó.
 * Refine không export hook cho việc này. Nâng cấp Refine thì kiểm tra lại hai khoá trên.
 */
export const AuthoritiesSync = () => {
  const queryClient = useQueryClient();

  useEffect(
    () =>
      subscribeToAuthorities(() => {
        void queryClient.invalidateQueries({ queryKey: ["access"] });
        void queryClient.invalidateQueries({ queryKey: ["auth", "permissions"] });
      }),
    [queryClient]
  );

  return null;
};
