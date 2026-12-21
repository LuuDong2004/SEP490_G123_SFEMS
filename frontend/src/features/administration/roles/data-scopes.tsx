import { swallow } from "@/shared/lib/swallow";
import { useEffect, useState, type CSSProperties } from "react";
import { useCan, useList } from "@refinedev/core";
import { useForm } from "@refinedev/react-hook-form";
import { Plus, TriangleAlert } from "lucide-react";

import { Alert, AlertDescription } from "@/shared/ui/alert";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog";
import { Skeleton } from "@/shared/ui/skeleton";
import { useSidebar } from "@/shared/ui/sidebar";
import { DeleteButton } from "@/shared/components/buttons/delete";
import {
  SHELL_SIDEBAR_WIDTH,
  SHELL_SIDEBAR_WIDTH_ICON,
} from "@/shared/components/layout/layout";
import { cn } from "@/shared/lib/utils";
import { humanizeResource } from "@/domains/permission/types";
import { PolicyForm, type PolicyFormValues } from "@/features/administration/row-level-policies/policy-form";
import { DEFAULT_POLICY, normalize } from "@/features/administration/row-level-policies/policy-values";
import { readCondition } from "@/domains/row-level-policy/read-condition";
import { useManagedResources } from "@/features/administration/row-level-policies/use-managed-resources";
import { EMPTY_SCOPE, actionLabel, type RowLevelPolicy } from "@/domains/row-level-policy/types";

/**
 * Phạm vi dữ liệu của một vai, hiện ngay trên màn vai trò.
 * Mỗi phạm vi là một dòng `row_level_policies`, lưu ngay khi gửi hộp thoại, không lưu chung với form vai trò.
 * Ở đây chỉ có loại `SCOPE`, vì `FILTER` không gắn với vai nào.
 */

const POLICY_RESOURCE = "row_level_policies";

type RoleDataScopesProps = {
  /** Không có ở màn tạo vì vai chưa tồn tại. */
  roleId: number | undefined;
  roleCode: string | undefined;
  /** Màn xem: chỉ liệt kê, không có nút sửa. */
  readOnly?: boolean;
};

