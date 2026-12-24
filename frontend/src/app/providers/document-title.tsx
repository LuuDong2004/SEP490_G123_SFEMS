import { useTranslate } from "@refinedev/core";
import { DocumentTitleHandler } from "@refinedev/react-router";

const APP = "CSVC & Thiết bị";
const ACTION: Record<string, string> = { create: "Thêm mới", edit: "Sửa", show: "Chi tiết", clone: "Nhân bản" };

/**
 * Tiêu đề tab trình duyệt theo tên màn đang mở. Lấy `<resource>.titles.<action>` trong `locales/vi.json`,
 * không có thì ghép hành động với nhãn resource. Màn không thuộc resource nào thì dùng tên hệ thống.
 */
export function AppDocumentTitle() {
  const t = useTranslate();
  return (
    <DocumentTitleHandler
      handler={({ resource, action, params }) => {
        if (!resource?.name) return APP;
        const name = resource.name;
        const label =
          (resource.meta?.tabLabel as string | undefined) ??
          (resource.meta?.label as string | undefined) ??
          (() => {
            const k = `${name}.${name}`;
            const v = t(k, name);
            return v && v !== k ? v : name;
          })();
        const act = action ?? "list";
        // Thiếu bản dịch thì i18n trả lại chính khoá.
        const key = `${name}.titles.${act}`;
        const found = t(key, "");
        const specific = found && found !== key ? found : "";
        const base = specific || (act === "list" ? label : `${ACTION[act] ?? ""} ${label}`.trim());
        const id = act === "edit" || act === "show" ? (params?.id ? ` #${params.id}` : "") : "";
        return `${base}${id} · ${APP}`;
      }}
    />
  );
}
