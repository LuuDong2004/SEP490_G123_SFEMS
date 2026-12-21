import { useForm } from "@refinedev/react-hook-form";
import { useNavigation } from "@refinedev/core";
import { useConfirmDiscard } from "@/shared/components/form/unsaved-changes-guard";
import { useSearchParams } from "react-router";

import { CreateView, CreateViewHeader } from "@/shared/components/views/create-view";
import { Form } from "@/shared/ui/form";
import { IntakeFormBody } from "./form-body";
import { INTAKE_DEFAULT_VALUES, type IntakeFormValues } from "./fields";

/** Màn lập phiếu ghi tăng (`/equipment-intakes/create`). Phiếu mới luôn là nháp, "Trình duyệt" là lưu rồi trình. */
export const EquipmentIntakeCreate = () => {
  const [params] = useSearchParams();
  // Nút Quay lại về danh sách, không lùi lịch sử trình duyệt.
  const { list } = useNavigation();
  // Phải hỏi trước khi chuyển trang (lưu nháp hay bỏ) vì lệnh chuyển trang của Refine không chặn được giữa chừng.
  const confirmLeave = useConfirmDiscard();
  const presetSchool = Number(params.get("school.id"));

  const {
    refineCore: { onFinish },
    ...form
  } = useForm({
    refineCoreProps: { redirect: false },
    // Báo lỗi khi rời ô, không đợi bấm Lưu.
    mode: "onTouched",
    defaultValues: {
      ...INTAKE_DEFAULT_VALUES,
      school: { id: Number.isInteger(presetSchool) && presetSchool > 0 ? presetSchool : null },
      lines: [],
      details: {},
    } as unknown as IntakeFormValues,
  });

  return (
    <CreateView>
      <Form {...form}>
        <IntakeFormBody onFinish={onFinish} header={(actions) => <CreateViewHeader actionsSlot={actions} onBack={() => confirmLeave(() => list("equipment_intakes"))} />} />
      </Form>
    </CreateView>
  );
};
