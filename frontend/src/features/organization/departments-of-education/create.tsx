import { swallow } from "@/shared/lib/swallow";
import { useForm } from "@refinedev/react-hook-form";

import { Button } from "@/shared/ui/button";
import { Form } from "@/shared/ui/form";
import { RouteDialog } from "@/shared/components/views/route-dialog";
import {
  DEFAULT_VALUES,
  DepartmentOfEducationFields,
  type DepartmentOfEducationFormValues,
} from "@/features/organization/departments-of-education/fields";

/** Nút Lưu ở chân hộp, ngoài thẻ `form`, nối vào form bằng thuộc tính `form`. */
const FORM_ID = "department-of-education-create";

/** Hộp thoại thêm cơ quan quản lý, mở trên màn danh sách theo route `/departments-of-education/create`. */
export const DepartmentOfEducationCreate = () => {
  const {
    refineCore: { onFinish },
    ...form
  } = useForm({
    refineCoreProps: {},
    defaultValues: DEFAULT_VALUES,
  });

  return (
    <RouteDialog
      title="Thêm cơ quan quản lý"
      description="Sở GD&ĐT quản lý các trường trong hệ thống."
      footer={
        <>
          <Button type="submit" form={FORM_ID} disabled={form.formState.isSubmitting}>
            {form.formState.isSubmitting ? "Đang lưu..." : "Thêm mới"}
          </Button>
        </>
      }
    >
      <Form {...form}>
        <form
          id={FORM_ID}
          onSubmit={form.handleSubmit((v: DepartmentOfEducationFormValues) => onFinish(v).catch(swallow))}
          className="w-full"
        >
          <DepartmentOfEducationFields control={form.control} />
        </form>
      </Form>
    </RouteDialog>
  );
};