export function RoleDataScopes({
  roleId,
  roleCode,
  readOnly,
}: RoleDataScopesProps) {
  // Mặc định chỉ ADMIN có `row_level_policies:*`. Giao diện chỉ ẩn nút, API vẫn kiểm lại.
  const { data: canWrite } = useCan({
    resource: POLICY_RESOURCE,
    action: "create",
  });
  const mayWrite = !readOnly && (canWrite?.can ?? false);

  const resources = useManagedResources();

  const {
    result,
    query: { isLoading, refetch },
  } = useList<RowLevelPolicy>({
    resource: POLICY_RESOURCE,
    // Một vai có ít phạm vi nên lấy hết trong một trang.
    pagination: { pageSize: 200 },
    sorters: [
      { field: "resource", order: "asc" },
      { field: "action", order: "asc" },
    ],
    filters: roleId
      ? [{ field: "role.id", operator: "eq", value: roleId }]
      : [],
    queryOptions: { enabled: Boolean(roleId) },
  });

  /** Hộp thoại đang mở: `null` là không mở, `{ id: undefined }` là thêm mới, `{ id }` là sửa. */
  const [editing, setEditing] = useState<{ id?: number } | null>(null);

  if (!roleId) {
    return (
      <Alert>
        <AlertDescription>
          Hãy tạo vai trò trước. Tạo xong, bạn thêm phạm vi dữ liệu ở màn sửa
          vai trò.
        </AlertDescription>
      </Alert>
    );
  }

  const policies = result?.data ?? [];

  // Nhóm theo tài nguyên.
  const groups = new Map<string, RowLevelPolicy[]>();
  for (const policy of policies) {
    const bucket = groups.get(policy.resource);
    if (bucket) bucket.push(policy);
    else groups.set(policy.resource, [policy]);
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <p className="text-muted-foreground max-w-3xl text-sm">
          Phạm vi dữ liệu cho biết vai trò này xem và sửa được{" "}
          <b>những dữ liệu nào</b>. Mỗi phạm vi được lưu ngay khi bạn bấm Lưu
          trong hộp thoại của nó.
        </p>
        {mayWrite && (
          <Button
            // Nút nằm trong form vai trò nên phải ghi rõ type, nếu không sẽ thành nút submit.
            type="button"
            onClick={() => setEditing({})}
            className="shrink-0"
          >
            <Plus className="mr-2 size-4" />
            Thêm phạm vi dữ liệu
          </Button>
        )}
      </div>

      {isLoading ? (
        <div className="space-y-2">
          <Skeleton className="h-16 w-full" />
          <Skeleton className="h-16 w-full" />
        </div>
      ) : policies.length === 0 ? (
        <Alert>
          <AlertDescription>
            Vai trò này chưa có phạm vi dữ liệu riêng. Tuỳ từng chức năng, vai
            trò sẽ thấy tất cả hoặc không thấy gì. Xem bảng ở màn Phạm vi dữ
            liệu để biết.
          </AlertDescription>
        </Alert>
      ) : (
        <div className="flex flex-col gap-5">
          {[...groups.entries()].map(([resource, rows]) => (
            <div key={resource} className="flex flex-col gap-2">
              <span className="text-sm font-medium" title={resource}>{humanizeResource(resource)}</span>
              <div className="divide-y rounded-md border">
                {rows.map((policy) => (
                  <div
                    key={policy.id}
                    className="flex flex-wrap items-start justify-between gap-3 p-3"
                  >
                    <div className="flex min-w-0 flex-col gap-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-medium">{policy.name}</span>
                        <Badge variant="outline">{actionLabel(policy.action)}</Badge>
                        {!policy.enabled && (
                          <Badge variant="outline" className="text-[0.625rem]">
                            Tắt
                          </Badge>
                        )}
                        {policy.policyGroup && (
                          <span className="text-muted-foreground text-xs">
                            {policy.policyGroup}
                          </span>
                        )}
                      </div>
                      <span className="text-muted-foreground text-sm">
                        Điều kiện: {readCondition(policy.scope)}
                      </span>
                      {policy.action === "write" && (
                        <span className="text-muted-foreground text-sm">
                          Sau khi lưu,{" "}
                          {policy.checkScope
                            ? readCondition(policy.checkScope)
                            : "dữ liệu vẫn phải thoả cùng điều kiện"}
                          .
                        </span>
                      )}
                      {/* Lý do phạm vi bị vô hiệu, hiện ngay cạnh dòng đó. */}
                      {policy.invalidReason && (
                        <span className="text-destructive flex items-start gap-1 text-sm">
                          <TriangleAlert className="mt-0.5 size-4 shrink-0" />
                          Đã bị tắt vì điều kiện không còn hợp lệ:{" "}
                          {policy.invalidReason}
                        </span>
                      )}
                    </div>

                    {mayWrite && (
                      <div className="flex shrink-0 gap-2">
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => setEditing({ id: policy.id })}
                        >
                          Sửa
                        </Button>
                        <DeleteButton
                          type="button"
                          resource={POLICY_RESOURCE}
                          recordItemId={policy.id}
                          size="sm"
                          accessControl={{ hideIfUnauthorized: true }}
                        />
                      </div>
                    )}
                  </div>
                ))}
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Có key và chỉ gắn khi mở, để chuyển sang phạm vi khác thì form bắt đầu lại từ đầu. */}
      {editing && (
        <PolicyDialog
          key={editing.id ?? "create"}
          roleId={roleId}
          roleCode={roleCode}
          policyId={editing.id}
          resources={resources}
          onClose={() => setEditing(null)}
          onSaved={() => {
            setEditing(null);
            void refetch();
          }}
        />
      )}
    </div>
  );
}

type PolicyDialogProps = {
  roleId: number;
  roleCode: string | undefined;
  /** Không có khi thêm mới. */
  policyId?: number;
  resources: string[];
  onClose: () => void;
  onSaved: () => void;
};

/**
 * Hộp thoại sửa một phạm vi, ghi qua `row_level_policies` nên lỗi 422 của điều kiện hiện đúng chỗ.
 * `DialogContent` được portal ra ngoài nên form này không lồng trong form vai trò về mặt DOM.
 */
function PolicyDialog({
  roleId,
  roleCode,
  policyId,
  resources,
  onClose,
  onSaved,
}: PolicyDialogProps) {
  const isEdit = policyId !== undefined;

  const inset = useShellInset();

  /** Phải khai kiểu vì `useForm` lấy kiểu của form từ `defaultValues`. */
  const defaults: PolicyFormValues = {
    ...DEFAULT_POLICY,
    kind: "SCOPE",
    role: { id: roleId },
  };

  const {
    refineCore: { onFinish, query },
    ...form
  } = useForm({
    refineCoreProps: {
      resource: POLICY_RESOURCE,
      action: isEdit ? "edit" : "create",
      id: policyId,
      // Lưu xong ở lại màn vai trò. Mặc định Refine sẽ chuyển sang danh sách chính sách.
      redirect: false,
      onMutationSuccess: () => onSaved(),
    },
    defaultValues: defaults,
  });

  const policy = query?.data?.data as RowLevelPolicy | undefined;

  /**
   * Đã đổ bản ghi vào form chưa. Chỉ vẽ form sau khi có dữ liệu,
   * vì `Select` của Radix nhận giá trị sau khi gắn sẽ hiện chữ gợi ý thay cho nhãn (xem
   * `row-level-policies/edit.tsx`).
   */
  const [hydrated, setHydrated] = useState(!isEdit);

  const { reset } = form;
  useEffect(() => {
    if (!policy) return;
    reset(
      {
        kind: policy.kind,
        role: { id: policy.role?.id ?? roleId },
        resource: policy.resource,
        action: policy.action,
        name: policy.name,
        policyGroup: policy.policyGroup ?? "",
        description: policy.description ?? "",
        scope: policy.scope ?? EMPTY_SCOPE,
        // Giữ null: null là "dùng điều kiện ở trên", khác với cây rỗng.
        checkScope: policy.checkScope ?? null,
        enabled: policy.enabled,
      },
      { keepDirtyValues: true }
    );
    setHydrated(true);
  }, [policy, reset, roleId]);

  function onSubmit(values: PolicyFormValues) {
    onFinish(normalize(values)).catch(swallow);
  }

  return (
    <Dialog open onOpenChange={(next) => !next && onClose()}>
      <DialogContent size="auto"
        // Độ rộng thanh bên, để hộp thoại bắt đầu đúng chỗ cột nội dung (xem `useShellInset`).
        style={{ "--shell-inset": inset } as CSSProperties}
        className={cn(
          "flex flex-col gap-0 overflow-hidden p-0",
          // Hộp thoại rộng bằng cột nội dung vì cây điều kiện thụt lề theo từng cấp.
          "top-4 bottom-4 left-[calc(var(--shell-inset)+1rem)] right-4",
          "w-auto translate-x-0 translate-y-0",
          // Phải ghi cả hai: `tailwind-merge` coi lớp có và không có tiền tố `sm:` là hai nhóm, thiếu thì `sm:max-w-lg`
          // gốc vẫn còn.
          "max-w-none sm:max-w-none"
        )}
      >
        <DialogHeader className="border-b px-6 py-4 pr-12">
          <DialogTitle>
            {isEdit ? "Sửa phạm vi dữ liệu" : "Phạm vi dữ liệu mới"}
          </DialogTitle>
          <DialogDescription>
            Dữ liệu mà {roleCode ?? "vai trò này"} xem và sửa được. Bấm Lưu ở
            đây là lưu ngay, không cần bấm Lưu của vai trò.
          </DialogDescription>
        </DialogHeader>

        {hydrated ? (
          // Cần `min-h-0` để phần thân cuộn được, không đẩy chân hộp ra ngoài.
          <form
            // Hộp thoại nằm ngoài form vai trò về DOM nhưng vẫn ở trong về cây React. Không chặn thì sự kiện submit nổi
            // lên và lưu luôn vai trò.
            onSubmit={(e) => {
              e.stopPropagation();
              void form.handleSubmit(onSubmit)(e);
            }}
            className="flex min-h-0 flex-1 flex-col"
          >
            <div className="flex-1 space-y-6 overflow-y-auto px-6 py-5">
              {policy?.invalidReason && (
                <Alert variant="destructive">
                  <TriangleAlert className="size-4" />
                  <AlertDescription>
                    Phạm vi này đã bị tắt vì điều kiện không còn hợp lệ:{" "}
                    {policy.invalidReason}. Hãy sửa điều kiện rồi bật lại.
                  </AlertDescription>
                </Alert>
              )}

              <PolicyForm
                form={form}
                resources={resources}
                currentRole={
                  roleCode ? { id: roleId, code: roleCode } : { id: roleId, code: "" }
                }
                lockRole
                lockKind
                // Khi sửa không được đổi tài nguyên, API cũng từ chối.
                lockIdentity={isEdit}
              />
            </div>

            {/* Chân hộp nằm ngoài phần cuộn nên hai nút luôn thấy. */}
            <DialogFooter className="border-t px-6 py-4">
              <Button
                type="button"
                variant="outline"
                onClick={onClose}
                disabled={form.formState.isSubmitting}
              >
                Huỷ
              </Button>
              <Button type="submit" disabled={form.formState.isSubmitting}>
                {form.formState.isSubmitting
                  ? "Đang lưu..."
                  : isEdit
                    ? "Lưu phạm vi"
                    : "Tạo phạm vi"}
              </Button>
            </DialogFooter>
          </form>
        ) : (
          <div className="flex-1 space-y-4 overflow-y-auto px-6 py-5">
            <Skeleton className="h-64 w-full" />
            <Skeleton className="h-48 w-full" />
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}

/**
 * Khoảng cách từ mép trái tới cột nội dung.
 * Hộp thoại portal ra `document.body` nên không đọc được biến CSS `--sidebar-width`, phải lấy từ context của
 * sidebar.
 */
function useShellInset(): string {
  const { isMobile, state } = useSidebar();

  // Trên điện thoại sidebar là ngăn kéo nên không chiếm chỗ.
  if (isMobile) return "0rem";

  return state === "collapsed" ? SHELL_SIDEBAR_WIDTH_ICON : SHELL_SIDEBAR_WIDTH;
}
