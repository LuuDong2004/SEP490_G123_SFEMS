import { useEffect } from "react";

import { SignInForm } from "@/shared/components/form/sign-in-form";

/**
 * Màn đăng nhập chung của mọi loại tài khoản (`/login`).
 * Phiên hết hạn trong một cổng thì router dẫn tới `/<cổng>/login`, khi đó tải lại ở `/login` để người đăng nhập sau
 * vào đúng cổng của họ.
 */
export const Login = () => {
  const { pathname, search } = window.location;
  const stray = !/^\/login\/*$/.test(pathname);
  useEffect(() => {
    if (stray) window.location.replace(`/login${search}`);
  }, [stray, search]);
  return stray ? null : <SignInForm />;
};
