"use client";

import { useEffect, useState } from "react";
import { Link } from "react-router";

import { useLogin, useRefineOptions, useTranslate } from "@refinedev/core";
import {
  ArrowRight,
  FlaskConical,
  LockKeyhole,
  ShieldCheck,
  UserRound,
} from "lucide-react";
import { Button } from "@/shared/ui/button";
import { Input } from "@/shared/ui/input";
import { Label } from "@/shared/ui/label";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from "@/shared/ui/sheet";
import { InputPassword } from "@/shared/components/form/input-password";
import { cn } from "@/shared/lib/utils";
import {
  rememberedSchool,
  SignInSchoolPicker,
  type SignInSchool,
} from "@/shared/components/form/sign-in-school";

/**
 * Đăng nhập nhanh theo vai trò, chỉ có khi chạy dev hoặc build với `VITE_DEMO_LOGIN=true`. Cờ được thay
 * thẳng lúc build nên các mật khẩu bên dưới phải nằm trong nhánh `DEMO_LOGIN ? … : …`, đưa ra ngoài thì
 * chúng lọt vào bản production. Khi chạy thật, backend khoá các tài khoản này bằng `DemoAccountGuard`.
 */
const DEMO_LOGIN =
  import.meta.env.DEV || import.meta.env.VITE_DEMO_LOGIN === "true";

type DemoAccount = {
  username: string;
  password: string;
  /** Việc người này làm, không phải mã vai trò. */
  role: string;
};

/** Một hàng của khung: tên trường bên trái, các vai bên phải. Cấp Sở chỉ có một hàng không nhãn. */
type DemoRow = { where?: string; accounts: DemoAccount[] };

type DemoTier = { tier: string; hint: string; tone: string; dot: string; rows: DemoRow[] };

/**
 * Tài khoản thử của riêng máy này, khai ở `VITE_DEMO_ACCOUNTS` trong `frontend/.env.local`, là một mảng JSON
 * `{ "tier": "so" | "school" | "admin", "where"?, "username", "password", "role" }`. Không khai thì dùng bộ
 * tài khoản mẫu bên dưới. Mật khẩu để trống thì bấm vai chỉ điền tên đăng nhập.
 */
type LocalAccount = DemoAccount & { tier: "so" | "school" | "admin"; where?: string };

const LOCAL_ACCOUNTS: LocalAccount[] | null = (() => {
  if (!DEMO_LOGIN) return null;
  const raw = import.meta.env.VITE_DEMO_ACCOUNTS as string | undefined;
  if (!raw) return null;
  try {
    const list = JSON.parse(raw) as LocalAccount[];
    return Array.isArray(list) && list.length ? list : null;
  } catch {
    console.warn("VITE_DEMO_ACCOUNTS không phải JSON hợp lệ — dùng tài khoản mẫu");
    return null;
  }
})();

const SO_STYLE = { tier: "Sở GD&ĐT", hint: "đọc toàn thành phố", tone: "text-destructive", dot: "bg-destructive" };
const SCHOOL_STYLE = { tier: "Trường", hint: "cán bộ lập · lãnh đạo duyệt", tone: "text-gold-600", dot: "bg-gold-500" };

/** Dựng các cấp của khung từ danh sách của máy: Sở một hàng, mỗi trường một hàng. */
function tiersOf(list: LocalAccount[]): DemoTier[] {
  const so = list.filter((a) => a.tier === "so");
  const schools = new Map<string, DemoAccount[]>();
  for (const a of list.filter((x) => x.tier === "school")) {
    const key = a.where ?? "Trường";
    schools.set(key, [...(schools.get(key) ?? []), a]);
  }
  return [
    ...(so.length ? [{ ...SO_STYLE, rows: [{ accounts: so }] }] : []),
    ...(schools.size ? [{ ...SCHOOL_STYLE, rows: [...schools].map(([where, accounts]) => ({ where, accounts })) }] : []),
  ];
}

