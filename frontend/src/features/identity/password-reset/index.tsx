import { ArrowLeft, KeyRound, MailCheck } from "lucide-react";
import { useState, type ReactNode } from "react";
import { Link, useNavigate, useSearchParams } from "react-router";

import { API_URL } from "@/shared/api/constants";
import { InputPassword } from "@/shared/components/form/input-password";
import { PasswordRules } from "@/shared/components/form/password-rules";
import { passwordOk } from "@/shared/lib/password-policy";
import { Button } from "@/shared/ui/button";
import { Input } from "@/shared/ui/input";
import { Label } from "@/shared/ui/label";

/** Khung chung của hai màn, cùng nền và thẻ với màn đăng nhập. */
function Shell({ title, description, children }: { title: string; description: ReactNode; children: ReactNode }) {
  return (
    <div className="flex min-h-svh items-center justify-center px-4 py-10 text-white"
      style={{ backgroundImage: "var(--gradient-sidebar)", backgroundColor: "var(--sidebar)" }}>
      <div className="w-full max-w-[24rem]">
        <div className="bg-card text-card-foreground shadow-e4 space-y-6 rounded-xl p-7 sm:p-8">
          <div className="space-y-1">
            <h1 className="text-2xl font-semibold tracking-tight">{title}</h1>
            <p className="text-muted-foreground text-sm">{description}</p>
          </div>
          {children}
          <Link to="/login" className="text-muted-foreground hover:text-foreground flex items-center gap-1.5 border-t pt-4 text-sm">
            <ArrowLeft className="size-4" />
            Về màn đăng nhập
          </Link>
        </div>
      </div>
    </div>
  );
}

async function post(path: string, body: unknown): Promise<{ message?: string }> {
  const response = await fetch(`${API_URL}/auth/${path}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  const json = await response.json().catch(() => ({}));
  if (!response.ok) {
    const errors = (json as { errors?: Record<string, string> }).errors;
    throw new Error((errors && Object.values(errors)[0]) || (json as { message?: string }).message || "Không thực hiện được");
  }
  return json as { message?: string };
}

/**
 * Màn quên mật khẩu: nhập tên đăng nhập hoặc email, backend gửi link đặt lại qua email.
 * Câu trả lời luôn như nhau dù tài khoản có hay không, để không dò được tài khoản.
 */
export function ForgotPassword() {
  const [login, setLogin] = useState("");
  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [missing, setMissing] = useState(false);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    // Bỏ trống thì báo MSG01 dưới ô, không gửi yêu cầu
    if (!login.trim()) {
      setMissing(true);
      return;
    }
    setBusy(true);
    try {
      setSent((await post("forgot-password", { login: login.trim() })).message ?? "Đã gửi");
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Shell title="Quên mật khẩu" description="Nhập tên đăng nhập hoặc email. Link đặt lại mật khẩu sẽ được gửi tới email của tài khoản.">
      {sent ? (
        <div className="bg-success-subtle text-success-text flex gap-3 rounded-lg p-4 text-sm">
          <MailCheck className="mt-0.5 size-5 shrink-0" />
          <p>{sent}</p>
        </div>
      ) : (
        <form onSubmit={submit} noValidate className="space-y-4">
          <div className="space-y-2">
            <Label htmlFor="login">Tên đăng nhập hoặc email</Label>
            <Input id="login" autoFocus aria-invalid={missing} value={login} className="h-10" maxLength={254}
              onChange={(e) => { setLogin(e.target.value); setMissing(false); }} />
            {missing ? <p className="text-destructive text-xs">Vui lòng nhập Tên đăng nhập hoặc email</p> : null}
          </div>
          {error ? <p className="text-destructive text-sm">{error}</p> : null}
          <Button type="submit" size="lg" className="h-10 w-full" disabled={busy}>
            {busy ? "Đang gửi…" : "Gửi link đặt lại mật khẩu"}
          </Button>
        </form>
      )}
    </Shell>
  );
}

/** Màn đặt mật khẩu mới từ link trong thư (`/reset-password?token=…`). */
export function ResetPassword() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const token = params.get("token") ?? "";
  // Link trong thư mời tài khoản mới (`&invite=1`) thì ghi "đặt mật khẩu", vì người nhận chưa từng có mật khẩu.
  const invite = params.get("invite") === "1";
  // Link của tài khoản Sở, quản trị mang `&strong=1`: mật khẩu từ 12 ký tự. Máy chủ vẫn kiểm lại.
  const privileged = params.get("strong") === "1";
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);
  const mismatch = confirm.length > 0 && confirm !== password;

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await post("reset-password", { token, newPassword: password });
      setDone(true);
      setTimeout(() => navigate("/login", { replace: true }), 2500);
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Shell
      title={invite ? "Đặt mật khẩu cho tài khoản mới" : "Đặt lại mật khẩu"}
      description={invite
        ? "Chào mừng bạn. Đặt mật khẩu để bắt đầu dùng hệ thống, rồi đăng nhập bằng tên đăng nhập trong thư."
        : "Đặt mật khẩu mới cho tài khoản. Đặt xong, mọi phiên đăng nhập cũ đều bị đăng xuất."}>
      {!token ? (
        <p className="text-destructive text-sm">Link không hợp lệ. <Link to="/forgot-password" className="underline">Yêu cầu link mới</Link>.</p>
      ) : done ? (
        <div className="bg-success-subtle text-success-text flex gap-3 rounded-lg p-4 text-sm">
          <KeyRound className="mt-0.5 size-5 shrink-0" />
          <p>{invite ? "Đã đặt mật khẩu." : "Đã đặt mật khẩu mới."} Đang chuyển về màn đăng nhập…</p>
        </div>
      ) : (
        <form onSubmit={submit} noValidate className="space-y-4">
          <div className="space-y-2">
            <Label htmlFor="new-password">Mật khẩu mới</Label>
            <InputPassword id="new-password" autoFocus autoComplete="new-password" className="h-10"
              value={password} onChange={(e) => setPassword(e.target.value)} />
            <PasswordRules value={password} privileged={privileged} />
          </div>
          <div className="space-y-2">
            <Label htmlFor="confirm-password">Nhập lại mật khẩu mới</Label>
            <InputPassword id="confirm-password" autoComplete="new-password" className="h-10"
              value={confirm} onChange={(e) => setConfirm(e.target.value)} />
            {mismatch ? <p className="text-destructive text-xs">Hai mật khẩu không khớp</p> : null}
          </div>
          {error ? <p className="text-destructive text-sm">{error}</p> : null}
          <Button type="submit" size="lg" className="h-10 w-full" disabled={busy || !passwordOk(password, privileged) || password !== confirm}>
            {busy ? "Đang lưu…" : invite ? "Đặt mật khẩu" : "Đặt mật khẩu mới"}
          </Button>
        </form>
      )}
    </Shell>
  );
}
