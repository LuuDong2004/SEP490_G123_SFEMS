import i18n from "i18next";
import { initReactI18next } from "react-i18next";

import vi from "@/app/locales/vi.json";

/**
 * Cấu hình i18next, chỉ có tiếng Việt và gói thẳng vào bundle để có sẵn từ lần vẽ đầu.
 * Khoá lồng nhau ngăn bằng dấu chấm. `nsSeparator: false` để không cắt nhầm chuỗi có dấu hai chấm.
 */
void i18n.use(initReactI18next).init({
  lng: "vi",
  fallbackLng: "vi",
  supportedLngs: ["vi"],
  resources: {
    vi: { translation: vi },
  },
  nsSeparator: false,
  interpolation: {
    // React đã tự escape, escape thêm lần nữa thì "&" hiện thành "&amp;".
    escapeValue: false,
  },
  // Bản dịch rỗng thì coi như thiếu để dùng `defaultMessage`.
  returnEmptyString: false,
});

// `{{resource, lower}}`: viết thường tên danh mục khi đứng giữa câu, ví dụ "Đã thêm phòng".
i18n.services.formatter?.add("lower", (value) => (typeof value === "string" ? value.toLocaleLowerCase("vi") : value));

export default i18n;