const DEMO_TIERS: DemoTier[] = !DEMO_LOGIN
  ? []
  : LOCAL_ACCOUNTS
  ? tiersOf(LOCAL_ACCOUNTS)
  : [
      {
        tier: "Sở GD&ĐT",
        hint: "đọc toàn thành phố",
        tone: "text-destructive",
        dot: "bg-destructive",
        rows: [
          {
            accounts: [
              {
                username: "so.lanhdao",
                password: "Demo@123",
                role: "Lãnh đạo",
              },
              {
                username: "so.chuyenvien",
                password: "Demo@123",
                role: "Chuyên viên",
              },
            ],
          },
        ],
      },
      {
        // Xếp theo trường để các vai của cùng một trường nằm cạnh nhau, tiện đổi vai khi thử luồng duyệt.
        tier: "Trường",
        hint: "cán bộ lập · lãnh đạo duyệt",
        tone: "text-gold-600",
        dot: "bg-gold-500",
        rows: [
          {
            where: "THCS Bình An",
            accounts: [
              // Hai cán bộ, mỗi người một cơ sở, để thử phạm vi theo cơ sở.
              { username: "thcs.canbo", password: "Demo@123", role: "CB CS chính" },
              { username: "thcs.canbo2", password: "Demo@123", role: "CB CS phụ" },
              {
                username: "thcs.hieutruong",
                password: "Demo@123",
                role: "Hiệu trưởng",
              },
            ],
          },
          {
            where: "THCS Đặng Tấn Tài",
            accounts: [
              { username: "thcs2.canbo", password: "Demo@123", role: "Cán bộ" },
              {
                username: "thcs2.hieutruong",
                password: "Demo@123",
                role: "Hiệu trưởng",
              },
            ],
          },
          {
            where: "THPT An Lạc",
            accounts: [
              { username: "thpt.canbo", password: "Demo@123", role: "Cán bộ" },
              {
                username: "thpt.hieutruong",
                password: "Demo@123",
                role: "Hiệu trưởng",
              },
            ],
          },
        ],
      },
    ];

/** Quản trị viên đứng riêng ở cuối khung. */
const DEMO_ADMIN: DemoAccount | null = !DEMO_LOGIN
  ? null
  : LOCAL_ACCOUNTS
  ? LOCAL_ACCOUNTS.find((a) => a.tier === "admin") ?? null
  : { username: "admin", password: "Admin@123", role: "Quản trị viên hệ thống" };

// Điền sẵn cán bộ thiết bị của trường đầu tiên, ưu tiên tài khoản đã khai mật khẩu.
const LOCAL_FIRST = LOCAL_ACCOUNTS?.find((a) => a.tier === "school" && a.password)
  ?? LOCAL_ACCOUNTS?.find((a) => a.tier === "school") ?? null;
const DEV_CREDENTIALS = !DEMO_LOGIN
  ? { username: "", password: "" }
  : LOCAL_FIRST
  ? { username: LOCAL_FIRST.username, password: LOCAL_FIRST.password }
  : LOCAL_ACCOUNTS
  ? { username: "", password: "" }
  : { username: "thcs.canbo", password: "Demo@123" };

/** Số giây phải chờ trước khi gửi lại mã, cùng RESEND_AFTER ở backend (R3 HT-01 4a). */
const RESEND_WAIT = 60;

/**
 * Tên đăng nhập gửi lên máy chủ. Đã chọn đơn vị thì luôn ghép tiền tố của đơn vị đó, kể cả khi người dùng gõ
 * có dấu chấm, để không đăng nhập được tài khoản của trường khác. Gõ sẵn đủ `<tiền tố>.` thì không ghép lần nữa.
 */
function fullUsername(raw: string, school: SignInSchool | null): string {
  const typed = raw.trim();
  if (!school) return typed;
  const prefix = `${school.prefix}.`;
  return typed.toLowerCase().startsWith(prefix.toLowerCase()) ? typed : `${prefix}${typed}`;
}

