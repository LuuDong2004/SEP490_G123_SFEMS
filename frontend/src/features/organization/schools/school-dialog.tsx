import { swallow } from "@/shared/lib/swallow";
import { useForm } from "@refinedev/react-hook-form";
import { useEffect } from "react";

import { Button } from "@/shared/ui/button";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog";
import { Form } from "@/shared/ui/form";
import { DEFAULT_VALUES, SchoolFields, type SchoolFormValues } from "@/features/organization/schools/fields";
import type { School } from "@/domains/school/types";
import { saveSchoolLogo } from "@/features/organization/schools/logo-field";

/**
 * Hộp thoại thêm, sửa trường ở màn Tổng quan. Có `id` là sửa.
 * Phần form chỉ mount khi mở hộp để mỗi lần mở là một form mới.
 */
export function SchoolDialog({
  open,
  id,
  onOpenChange,
  onSaved,
}: {
  open: boolean;
  id?: number;
  onOpenChange: (open: boolean) => void;
  onSaved?: () => void;
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent size="wideFit">
        <DialogHeader>
          <DialogTitle>{id ? "Sửa trường" : "Thêm trường"}</DialogTitle>
        </DialogHeader>
        {open ? (
          <SchoolDialogForm
            id={id}
            onDone={() => {
              onOpenChange(false);
              onSaved?.();
            }}
          />
        ) : null}
      </DialogContent>
    </Dialog>
  );
}

function SchoolDialogForm({ id, onDone }: { id?: number; onDone: () => void }) {
  const {
    refineCore: { onFinish, query },
    ...form
  } = useForm({
    // Không cảnh báo "thay đổi chưa lưu", vì cờ của form đã đóng sẽ chặn lần chuyển trang sau.
    warnWhenUnsavedChanges: false,
    refineCoreProps: {
      resource: "schools",
      action: id ? "edit" : "create",
      id,
      redirect: false,
      // Trường có id rồi mới lưu logo, xong mới đóng hộp.
      onMutationSuccess: async (data) => {
        const schoolId = id ?? (data?.data as { id?: number } | undefined)?.id;
        if (schoolId) {
          await saveSchoolLogo(schoolId, form.getValues("logo"));
        }
        onDone();
      },
    },
    defaultValues: DEFAULT_VALUES,
  });
  const record = query?.data?.data as School | undefined;

  // Nạp bằng `reset` để ô mount muộn cũng nhận giá trị.
  const { reset } = form;
  useEffect(() => {
    if (!record) return;
    reset(record as unknown as SchoolFormValues, { keepDirtyValues: true });
  }, [record, reset]);

  return (
    <Form {...form}>
      <form onSubmit={form.handleSubmit((v: SchoolFormValues) => onFinish(v).catch(swallow))} className="space-y-5">
        <SchoolFields control={form.control} record={record} compact />
        <DialogFooter>
          <DialogClose asChild>
            <Button type="button" variant="outline">
              Huỷ
            </Button>
          </DialogClose>
          <Button type="submit" disabled={form.formState.isSubmitting}>
            {form.formState.isSubmitting ? "Đang lưu…" : id ? "Lưu thay đổi" : "Lưu"}
          </Button>
        </DialogFooter>
      </form>
    </Form>
  );
}
