import { swallow } from "@/shared/lib/swallow";
import { useForm } from "@refinedev/react-hook-form";
import { useNavigate } from "react-router";

import {
  EditView,
  EditViewHeader,
} from "@/shared/components/views/edit-view";
import { Button } from "@/shared/ui/button";
import { Form } from "@/shared/ui/form";
import {
  FormActions,
  FormPanel,
} from "@/shared/components/form/form-panel";
import { CatalogEditingContext } from "@/shared/components/catalog/fields";
import {
  DEFAULT_VALUES,
  EducationLevelFields,
  type EducationLevelFormValues,
} from "@/features/catalogs/education-levels/fields";

/**
 * Màn sửa cấp học. Vẽ form ngay không chờ bản ghi vì không có `Select` nào của Radix.
 * Nếu thêm `Select` thì phải chờ bản ghi về rồi mới vẽ (xem `row-level-policies/edit.tsx`).
 */
export const EducationLevelEdit = () => {
  const navigate = useNavigate();

  const {
    refineCore: { onFinish },
    ...form
  } = useForm({
    // Kiểu form suy từ `defaultValues`. `useForm` của Refine có thứ tự tham số kiểu khác `react-hook-form` nên không
    // truyền generic.
    refineCoreProps: {},
    defaultValues: DEFAULT_VALUES,
  });

  function onSubmit(values: EducationLevelFormValues) {
    onFinish(values).catch(swallow);
  }

  return (
    <EditView>
      <EditViewHeader />
      <Form {...form}>
        <form onSubmit={form.handleSubmit(onSubmit)} className="w-full">
          <FormPanel>
            <CatalogEditingContext.Provider value>
              <EducationLevelFields control={form.control} />
            </CatalogEditingContext.Provider>

            <FormActions>
              <Button type="submit" disabled={form.formState.isSubmitting}>
                {form.formState.isSubmitting ? "Đang lưu…" : "Lưu thay đổi"}
              </Button>
              <Button
                type="button"
                variant="outline"
                onClick={() => navigate(-1)}
              >
                Huỷ
              </Button>
            </FormActions>
          </FormPanel>
        </form>
      </Form>
    </EditView>
  );
};
