import { useSearchParams } from "react-router";

import { FillBox } from "@/shared/components/layout/fill-box";
import { ListView, ListViewHeader } from "@/shared/components/views/list-view";
import { usePerspective } from "@/shared/hooks/use-perspective";

import { YearOverview } from "../school-year/year-overview";
import { YearStandardView } from "../school-year/year-standard";
import { SchoolStandard } from "./school-standard";
import { StandardOverview } from "./standard-overview";

/** Trường đang mở, giữ ở `?school=<id>` trên địa chỉ. */
function usePickedSchool() {
  const [params, setParams] = useSearchParams();
  const picked = Number(params.get("school")) || null;
  const open = (id: number | null) =>
    setParams((p) => {
      const next = new URLSearchParams(p);
      if (id) next.set("school", String(id));
      else next.delete("school");
      return next;
    });
  return { picked, open };
}

/**
 * Chuẩn tối thiểu tính theo số hiện tại của cả trường, dùng trong màn Mua sắm (`equipment_adequacy`).
 * Tài khoản trường thấy chuẩn của mình. Sở thấy bảng tổng hợp, bấm một trường thì mở trường đó.
 */
export function MinimumStandardBody() {
  const { perspective } = usePerspective();
  const { picked, open } = usePickedSchool();
  if (perspective === "school") return <SchoolStandard />;
  if (picked) return <SchoolStandard schoolId={picked} onBack={() => open(null)} />;
  return <StandardOverview onOpenSchool={open} />;
}

/** Màn chuẩn tối thiểu theo năm học (`/equipment-minimum`). Trường thấy trường mình, Sở thấy bảng các trường. */
export const EquipmentMinimum = () => {
  const { perspective } = usePerspective();
  const { picked, open } = usePickedSchool();
  return (
    <ListView>
      <ListViewHeader canCreate={false} title="Thiết bị dạy học tối thiểu" />
      {perspective === "school" ? (
        <FillBox><YearStandardView /></FillBox>
      ) : picked ? (
        <FillBox><YearStandardView schoolId={picked} onBack={() => open(null)} /></FillBox>
      ) : (
        <>
          <FillBox><YearOverview onOpenSchool={open} /></FillBox>
        </>
      )}
    </ListView>
  );
};
