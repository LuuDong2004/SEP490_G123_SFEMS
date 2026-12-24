import type { Control } from "react-hook-form";

import { Checkbox } from "@/shared/ui/checkbox";
import { FormControl, FormField, FormItem, FormLabel, FormMessage } from "@/shared/ui/form";
import { FormHint } from "@/shared/components/form/help-hint";
import { TextareaField, TextField } from "@/shared/components/form/simple-fields";
import type { UserProfile } from "@/domains/user/types";

/** Nhóm loại tài khoản theo phần thông tin riêng: quản trị, cơ quan, trường. */
export type ProfileKind = "system" | "agency" | "school";

/* eslint-disable @typescript-eslint/no-explicit-any */

/** `control` của form tạo hoặc form sửa. */
export type AnyControl = Control<any>;

/**
 * Ô riêng theo loại tài khoản: chức danh (mọi loại), điện thoại cơ quan (Sở), quản trị cấp cao, IP được đăng nhập,
 * ghi chú (quản trị). Chức vụ không nhập mà suy từ vai.
 */
export function ProfileFields({ control, kind }: { control: AnyControl; kind: ProfileKind }) {
  return (
    <div className="grid items-start gap-x-4 gap-y-5 @2xl:grid-cols-2">
      <TextField control={control} name="profile.jobTitle" label="Chức danh" rule="SHORT_TEXT" max={100} min={2}
        placeholder={kind === "school" ? "Cán bộ thiết bị, phó hiệu trưởng…" : "Chuyên viên phòng Kế hoạch – Tài chính…"} />
      {kind === "agency" ? (
        <TextField control={control} name="profile.workPhone" label="Điện thoại cơ quan" rule="PHONE" />
      ) : null}
      {kind === "system" ? (
        <>
          <FormField
            control={control}
            name="profile.superAdmin"
            render={({ field }) => (
              <FormItem className="@2xl:col-span-2">
                <div className="flex items-center gap-2">
                  <FormControl>
                    <Checkbox checked={field.value === true} onCheckedChange={(v) => field.onChange(v === true)} />
                  </FormControl>
                  <FormLabel className="font-normal">Quản trị cấp cao</FormLabel>
                </div>
                <FormHint>Quản lý được tài khoản quản trị khác. Chỉ quản trị cấp cao đổi được ô này.</FormHint>
                <FormMessage />
              </FormItem>
            )}
          />
          <TextareaField control={control} name="profile.allowedIps" label="IP được đăng nhập" rule="LONG_TEXT" max={1000}
            rules={{ validate: { ips: allowedIpsError } }}
            className="@2xl:col-span-2" placeholder="10.0.0.5, 192.168.1.0/24"
            description="Để trống = theo danh sách chung. Chỉ quản trị cấp cao đổi được." />
          <TextareaField control={control} name="profile.note" label="Ghi chú" rule="NOTE" className="@2xl:col-span-2" />
        </>
      ) : null}
    </div>
  );
}

const IPV4 = /^(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(\.(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)){3}$/;
// IPv6 chỉ kiểm ký tự, cú pháp đầy đủ do backend kiểm.
const IPV6 = /^[0-9a-f:.]+$/i;

/**
 * Kiểm IP được đăng nhập, cùng luật với backend `UserService.checkAllowedIps`:
 * mỗi mục là IP hoặc dải IP, IPv4 từ /8, IPv6 từ /16, tối đa 50 mục.
 */
function allowedIpsError(value: unknown): true | string {
  const items = String(value ?? "").split(/[,;\s]+/).filter(Boolean);
  if (items.length > 50) return "Tối đa 50 IP / dải IP";
  for (const item of items) {
    const [ip, prefix, extra] = item.split("/");
    const v6 = ip.includes(":");
    if (extra !== undefined || !(v6 ? IPV6.test(ip) : IPV4.test(ip))) return `IP không hợp lệ: ${item}`;
    if (prefix === undefined) continue;
    const bits = /^\d{1,3}$/.test(prefix) ? Number(prefix) : Number.NaN;
    if (Number.isNaN(bits) || bits > (v6 ? 128 : 32)) return `IP không hợp lệ: ${item}`;
    if (bits < (v6 ? 16 : 8)) return `Dải IP quá rộng: ${item} (tối thiểu /${v6 ? 16 : 8})`;
  }
  return true;
}

/** Chỉ gửi ô thuộc loại tài khoản, backend báo lỗi ô của loại khác. */
export function profilePayload(kind: ProfileKind, profile: Partial<UserProfile> | null | undefined) {
  const p = profile ?? {};
  const text = (v: unknown) => (v == null ? undefined : String(v));
  if (kind === "system") {
    return {
      jobTitle: text(p.jobTitle),
      note: text(p.note),
      superAdmin: p.superAdmin == null ? undefined : p.superAdmin === true,
      allowedIps: text(p.allowedIps),
    };
  }
  if (kind === "agency") return { jobTitle: text(p.jobTitle), workPhone: text(p.workPhone) };
  return { jobTitle: text(p.jobTitle) };
}
