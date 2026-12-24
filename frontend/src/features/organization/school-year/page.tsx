import { ListView, ListViewHeader } from "@/shared/components/views/list-view";
import { FillBox } from "@/shared/components/layout/fill-box";

import { StaffAssignmentsPanel } from "./staff-assignments";

/** Màn phân công giáo viên theo năm học của trường (`/staff-assignments`). */
export function StaffAssignmentsPage() {
  return (
    <ListView>
      <ListViewHeader canCreate={false} title="Phân công giáo viên" />
      <FillBox>
        <StaffAssignmentsPanel />
      </FillBox>
    </ListView>
  );
}

export { SchoolYearProfilePage } from "./profile";
