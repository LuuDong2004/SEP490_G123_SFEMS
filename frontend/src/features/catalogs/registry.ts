import {
  Award,
  BadgeCheck,
  Banknote,
  BookOpenText,
  Building,
  CalendarDays,
  FileBadge,
  FolderTree,
  Gauge,
  HandCoins,
  Hash,
  MapPin,
  Package,
  Tags,
  ScrollText,
} from "lucide-react";

import { LEGAL_DOC_NUMBER } from "@/domains/legal-document/types";
import type { CatalogConfig } from "@/shared/components/catalog/types";
import { CATALOG_EXTRAS } from "@/features/catalogs/extras";

/**
 * Các danh mục dùng chung dựng trên `CatalogEntity`.
 * `routes.tsx` sinh mục `resources` và `<Route>` từ mảng này.
 * `group` và `icon` quyết định chỗ trên menu, thứ tự trong mảng là thứ tự trong nhóm.
 */
const BASE: CatalogConfig[] = [
  // Tổ chức và cơ sở vật chất (Cấp học khai riêng trong routes.tsx)
  {
    resource: "wards",
    path: "/wards",
    group: "catalog_org",
    icon: MapPin,
    label: "Phường/Xã",
    description: "Phường, xã của TP.HCM theo địa giới mới từ 2025.",
    codeExample: "26734",
    nameExample: "Phường Thủ Đức",
    // Cùng luật `WardService`: mã hành chính quốc gia 5 chữ số.
    codePattern: { value: /^[0-9]{5}$/, message: "Mã phường/xã gồm 5 chữ số, vd. 26734" },
  },
  {
    resource: "facility_groups",
    path: "/facility-groups",
    group: "catalog_org",
    icon: Building,
    label: "Khối CSVC",
    description: "Khối phòng học tập, khối phụ trợ, khu sân chơi…",
    codeExample: "05",
    nameExample: "Khối phòng học tập",
  },
  {
    resource: "room_types",
    path: "/room-types",
    group: "catalog_org",
    icon: Building,
    label: "Loại CSVC",
    description: "Phòng, nhà, khu vực theo danh mục CSVC của Sở.",
    codeExample: "LPH001",
    nameExample: "Phòng học",
  },
  {
    resource: "facility_standard_rules",
    path: "/facility-standard-rules",
    group: "catalog_org",
    icon: BadgeCheck,
    label: "Chuẩn CSVC",
    description: "Tối thiểu, mức độ 1, mức độ 2 theo TT 13/2020, TT 23/2024. Số nạp sẵn là gợi ý, Sở rà lại.",
    codeExample: "PHONG_HOC.THPT.MIN",
    nameExample: "Phòng học",
    codeLabel: "Mã quy tắc",
    nameLabel: "Loại CSVC",
    hideCode: true,
    hideName: true,
    hideSortOrder: true,
  },

  // Năm học và môn học
  {
    resource: "school_years",
    path: "/school-years",
    group: "catalog_academic",
    icon: CalendarDays,
    label: "Năm học",
    description: "Các năm học và năm đang diễn ra.",
    codeExample: "2026-2027",
    nameExample: "Năm học 2026-2027",
    // Cùng luật `SchoolYearService`: "Năm học YYYY-YYYY", năm sau bằng năm trước cộng 1. Backend kiểm thêm ngày khớp
    // tên.
    namePattern: {
      value: /^Năm học (\d{4})\s*[-–]\s*(\d{4})$/,
      message: "Tên năm học phải có dạng \"Năm học 2026-2027\"",
    },
  },
  {
    resource: "grades",
    path: "/grades",
    group: "catalog_academic",
    icon: Award,
    label: "Khối lớp",
    description: "Khối lớp 1 đến 12 theo từng cấp học.",
    codeExample: "LOP_10",
    nameExample: "Lớp 10",
  },
  {
    resource: "subjects",
    path: "/subjects",
    group: "catalog_academic",
    icon: BookOpenText,
    label: "Môn học",
    description: "Môn học và cấp học có dạy môn.",
    // Mã môn dạy học (hai chữ số) là mã duy nhất và nằm trong đoạn MH của mã thiết bị.
    // Backend gán `code` từ nó nên form ẩn ô Mã.
    hideCode: true,
    // Mã môn là số, bỏ cột STT để không đọc nhầm.
    hideIndex: true,
    // Sắp theo mã môn. Mã luôn đủ hai chữ số nên sắp theo chuỗi vẫn đúng thứ tự số.
    defaultSort: { field: "code", order: "asc" },
    codeLabel: "Mã môn",
    codeShowLabel: "Mã môn dạy học",
    codeExample: "08",
    nameExample: "Toán",
  },

  // Thiết bị
  {
    resource: "equipment_catalogs",
    // Không có tab riêng, thiết bị xem trong Danh mục thiết bị tối thiểu. Vẫn giữ route cho trang hồ sơ và trang sửa.
    hidden: true,
    pageForm: true,
    // Thêm, sửa từ danh sách mở hộp thoại. Hồ sơ chi tiết vẫn là trang.
    formDialog: true,
    path: "/equipment-catalogs",
    group: "catalog_equip",
    icon: FolderTree,
    // Nhãn là "Danh mục thiết bị" để không trùng mục "Thiết bị" (thiết bị thật của trường) trên menu.
    label: "Danh mục thiết bị",
    codeLabel: "Mã DM thiết bị",
    description: "Thiết bị dùng chung cho mọi trường, chọn khi lập phiếu ghi tăng.",
    codeExample: "TB-MAYCHIEU",
    nameExample: "Máy chiếu đa năng",
  },
  {
    resource: "equipment_types",
    path: "/equipment-types",
    group: "catalog_equip",
    icon: Package,
    label: "Loại thiết bị",
    description: "Nhóm của phụ lục danh mục tối thiểu: tranh ảnh, bản đồ, dụng cụ, hoá chất…",
    // Mã hai chữ cái. Khác thành phần LT của mã thiết bị (TB, PM, HL).
    codeExample: "HC",
    nameExample: "Hoá chất",
    codePattern: { value: /^[A-Z]{2}$/, message: "Mã loại thiết bị gồm 2 chữ cái in hoa, vd. HC" },
  },
  {
    resource: "units",
    path: "/units",
    group: "catalog_equip",
    icon: Tags,
    label: "Đơn vị tính",
    description: "Đơn vị đếm thiết bị và vật tư.",
    codeExample: "DVT001",
    nameExample: "Bộ",
  },

  {
    resource: "equipment_standards",
    // Form dài (nhiều văn bản căn cứ) nên mở trang riêng.
    pageForm: true,
    path: "/equipment-standards",
    group: "catalog_equip",
    icon: FileBadge,
    // Một màn cho cả bộ tiêu chuẩn và định mức theo môn (`extra.ListPage`).
    label: "Danh mục thiết bị tối thiểu",
    // Đếm số thiết bị, không đếm số dòng phụ lục.
    countResource: "equipment_catalogs",
    countFilters: [{ field: "minimumRequired", value: "true" }],
    description: "Danh mục thiết bị dạy học tối thiểu theo cấp học (TT 37, 38, 39/2021, sửa đổi bởi TT 26/2023).",
    codeExample: "TT39-2021-THPT",
    nameExample: "Danh mục thiết bị tối thiểu cấp THCS",
  },
  {
    resource: "legal_documents",
    path: "/legal-documents",
    group: "catalog_equip",
    icon: ScrollText,
    label: "Văn bản căn cứ",
    description: "Thông tư của Bộ về thiết bị dạy học và cơ sở vật chất.",
    codeLabel: "Số hiệu",
    codeExample: "39/2021/TT-BGDĐT",
    codeMax: 50,
    codePattern: { value: LEGAL_DOC_NUMBER, message: "Số hiệu chỉ gồm chữ, số và dấu / . -" },
    nameLabel: "Tên văn bản",
    nameExample: "Ban hành Danh mục thiết bị dạy học tối thiểu cấp Tiểu học",
  },
  {
    resource: "equipment_norms",
    // Không có mục menu riêng, dòng định mức xem và sửa trong màn Danh mục thiết bị tối thiểu.
    hidden: true,
    pageForm: true,
    path: "/equipment-norms",
    group: "catalog_equip",
    icon: Gauge,
    label: "Thiết bị trong danh mục tối thiểu",
    description: "Số lượng thiết bị tối thiểu theo môn, khối và loại phòng.",
    codeExample: "DM-TOAN-10-001",
    nameExample: "Bộ thước vẽ bảng dạy học",
  },

  // Tài chính
  {
    resource: "origin_sources",
    path: "/origin-sources",
    group: "catalog_finance",
    icon: Banknote,
    label: "Nguồn hình thành",
    description: "Thiết bị từ đâu ra. Sáu nguồn cố định, chọn ở đầu phiếu ghi tăng, không thêm hay sửa được.",
    codeExample: "NG001",
    nameExample: "Mua sắm",
  },
  {
    resource: "acquisition_methods",
    path: "/acquisition-methods",
    group: "catalog_finance",
    icon: HandCoins,
    label: "Hình thức mua sắm",
    description: "Cách trường mua hoặc nhận thiết bị.",
    codeExample: "HTM001",
    nameExample: "Đấu thầu",
  },

  // Quản trị hệ thống. Không phải danh mục nghiệp vụ nhưng cùng dạng CatalogEntity nên dùng chung bộ màn.
  {
    resource: "code_rules",
    path: "/code-rules",
    group: "admin_config",
    icon: Hash,
    label: "Quy tắc sinh mã của danh mục chung",
    description:
      "Tự tạo mã cho mục mới của từng danh mục.",
    codeExample: "MA_LOAI_TB",
    nameExample: "Mã loại thiết bị",
  },

];

// Mã danh mục khoá khi sửa, trừ chuẩn CSVC và định mức vì backend sinh lại mã theo loại, cấp, mức.
const CODE_DERIVED = new Set(["facility_standard_rules", "equipment_norms"]);
export const CATALOGS: CatalogConfig[] = BASE.map((c) => ({
  ...c,
  codeLockedOnEdit: !CODE_DERIVED.has(c.resource),
  extra: CATALOG_EXTRAS[c.resource],
}));
