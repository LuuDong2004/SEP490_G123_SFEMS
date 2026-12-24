import { useList } from "@refinedev/core";
import { Lock } from "lucide-react";
import { type CSSProperties, type ReactNode } from "react";
import { useWatch, type Control } from "react-hook-form";

import { Segmented } from "@/shared/components/segmented";
import { FormField } from "@/shared/ui/form";

import { formatPlainDate, localIsoDate, todayLocal } from "@/shared/lib/format";
import { Input } from "@/shared/ui/input";
import { Label } from "@/shared/ui/label";
import { cn } from "@/shared/lib/utils";
import { SchoolField } from "@/features/organization/resources/school-field";
import { useOriginRules } from "@/shared/hooks/use-origin-rules";
import { DocumentFunding, hasDocumentHead } from "./document-fields";
import { IntakeOriginFields } from "./origin-field";
import { PURCHASE_CODE } from "./readiness";
import { SectionHead } from "./section-head";

/* eslint-disable @typescript-eslint/no-explicit-any */

/**
 * "Cách mua" của hàng theo kế hoạch, lưu ở `details.centralized`.
 * Cấp trên mua tập trung thì căn cứ là quyết định giao và biên bản bàn giao của cả phiếu. Trường tự mua thì dùng
 * hoá đơn.
 */
function PurchaseWayField({ control }: { control: Control<any> }) {
  return (
    <FormField
      control={control}
      name="details.centralized"
      render={({ field }) => (
        <div className="grid gap-2" data-field="details.centralized">
          <Label>Cách mua</Label>
          <Segmented size="sm" variant="card" label="Cách mua" value={field.value === true ? "central" : "self"}
            onChange={(v) => field.onChange(v === "central")}
            options={[
              { value: "central" as const, label: "Cấp trên mua tập trung", hint: "Sở / UBND mua rồi giao về — theo quyết định giao tài sản" },
              { value: "self" as const, label: "Trường tự mua", hint: "Trường mua bằng kinh phí được giao — có hoá đơn" },
            ]} />
        </div>
      )}
    />
  );
}

/**
 * Khối "Thông tin phiếu": nguồn hình thành (kèm kế hoạch mua sắm), ngày lập phiếu, năm học.
 * Nhà cung cấp, nguồn kinh phí, hình thức mua sắm và tệp đi theo từng hoá đơn.
 */
export function IntakeSourceCard({ control, record, chooseSchool, open, onToggle, summary }: {
  control: Control<any>;
  record?: any;
  /** Tài khoản phải chọn trường khi lập phiếu. */
  chooseSchool: boolean;
  /** Khối đang mở. Thu gọn thì chỉ hiện tên khối và `summary`, các ô chỉ bị ẩn. */
  open: boolean;
  onToggle: () => void;
  summary: ReactNode;
}) {
  // Cùng khoá truy vấn với `useDefaultSchoolYear` của form nên không gọi thêm.
  const schoolYearId = useWatch({ control, name: "schoolYear.id" });
  const { result: yearList } = useList<any>({ resource: "school_years", pagination: { pageSize: 50 } });
  const schoolYearName: string | undefined = yearList?.data?.find((y: any) => String(y.id) === String(schoolYearId ?? ""))?.name
    ?? record?.schoolYear?.name;
  // Nguồn hình thành không có chứng từ thì ô nguồn kinh phí đứng ở hàng này.
  const originId = useWatch({ control, name: "originSource.id" });
  const { origins } = useOriginRules();
  const originCode = origins.find((o) => String(o.id) === String(originId ?? ""))?.systemKey;
  const fundingHere = !!originCode && !hasDocumentHead(originCode);

  return (
    // Cột có độ rộng tối đa để ô không quá dài trên màn rộng.
    <div style={{ "--head-cols": `minmax(0,17rem) 10rem minmax(0,13rem)${fundingHere ? " minmax(0,15rem)" : ""}${originCode === PURCHASE_CODE ? " auto" : ""}` } as CSSProperties}>
      <div className={cn("px-5", open ? "space-y-4 pt-4 pb-6" : "py-4")}>
        <SectionHead title="Thông tin phiếu" open={open} onToggle={onToggle} summary={summary} />
        {/* Thu gọn chỉ ẩn các ô. Gỡ ra thì mất luật kiểm và phiếu lưu được khi đang sai. */}
        <div className={cn("grid items-start gap-x-4 gap-y-5 sm:grid-cols-2 lg:grid-cols-(--head-cols)", !open && "hidden")}>
          {chooseSchool ? (
            <div className="empty:hidden sm:col-span-2 lg:col-span-3 lg:max-w-[calc(50%-0.5rem)]" data-field="school">
              <SchoolField control={control} record={record} hideWhenLocked wide required />
            </div>
          ) : null}
          <div className="min-w-0" id="intake-origin" data-field="originSource.id">
            <IntakeOriginFields control={control} record={record} />
          </div>
          {/* Ngày lập phiếu do hệ thống đặt lúc tạo và giữ nguyên. Ngày ghi tăng là ngày duyệt. */}
          <div className="grid gap-2" data-field="createdAt">
            <Label>Ngày lập phiếu</Label>
            <div className="relative">
              <Input disabled value={formatPlainDate(record?.createdAt ? localIsoDate(new Date(record.createdAt)) : todayLocal())}
                aria-label="Ngày lập phiếu" className="pe-8 tabular-nums" />
              <Lock className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 size-3.5 -translate-y-1/2" />
            </div>
          </div>
          {/* Năm học chỉ hiện, backend đặt lại lúc duyệt theo ngày ghi tăng. */}
          <div className="grid gap-2" data-field="schoolYear">
            <Label>Năm học</Label>
            <div className="relative">
              <Input disabled value={schoolYearName ?? ""} placeholder="Theo ngày ghi tăng" aria-label="Năm học" className="pe-8" />
              <Lock className="text-muted-foreground pointer-events-none absolute top-1/2 right-3 size-3.5 -translate-y-1/2" />
            </div>
          </div>
          {fundingHere ? <DocumentFunding control={control} index={0} className="min-w-0" /> : null}
          {originCode === PURCHASE_CODE ? <PurchaseWayField control={control} /> : null}
        </div>
      </div>
    </div>
  );
}
