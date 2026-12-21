import { swallow } from "@/shared/lib/swallow";
import { isRecordMissing, RecordNotFound } from "@/shared/components/views/record-not-found";
import { useForm } from "@refinedev/react-hook-form";
import { useEffect } from "react";

import { RouteDialog } from "@/shared/components/views/route-dialog";
import { LoadingOverlay } from "@/shared/components/layout/loading-overlay";
import { Button } from "@/shared/ui/button";
import { DialogClose } from "@/shared/ui/dialog";
import { Form } from "@/shared/ui/form";
import { DEFAULT_VALUES, SchoolFields, type SchoolFormValues } from "@/features/organization/schools/fields";
import { saveSchoolLogo } from "@/features/organization/schools/logo-field";
import type { School } from "@/domains/school/types";

const FORM_ID = "school-edit";

/** Sửa trường (`/schools/edit/:id`), hộp thoại mở trên danh sách trường. */
export const SchoolEdit = () => {
  const {
    refineCore: { onFinish, query },
    ...form
  } = useForm({
    refineCoreProps: {
      // Logo gửi riêng qua /api/schools/{id}/logo, sau khi trường đã lưu.
      onMutationSuccess: async () => {
        const schoolId = record?.id;
        if (schoolId) await saveSchoolLogo(schoolId, form.getValues("logo"));
      },
    },
    defaultValues: DEFAULT_VALUES,
  });

  const record = query?.data?.data as School | undefined;

  /**
   * Nạp form bằng `reset`, không dùng `values`, để ô mount muộn cũng nhận giá trị. `keepDirtyValues` giữ phần người
   * dùng vừa gõ khi bản ghi tải lại.
   */
  const { reset } = form;
  useEffect(() => {
    if (!record) return;
    reset(record as unknown as SchoolFormValues, { keepDirtyValues: true });
  }, [record, reset]);

  const missing = isRecordMissing(query);

  return (
    <RouteDialog
      title="Sửa trường"
      description={record?.name ?? "Thông tin trường"}
      size="wideFit"
      footer={
        <>
          <DialogClose asChild>
            <Button type="button" variant="outline">Huỷ</Button>
          </DialogClose>
          {missing ? null : (
            <Button type="submit" form={FORM_ID} disabled={form.formState.isSubmitting || !record}>
              {form.formState.isSubmitting ? "Đang lưu..." : "Lưu"}
            </Button>
          )}
        </>
      }
    >
      {missing ? (
        <RecordNotFound what="trường" />
      ) : (
        <LoadingOverlay loading={query?.isLoading ?? false}>
          <Form {...form}>
            <form id={FORM_ID} onSubmit={form.handleSubmit((v: SchoolFormValues) => onFinish(v).catch(swallow))} className="w-full">
              {/* Phải truyền `record` để ô chọn ghép giá trị hiện tại vào danh sách. Thiếu thì ô hiện trống và bấm
                  Lưu là mất giá trị. */}
              <SchoolFields control={form.control} record={record} compact />
            </form>
          </Form>
        </LoadingOverlay>
      )}
    </RouteDialog>
  );
};
