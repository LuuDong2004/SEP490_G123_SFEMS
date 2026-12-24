import { swallow } from "@/shared/lib/swallow";
import { isRecordMissing, RecordNotFound } from "@/shared/components/views/record-not-found";
import { useEffect, useState } from "react";
import { useForm } from "@refinedev/react-hook-form";
import { useNavigate } from "react-router";

import {
  EditView,
  EditViewHeader,
} from "@/shared/components/views/edit-view";
import { Alert, AlertDescription } from "@/shared/ui/alert";
import { Button } from "@/shared/ui/button";
import { Skeleton } from "@/shared/ui/skeleton";
import { TriangleAlert } from "lucide-react";
import { PolicyForm, type PolicyFormValues } from "@/features/administration/row-level-policies/policy-form";
import { DEFAULT_POLICY, normalize } from "@/features/administration/row-level-policies/policy-values";
import { useManagedResources } from "@/features/administration/row-level-policies/use-managed-resources";
import { EMPTY_SCOPE, type RowLevelPolicy } from "@/domains/row-level-policy/types";

/** Màn sửa chính sách phạm vi dữ liệu. */
export const RowLevelPolicyEdit = () => {
  const navigate = useNavigate();
  const resources = useManagedResources();

  const {
    refineCore: { onFinish, query },
    ...form
  } = useForm({
    // `defaultValues` quyết định kiểu của form và là giá trị tạm trước khi bản ghi về.
    refineCoreProps: {},
    defaultValues: DEFAULT_POLICY,
  });

  const policy = query?.data?.data as RowLevelPolicy | undefined;

  /**
   * Đổ cả bản ghi vào form bằng `reset`, vì Refine chỉ điền các ô đã đăng ký mà ô của bộ dựng điều kiện chỉ có sau
   * khi bản ghi về.
   * `keepDirtyValues` giữ lại ô người dùng đã sửa khi dữ liệu tải lại.
   */
  /**
   * Đã đổ bản ghi vào form chưa. Chưa thì không vẽ form:
   * `Select` của Radix nhận giá trị sau khi gắn sẽ hiện chữ gợi ý thay cho nhãn.
   */
  const [hydrated, setHydrated] = useState(false);

  const { reset } = form;
  useEffect(() => {
    if (!policy) return;
    reset(
      {
        kind: policy.kind,
        role: { id: policy.role?.id ?? null },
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
      // Giữ phần đang sửa khi dữ liệu tải lại ngầm.
      { keepDirtyValues: true }
    );
    setHydrated(true);
  }, [policy, reset]);

  function onSubmit(values: PolicyFormValues) {
    // Gửi cả `kind` và `resource`. Hai ô này bị khoá trên giao diện và API bỏ qua.
    onFinish(normalize(values)).catch(swallow);
  }

  if (isRecordMissing(query)) {
    return (
      <EditView>
        <EditViewHeader />
        <RecordNotFound what="phạm vi dữ liệu" />
      </EditView>
    );
  }

  return (
    <EditView>
      <EditViewHeader />
      <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-6">
        {policy?.invalidReason && (
          <Alert variant="destructive">
            <TriangleAlert className="h-4 w-4" />
            <AlertDescription>
              Chính sách này đang bị tắt vì điều kiện bị lỗi:{" "}
              {policy.invalidReason}. Sửa điều kiện rồi bật lại.
            </AlertDescription>
          </Alert>
        )}

        {hydrated ? (
          <PolicyForm
            form={form}
            resources={resources}
            currentRole={policy?.role}
            lockIdentity
          />
        ) : (
          <div className="space-y-4">
            <Skeleton className="h-64 w-full" />
            <Skeleton className="h-48 w-full" />
          </div>
        )}

        <div className="flex gap-2">
          <Button type="submit" disabled={!hydrated || form.formState.isSubmitting}>
            {form.formState.isSubmitting ? "Đang lưu..." : "Lưu"}
          </Button>
          <Button type="button" variant="outline" onClick={() => navigate(-1)}>
            Huỷ
          </Button>
        </div>
      </form>
    </EditView>
  );
};