/** Màn đăng nhập chung cho mọi loại tài khoản (Sở, trường, quản trị). Đăng nhập xong thì vào cổng của loại đó. */
export const SignInForm = () => {
  const initial = DEV_CREDENTIALS;
  const [username, setUsername] = useState(initial.username);
  // Người trong trường chọn trường rồi chỉ gõ phần sau của tài khoản (`<mã trường>.<mã cán bộ>`).
  const [school, setSchool] = useState<SignInSchool | null>(() => rememberedSchool());
  const [password, setPassword] = useState(initial.password);
  const [code, setCode] = useState("");
  const [needCode, setNeedCode] = useState(false);
  // Câu backend trả về khi cần mã xác thực.
  const [codeHint, setCodeHint] = useState<string | null>(null);
  // Thời điểm được gửi lại mã và đồng hồ đếm ngược trên nút Gửi lại mã
  const [resendAt, setResendAt] = useState(0);
  const [now, setNow] = useState(() => Date.now());
  const resendLeft = Math.max(0, Math.ceil((resendAt - now) / 1000));
  useEffect(() => {
    if (resendAt <= Date.now()) return;
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, [resendAt]);
  const codeSent = (message: string | null | undefined) => {
    setCodeHint(message ?? null);
    const at = Date.now();
    setNow(at);
    setResendAt(at + RESEND_WAIT * 1000);
  };
  // Lỗi bỏ trống từng ô (MSG01), hiện dưới ô
  const [errors, setErrors] = useState<{ username?: string; password?: string; code?: string }>({});

  const { title } = useRefineOptions();
  const { mutate: login, isPending } = useLogin();
  const t = useTranslate();

  const usernameLabel = school
    ? "Tài khoản"
    : t("pages.login.fields.usernameOrEmail", "Username or email");
  const passwordLabel = t("pages.login.fields.password", "Password");

  const handleSignIn = (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const missing = {
      username: username.trim() ? undefined : `Vui lòng nhập ${usernameLabel}`,
      password: password ? undefined : `Vui lòng nhập ${passwordLabel}`,
      code: !needCode
        ? undefined
        : !code
          ? "Vui lòng nhập Mã xác thực"
          : code.length < 6
            ? "Mã xác thực không đúng"
            : undefined,
    };
    setErrors(missing);
    if (missing.username || missing.password || missing.code) return;
    login(
      { username: fullUsername(username, school), password, code: needCode ? code : undefined },
      {
        onSuccess: (data) => {
          if (!data.success && data.error?.name === "MfaRequired") {
            setNeedCode(true);
            codeSent(data.error.message);
          }
        },
      }
    );
  };

  /** Gửi lại mã qua email: đăng nhập lại không kèm mã để backend gửi mã mới (cách nhau tối thiểu 60 giây). */
  const resendCode = () => {
    setCode("");
    login(
      { username: fullUsername(username, school), password },
      {
        onSuccess: (data) => {
          if (!data.success && data.error?.name === "MfaRequired")
            codeSent(data.error.message);
        },
      }
    );
  };

  /**
   * Bấm một vai là đăng nhập luôn. Gửi thẳng giá trị của tài khoản, không đọc state, vì `setUsername` chưa
   * có hiệu lực trong lần vẽ này.
   */
  const signInAs = (account: DemoAccount) => {
    setUsername(account.username);
    setPassword(account.password);
    setCode("");
    setNeedCode(false);
    setCodeHint(null);
    setErrors({});
    // Tài khoản chưa khai mật khẩu thì chỉ điền tên, chờ người dùng gõ mật khẩu.
    if (!account.password) {
      document.getElementById("password")?.focus();
      return;
    }
    login({ username: account.username, password: account.password });
  };

  return (
    <div
      className="relative isolate flex min-h-svh flex-col overflow-hidden text-white"
      style={{
        backgroundImage: "var(--gradient-sidebar)",
        backgroundColor: "var(--sidebar)",
      }}
    >
      <header className="flex items-center gap-3 px-5 py-5 sm:px-10 sm:py-7 lg:hidden">
        {title.icon ? (
          <div className="shadow-e2 flex size-11 items-center justify-center overflow-hidden rounded-xl bg-white p-1 [&>img]:size-full">
            {title.icon}
          </div>
        ) : null}
        <div className="leading-tight">
          <p className="text-sm font-semibold sm:text-[0.9375rem]">
            Sở Giáo dục và Đào tạo
          </p>
          <p className="text-xs text-white/70">Thành phố Hồ Chí Minh</p>
        </div>
      </header>

      {/* Màn rộng: bên trái là đơn vị và tên hệ thống, bên phải là khung đăng nhập. Màn hẹp chỉ có khung đăng
          nhập. */}
      <main className="grid w-full flex-1 items-center gap-12 px-4 pb-10 lg:grid-cols-[minmax(0,1fr)_28rem] lg:gap-16 lg:px-[7vw] lg:py-12">
        <section className="hidden space-y-12 lg:block lg:-mt-24">
          <div className="flex items-center gap-5">
            {title.icon ? (
              <div className="flex size-28 shrink-0 items-center justify-center overflow-hidden rounded-full bg-white p-1.5 shadow-[0_12px_30px_-10px_rgb(0_0_0/.5)] ring-4 ring-white/15 [&>img]:size-full">
                {title.icon}
              </div>
            ) : null}
            <div className="leading-tight">
              <p className="text-2xl font-semibold xl:text-3xl">Sở Giáo dục và Đào tạo</p>
              <p className="mt-1 text-lg text-white/70 xl:text-xl">Thành phố Hồ Chí Minh</p>
            </div>
          </div>
          <h2 className="max-w-[16ch] text-5xl leading-[1.08] font-bold tracking-tight xl:text-7xl">
            Hệ thống quản lý cơ sở vật chất và thiết bị trường học
          </h2>
        </section>

        <div className="mx-auto w-full max-w-[28rem]">
          <div className="bg-card text-card-foreground space-y-6 rounded-3xl p-7 shadow-[0_30px_70px_-20px_rgb(0_0_0/.55)] sm:p-9">
            <div className="space-y-1">
              <h1 className="flex items-center gap-2 text-2xl font-semibold tracking-tight">
                Đăng nhập
              </h1>
              <p className="text-muted-foreground text-sm">{title.text}</p>
            </div>

            <form onSubmit={handleSignIn} noValidate className="space-y-4">
              <div className="space-y-2">
                <Label>Đơn vị</Label>
                <SignInSchoolPicker value={school} onChange={setSchool} />
              </div>

              <div className="space-y-2">
                <Label htmlFor="username">{usernameLabel}</Label>
                <div className="relative flex">
                  {/* Tiền tố của trường đã chọn đứng trước ô, người dùng chỉ gõ mã của mình. */}
                  {school ? (
                    <span
                      className="bg-muted text-muted-foreground flex h-11 max-w-[55%] shrink-0 items-center truncate rounded-s-full border border-e-0 ps-4 pe-2 text-sm"
                      title={`${school.prefix}.`}
                    >
                      {school.prefix}.
                    </span>
                  ) : null}
                  <UserRound
                    className={cn(
                      "text-muted-foreground pointer-events-none absolute top-1/2 left-3.5 z-10 size-4 -translate-y-1/2",
                      school && "hidden"
                    )}
                  />
                  <Input
                    id="username"
                    name="username"
                    type="text"
                    autoComplete="username"
                    autoFocus
                    maxLength={254}
                    aria-invalid={!!errors.username}
                    className={cn("h-11 rounded-full", school ? "rounded-s-none" : "pl-10")}
                    placeholder={school ? "Mã cán bộ, vd. cb0001" : undefined}
                    value={username}
                    onChange={(e) => {
                      setUsername(e.target.value);
                      setErrors((x) => ({ ...x, username: undefined }));
                    }}
                  />
                </div>
                {errors.username ? <p className="text-destructive text-xs">{errors.username}</p> : null}
              </div>

              <div className="space-y-2">
                <Label htmlFor="password">{passwordLabel}</Label>
                <div className="relative">
                  <LockKeyhole className="text-muted-foreground pointer-events-none absolute top-1/2 left-3.5 z-10 size-4 -translate-y-1/2" />
                  <InputPassword
                    id="password"
                    name="password"
                    autoComplete="current-password"
                    maxLength={128}
                    aria-invalid={!!errors.password}
                    className="h-11 rounded-full pl-10"
                    value={password}
                    onChange={(e) => {
                      setPassword(e.target.value);
                      setErrors((x) => ({ ...x, password: undefined }));
                    }}
                  />
                </div>
                {errors.password ? <p className="text-destructive text-xs">{errors.password}</p> : null}
                <div className="flex justify-end">
                  <Link to="/forgot-password" className="text-primary text-xs font-medium hover:underline">
                    Quên mật khẩu?
                  </Link>
                </div>
              </div>

              {needCode ? (
                <div className="space-y-2">
                  <Label htmlFor="code">Mã xác thực (6 số)</Label>
                  <Input
                    id="code"
                    name="code"
                    inputMode="numeric"
                    autoComplete="one-time-code"
                    autoFocus
                    maxLength={6}
                    aria-invalid={!!errors.code}
                    className="h-11 rounded-full text-center text-lg tracking-[0.5em]"
                    value={code}
                    onChange={(e) => {
                      setCode(e.target.value.replace(/\D/g, ""));
                      setErrors((x) => ({ ...x, code: undefined }));
                    }}
                  />
                  {errors.code ? <p className="text-destructive text-xs">{errors.code}</p> : null}
                  <p className="text-muted-foreground text-xs">
                    {codeHint ??
                      "Nhập mã 6 số vừa gửi tới email của bạn."}
                  </p>
                  <button
                    type="button"
                    onClick={resendCode}
                    disabled={isPending || resendLeft > 0}
                    className="text-primary text-xs font-medium hover:underline disabled:text-muted-foreground disabled:no-underline"
                  >
                    {resendLeft > 0 ? `Gửi lại mã (còn ${resendLeft} giây)` : "Gửi lại mã"}
                  </button>
                </div>
              ) : null}

              <Button
                type="submit"
                size="lg"
                className="mt-2 h-11 w-full text-sm font-semibold"
                disabled={isPending}
              >
                {isPending
                  ? t("pages.login.signingIn", "Signing in…")
                  : t("pages.login.buttons.submit", "Sign in")}
                {!isPending ? <ArrowRight /> : null}
              </Button>
            </form>

            <p className="text-muted-foreground border-t pt-4 text-xs text-pretty">
              {t(
                "pages.login.noAccount",
                "Accounts are created by an administrator. Contact yours if you cannot sign in."
              )}
            </p>
          </div>

          {/* Đăng nhập nhanh theo vai trò, chỉ khi `DEMO_LOGIN`. */}
          {DEMO_LOGIN ? (
            <Sheet>
              <SheetTrigger asChild>
                <button
                  type="button"
                  className="mx-auto mt-5 flex items-center gap-2 rounded-full bg-white/10 px-4 py-2 text-xs font-medium text-white/90 ring-1 ring-white/25 backdrop-blur transition-colors hover:bg-white/20"
                >
                  <FlaskConical className="size-3.5" />
                  Vào bằng môi trường thử nghiệm
                </button>
              </SheetTrigger>
              <SheetContent side="right" className="w-full gap-0 sm:max-w-md" aria-describedby={undefined}>
                <SheetHeader className="border-b">
                  <SheetTitle className="flex items-center gap-2">
                    <FlaskConical className="text-warning-text size-4" />
                    Vào bằng môi trường thử nghiệm
                  </SheetTitle>
                </SheetHeader>

                <div className="flex-1 space-y-6 overflow-y-auto p-4">
                  {/* Các trường đứng đầu vì hay đổi vai trong cùng một trường. */}
                  {[...DEMO_TIERS].reverse().map((group) => (
                    <section key={group.tier} className="space-y-2.5">
                      <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-0.5">
                        <p
                          className={cn(
                            "flex items-center gap-2 text-sm font-semibold",
                            group.tone
                          )}
                        >
                          <span
                            className={cn("size-2 rounded-full", group.dot)}
                          />
                          {group.tier}
                        </p>
                        <p className="text-muted-foreground text-xs">
                          {group.hint}
                        </p>
                      </div>
                      {group.rows.map((row) => (
                        <div
                          key={row.where ?? group.tier}
                          className="flex items-center gap-2"
                        >
                          {row.where ? (
                            <span
                              className="w-36 shrink-0 truncate text-sm"
                              title={row.where}
                            >
                              {row.where}
                            </span>
                          ) : null}
                          <div className="flex flex-1 gap-2">
                            {row.accounts.map((a) => (
                              <Button
                                key={a.username}
                                type="button"
                                variant="outline"
                                size="sm"
                                disabled={isPending}
                                onClick={() => signInAs(a)}
                                className="h-9 flex-1 px-2 text-xs"
                                title={`${a.username} / ${a.password}`}
                              >
                                {a.role}
                              </Button>
                            ))}
                          </div>
                        </div>
                      ))}
                    </section>
                  ))}

                  {DEMO_ADMIN ? (
                    <section className="space-y-2.5">
                      <p className="text-muted-foreground flex items-center gap-2 text-sm font-semibold">
                        <span className="bg-muted-foreground size-2 rounded-full" />
                        Hệ thống
                      </p>
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        disabled={isPending}
                        onClick={() => signInAs(DEMO_ADMIN)}
                        className="h-9 w-full text-xs"
                        title={`${DEMO_ADMIN.username} / ${DEMO_ADMIN.password}`}
                      >
                        <ShieldCheck />
                        {DEMO_ADMIN.role}
                      </Button>
                    </section>
                  ) : null}
                </div>
              </SheetContent>
            </Sheet>
          ) : null}
        </div>
      </main>

      <footer className="px-5 pb-5 text-center text-xs text-white/55 sm:px-10">
        © {new Date().getFullYear()} Sở Giáo dục và Đào tạo Thành phố Hồ Chí
        Minh
      </footer>
    </div>
  );
};

SignInForm.displayName = "SignInForm";
