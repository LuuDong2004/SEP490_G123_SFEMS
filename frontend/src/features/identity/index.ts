/** Đăng nhập, đặt lại mật khẩu và hồ sơ cá nhân. */
import { lazyNamed } from "@/shared/lib/lazy-named";

export { Login } from "./login";
export { ForgotPassword } from "./password-reset";
export { ResetPassword } from "./password-reset";

// Màn hình chỉ tải khi mở tới, xem `lazyNamed`.
export const Profile = lazyNamed(() => import("./profile"), "Profile");
/** Màn bắt buộc bật xác thực qua email của tài khoản quản trị. */
export const AdminMfaSetup = lazyNamed(() => import("./mfa-setup"), "AdminMfaSetup");
