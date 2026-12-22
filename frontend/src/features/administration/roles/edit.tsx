import { swallow } from "@/shared/lib/swallow";
import { isRecordMissing, RecordNotFound } from "@/shared/components/views/record-not-found";
import { useState } from "react";
import { useCan } from "@refinedev/core";
import { useForm } from "@refinedev/react-hook-form";
import { useNavigate } from "react-router";

import {
  EditView,
  EditViewHeader,
} from "@/shared/components/views/edit-view";
import { Button } from "@/shared/ui/button";
import { Input } from "@/shared/ui/input";
import { maxLengthOf, mergeRules, textRules } from "@/shared/lib/field-rules";
import { notBlank } from "@/features/administration/not-blank";
import { Textarea } from "@/shared/ui/textarea";
import { Alert, AlertDescription, AlertTitle } from "@/shared/ui/alert";
import { Badge } from "@/shared/ui/badge";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/shared/ui/card";
import {
  Tabs,
  TabsContent,
  TabsList,
  TabsTrigger,
} from "@/shared/components/tabs/tabs";
import { ShieldIcon } from "lucide-react";
import {
  Form,
  FormControl,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/shared/ui/form";
import { PermissionMatrix, type PermissionRef } from "@/features/administration/roles/permission-matrix";
import { RoleDataScopes } from "@/features/administration/roles/data-scopes";
import { USER_TYPE_LABELS } from "@/domains/user/types";
import type { UserType } from "@/domains/portal/types";

/** Một cặp nhãn và giá trị chỉ đọc, cùng dạng với các trang xem. */
function Field({
  label,
  children,
}: {
  label: string;
  children: React.ReactNode;
}) {
  return (
    <div className="flex flex-col gap-1">
      <span className="text-muted-foreground text-xs">{label}</span>
      <div className="text-foreground text-sm font-medium">{children}</div>
    </div>
  );
}

/**
 * Màn sửa vai trò: thông tin vai ở trên, tab quyền và tab phạm vi dữ liệu ở dưới.
 * Thông tin và quyền lưu chung khi bấm Lưu. Phạm vi dữ liệu lưu riêng từng dòng trong hộp thoại (xem
 * `data-scopes.tsx`).
 */
export const RoleEdit = () => {
  const navigate = useNavigate();

  const {
    refineCore: { onFinish, query },
    ...form
  } = useForm({
    refineCoreProps: {},
  });

  const record = query?.data?.data;
  const isSystemRole = record?.systemRole === true;
  /** Khoá quyền của vai Quản trị viên, tránh tự bỏ quyền quản lý vai rồi không ai mở lại được. */
  const locked = record?.code === "ADMIN";

  const grantedCount = form.watch("permissions")?.length ?? 0;

  // Mặc định chỉ ADMIN có `row_level_policies:*`, không có quyền đọc thì ẩn tab Phạm vi dữ liệu.
  const { data: canReadScopes } = useCan({
    resource: "row_level_policies",
    action: "list",
  });
  const mayReadScopes = canReadScopes?.can ?? false;

  const [tab, setTab] = useState("permissions");

  function onSubmit(values: Record<string, unknown>) {
    const permissions = Array.isArray(values.permissions)
      ? (values.permissions as PermissionRef[]).map((p) => ({ id: p.id }))
      : values.permissions;

    // API không cho đổi mã của vai hệ thống nên không gửi mã lên.
    const { code, ...rest } = values as Record<string, unknown>;
    // Loại vai không đổi sau khi tạo nên không gửi.
    delete rest.roleType;
    const payload = isSystemRole
      ? { ...rest, permissions }
      : { ...rest, code, permissions };

    onFinish(payload).catch(swallow);
  }

  if (isRecordMissing(query)) {
    return (
      <EditView>
        <EditViewHeader />
        <RecordNotFound what="vai trò" />
      </EditView>
    );
  }

  return (
    <EditView>
      <EditViewHeader />
      <Form {...form}>
        <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-6">
          {isSystemRole && (
            <Alert>
              <ShieldIcon className="size-4" />
              <AlertTitle>Vai trò hệ thống</AlertTitle>
              <AlertDescription>
                {locked
                  ? "Vai Quản trị viên không đổi mã, không xoá và không sửa quyền được. Dữ liệu nghiệp vụ của trường và Sở chỉ xem, xuất."
                  : "Vai trò này không đổi mã và không xoá được. Quyền vẫn sửa được."}
              </AlertDescription>
            </Alert>
          )}

          {/* Trái: các ô sửa được. Phải: thông tin chỉ đọc. Dưới `lg` thì xếp chồng. */}
          <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_18rem] lg:items-start">
            <Card>
              <CardHeader>
                <CardTitle>Thông tin vai trò</CardTitle>
                <CardDescription>
                  Mã, tên và mô tả của vai trò.
                </CardDescription>
              </CardHeader>
              <CardContent className="grid gap-6 sm:grid-cols-2">
                <FormField
                  control={form.control}
                  name="code"
                  rules={{
                    required: "Vui lòng nhập mã",
                    maxLength: { value: 64, message: "Mã tối đa 64 ký tự" },
                    pattern: {
                      value: /^[A-Z][A-Z0-9_]*$/,
                      message:
                        "Chỉ gồm chữ in hoa, chữ số và gạch dưới, bắt đầu bằng chữ cái",
                    },
                  }}
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>Mã</FormLabel>
                      <FormControl>
                        <Input
                          {...field}
                          value={field.value ?? ""}
                          className="font-mono"
                          maxLength={64}
                          disabled={isSystemRole}
                          onChange={(e) =>
                            field.onChange(e.target.value.toUpperCase())
                          }
                        />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />

                <FormField
                  control={form.control}
                  name="name"
                  rules={mergeRules(textRules("NAME", "Tên"), { required: "Vui lòng nhập tên", validate: notBlank("Vui lòng nhập tên") })}
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>Tên</FormLabel>
                      <FormControl>
                        <Input {...field} value={field.value ?? ""} maxLength={maxLengthOf("NAME")} />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />

                {/* Mô tả dài nên chiếm cả hai cột. */}
                <FormField
                  control={form.control}
                  name="description"
                  rules={textRules("NOTE", "Mô tả")}
                  render={({ field }) => (
                    <FormItem className="sm:col-span-2">
                      <FormLabel>Mô tả</FormLabel>
                      <FormControl>
                        <Textarea
                          {...field}
                          maxLength={maxLengthOf("NOTE")}
                          value={field.value ?? ""}
                          rows={3}
                        />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />
              </CardContent>
            </Card>

            {/* Thông tin chỉ đọc của vai. Bảng `roles` không có trạng thái và ngày tạo, ngày sửa. */}
            <Card>
              <CardHeader>
                <CardTitle className="text-base">Chi tiết</CardTitle>
              </CardHeader>
              <CardContent className="flex flex-col gap-4">
                <Field label="Loại">
                  {isSystemRole ? (
                    <Badge variant="info">Hệ thống</Badge>
                  ) : (
                    <Badge variant="outline">Tuỳ biến</Badge>
                  )}
                </Field>
                <Field label="Dùng cho">
                  {record?.roleType ? USER_TYPE_LABELS[record.roleType as UserType] : <span className="text-muted-foreground">Chưa chọn</span>}
                </Field>
                <Field label="ID vai trò">
                  <span className="tabular-nums">{record?.id ?? "—"}</span>
                </Field>
                {/* Đếm theo ô đang tích trên form, không theo bản ghi đã lưu. */}
                <Field label="Số quyền đã cấp">
                  <span className="tabular-nums">{grantedCount}</span>
                </Field>
              </CardContent>
            </Card>
          </div>

          <Tabs value={tab} onValueChange={setTab}>
            <TabsList>
              <TabsTrigger value="permissions">
                Quyền
                <Badge variant="info" className="ml-2 tabular-nums">
                  {grantedCount}
                </Badge>
              </TabsTrigger>
              {mayReadScopes && (
                <TabsTrigger value="scopes">Phạm vi dữ liệu</TabsTrigger>
              )}
            </TabsList>

            <TabsContent value="permissions">
              <Card>
                <CardHeader>
                  <CardTitle>Vai trò này được làm gì</CardTitle>
                  <CardDescription>
                    {locked
                      ? "Quyền của vai Quản trị viên được khoá, ở đây chỉ xem."
                      : "Mỗi hàng là một chức năng, mỗi cột là một thao tác. Lưu xong là có hiệu lực, người dùng không cần đăng nhập lại."}
                  </CardDescription>
                </CardHeader>
                <CardContent>
                  <FormField
                    control={form.control}
                    name="permissions"
                    render={({ field }) => (
                      <FormItem>
                        <FormControl>
                          <PermissionMatrix
                            value={field.value}
                            onChange={field.onChange}
                            roleType={(record?.roleType as string | undefined) ?? null}
                            readOnly={locked}
                          />
                        </FormControl>
                        <FormMessage />
                      </FormItem>
                    )}
                  />
                </CardContent>
              </Card>
            </TabsContent>

            {mayReadScopes && (
              <TabsContent value="scopes">
                <Card>
                  <CardHeader>
                    <CardTitle>Dữ liệu vai trò này được xem / sửa</CardTitle>
                    <CardDescription>
                      Chỉ một số chức năng đặt được phạm vi dữ liệu. Chức năng
                      chưa đặt thì dùng phạm vi mặc định của nó.
                    </CardDescription>
                  </CardHeader>
                  <CardContent>
                    <RoleDataScopes
                      roleId={record?.id as number | undefined}
                      roleCode={record?.code as string | undefined}
                    />
                  </CardContent>
                </Card>
              </TabsContent>
            )}
          </Tabs>

          {/* Thanh nút dính đáy vì bảng quyền dài. */}
          <div className="bg-card shadow-e2 sticky bottom-3 z-10 flex flex-row-reverse flex-wrap items-center gap-2 rounded-lg border px-4 py-3">
            <Button type="submit" disabled={form.formState.isSubmitting}>
              {form.formState.isSubmitting ? "Đang lưu..." : "Lưu"}
            </Button>
            <Button type="button" variant="outline" onClick={() => navigate(-1)}>
              Huỷ
            </Button>
            {/* Tab phạm vi lưu riêng nên nói rõ nút Lưu không liên quan tới nó. */}
            {tab === "scopes" && (
              <span className="text-muted-foreground me-auto text-sm">
                Nút Lưu chỉ lưu thông tin và quyền. Phạm vi dữ liệu đã được lưu
                riêng.
              </span>
            )}
          </div>
        </form>
      </Form>
    </EditView>
  );
};
