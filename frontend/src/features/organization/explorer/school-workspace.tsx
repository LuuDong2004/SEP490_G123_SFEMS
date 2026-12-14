import { useCan, useInvalidate, useList, useOne } from "@refinedev/core";
import { Gauge, MapPinned, Pencil } from "lucide-react";
import { useState } from "react";

import { kyInstance } from "@/shared/api/data";
import { currentPortal } from "@/shared/api/portal";
import { useSchoolYear } from "@/shared/hooks/use-school-year";
import { errorMessage } from "@/shared/lib/api-error";
import { usePersistentState } from "@/shared/hooks/use-persistent-state";
import { Button } from "@/shared/ui/button";
import { SchoolDialog } from "@/features/organization/schools/school-dialog";
import { EquipmentPhoto } from "@/features/organization/resources/equipment-photo";
import { SchoolInfoSections, type OwnProfileField, type SchoolPerson } from "@/features/organization/schools/school-info";
import { SchoolFacilityTabs, UncertainDepartment, type SchoolStats } from "@/features/organization/explorer/panels";
import { FacilityInfoPanel, useFacilityInfo } from "@/features/organization/explorer/facility-info";
import { SchoolYearStatus } from "@/features/organization/school-year/year-status";
import { SchoolYearProfileBody } from "@/features/organization/school-year/profile";

/* eslint-disable @typescript-eslint/no-explicit-any */

/**
 * Màn làm việc của một trường, hiện khi tài khoản trường mở "Tổng quan trường học". Số lớp, cán bộ, phòng nằm trên
 * tab.
 */
export function SchoolWorkspace({ stats, tab: tabProp, onTab }: {
  stats: SchoolStats;
  /** Trang riêng của trường giữ tab trên địa chỉ (`?tab=`). Không có thì nhớ theo phiên. */
  tab?: string;
  onTab?: (tab: string) => void;
}) {
  const id = stats.id!;
  const own = currentPortal() === "school";
  const [savedTab, setSavedTab] = usePersistentState("explorer.schoolTab", "profile");
  const tab = tabProp ?? savedTab;
  const setTab = onTab ?? setSavedTab;
  const { result: school } = useOne<any>({ resource: "schools", id });
  // Năm học đang chọn trên header.
  const { year: workingYear } = useSchoolYear();
  const mayEdit = useCan({ resource: "schools", action: "edit", params: { id } }).data?.can ?? false;
  // Trường tự sửa phần hồ sơ của mình (ảnh, địa chỉ, mã Bộ). Người sửa được cả hồ sơ thì dùng nút "Sửa hồ sơ".
  const mayEditOwn = (useCan({ resource: "school_profile", action: "edit" }).data?.can ?? false) && !mayEdit;
  const invalidate = useInvalidate();
  const saveOwn = async (field: OwnProfileField, value: string) => {
    try {
      await kyInstance.patch("school_profile", { json: { [field]: value } }).json();
    } catch (error) {
      throw new Error(await errorMessage(error));
    }
    await invalidate({ resource: "schools", id, invalidates: ["detail", "list"] });
  };
  // Ban giám hiệu lấy theo chức vụ của cán bộ, chỉ đọc khi mở tab Hồ sơ trường.
  const { result: staffResult } = useList<any>({
    resource: "staff",
    filters: [{ field: "school.id", operator: "eq", value: id }],
    pagination: { pageSize: 500 },
    queryOptions: { enabled: tab === "profile" },
  });
  const byPosition = (code: string): SchoolPerson[] =>
    (staffResult?.data ?? []).filter((p: any) => p.position === code && p.active !== false);

  const [editOpen, setEditOpen] = useState(false);
  // Các số liệu CSVC chưa khai và số cơ sở, hiện ở cột trái.
  const { data: facility } = useFacilityInfo(id);
  const csvcMissing = [facility && facility.landArea == null ? "Diện tích đất" : null, facility && facility.constructionArea == null ? "Diện tích xây dựng" : null].filter(Boolean) as string[];

  return (
    <div className="space-y-5">

      <SchoolDialog open={editOpen} id={id} onOpenChange={setEditOpen} />

      {/* Cơ quan quản lý thấy trạng thái hồ sơ năm học của trường và mở lại năm đã chốt. Tài khoản trường dùng tab
          "Năm học". */}
      {own ? null : <SchoolYearStatus schoolId={id} schoolName={stats.name} />}

      <SchoolFacilityTabs
        schoolId={id}
        tab={tab}
        onTab={setTab}
        // Chỉ giữ h1 ẩn làm tiêu đề cho trình đọc màn hình, tên trường đã có ở đầu hồ sơ.
        header={<h1 className="sr-only">{stats.name}</h1>}
        // Tab Năm học (xác nhận điểm trường, chốt năm) chỉ có ở tài khoản của chính trường.
        year={own ? <SchoolYearProfileBody /> : undefined}
        profile={
          // Nội dung tab Hồ sơ trường.
          <SchoolInfoSections
            record={school}
            year={workingYear?.name}
            photo={<EquipmentPhoto resource="schools" noun="trường" recordId={id} canWrite={mayEdit || mayEditOwn} editable={mayEdit || mayEditOwn} rail />}
            own={mayEditOwn ? { save: saveOwn } : undefined}
            onGo={setTab}
            action={
              <div className="flex items-center gap-2">
                <UncertainDepartment source={school?.departmentSource} />
                {mayEdit ? (
                  <Button type="button" variant="outline" onClick={() => setEditOpen(true)}>
                    <Pencil />
                    Sửa hồ sơ
                  </Button>
                ) : null}
              </div>
            }
            leaders={{
              principal: byPosition("HIEU_TRUONG"),
              vice: byPosition("PHO_HIEU_TRUONG"),
              equipment: byPosition("CAN_BO_THIET_BI"),
            }}
            scale={{ classes: stats.classes, students: stats.students, staff: stats.staff, rooms: stats.rooms }}
            extra={<FacilityInfoPanel schoolId={id} general onGo={setTab} />}
            extraNav={[
              { key: "campuses", title: "Cơ sở, điểm trường", icon: MapPinned, group: "Hồ sơ", count: facility?.campuses.length ?? null },
              { key: "csvc", title: "Số liệu chung CSVC", icon: Gauge, group: "Số liệu", missing: csvcMissing },
            ]}
          />
        }
        counts={{
          classes: stats.classes,
          rooms: stats.rooms,
          buildings: stats.buildings,
          campuses: stats.campuses,
          staff: stats.staff,
          equipment: stats.equipment,
        }}
      />
    </div>
  );
}
