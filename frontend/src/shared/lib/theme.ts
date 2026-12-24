/**
 * Trạng thái giao diện, đặt thành thuộc tính trên `<html>` để `src/styles/theme.css` tính ra màu và khoảng cách:
 * mode         -> `.dark`                light | dark | system
 * colorPreset  -> `data-color-preset`    navy | ocean | …
 * radius       -> `data-radius`          none | sm | md | lg | xl
 * sidebarTone  -> `data-sidebar-tone`    dark | light
 * density      -> `data-density`         compact | comfortable | spacious
 * Các giá trị lưu vào localStorage và được script trong `index.html` áp lại trước khi vẽ, để không nháy sai màu.
 * Đổi khoá lưu hoặc danh sách bộ màu thì sửa cả script đó.
 */

export type ThemeMode = "light" | "dark" | "system";
export type ResolvedMode = "light" | "dark";
export type ColorPreset =
  | "navy"
  | "blue"
  | "teal"
  | "slate"
  | "ocean"
  | "aurora"
  | "forest";
export type Radius = "none" | "sm" | "md" | "lg" | "xl";
export type SidebarTone = "dark" | "light";
export type Density = "compact" | "comfortable" | "spacious";
/**
 * Hiệu ứng chuyển động: theo máy, luôn bật hoặc tắt. Kết quả ghi lên `<html data-reduce-motion>`, CSS và JS
 * chỉ đọc cờ này. Vòng quay và khung chờ vẫn chạy khi giảm chuyển động vì chúng báo đang tải.
 */
export type Motion = "system" | "on" | "off";

export const STORAGE_KEYS = {
  mode: "dth-ui-mode",
  colorPreset: "dth-ui-color",
  radius: "dth-ui-radius",
  sidebarTone: "dth-ui-sidebar-tone",
  density: "dth-ui-density",
  motion: "dth-ui-motion",
} as const;

export const DEFAULTS = {
  // Mặc định nền sáng, không theo hệ điều hành, để các máy trong trường hiện giống nhau.
  mode: "light" as ThemeMode,
  colorPreset: "ocean" as ColorPreset,
  radius: "md" as Radius,
  sidebarTone: "dark" as SidebarTone,
  density: "comfortable" as Density,
  motion: "system" as Motion,
};

export const MOTION_OPTIONS: Array<{ key: Motion; label: string; hint: string }> = [
  { key: "system", label: "Theo máy", hint: "Windows" },
  { key: "on", label: "Luôn bật", hint: "Mọi máy" },
  { key: "off", label: "Tắt", hint: "Giảm" },
];

/**
 * Ô màu trong phần Tuỳ chỉnh. `light`, `dark` phải khớp với `--preset-l|c|h` trong `styles/theme.css`,
 * đổi một bên thì đổi cả bên kia.
 */
export const COLOR_PRESETS: Array<{
  key: ColorPreset;
  label: string;
  light: string;
  dark: string;
  /** Màu thứ hai của dải gradient, không có thì là bộ màu đơn. */
  light2?: string;
  dark2?: string;
  gradient?: boolean;
}> = [
  { key: "ocean", label: "Đại dương", gradient: true, light: "oklch(0.5 0.17 250)", dark: "oklch(0.72 0.17 250)", light2: "oklch(0.52 0.17 195)", dark2: "oklch(0.75 0.17 195)" },
  { key: "aurora", label: "Cực quang", gradient: true, light: "oklch(0.47 0.18 272)", dark: "oklch(0.72 0.17 272)", light2: "oklch(0.49 0.18 205)", dark2: "oklch(0.75 0.17 205)" },
  { key: "forest", label: "Rừng xanh", gradient: true, light: "oklch(0.47 0.15 160)", dark: "oklch(0.73 0.16 160)", light2: "oklch(0.49 0.15 205)", dark2: "oklch(0.76 0.16 205)" },

  { key: "navy", label: "Xanh navy", light: "oklch(0.306 0.091 257)", dark: "oklch(0.72 0.13 257)" },
  { key: "blue", label: "Xanh dương", light: "oklch(0.49 0.175 250)", dark: "oklch(0.7 0.18 250)" },
  { key: "teal", label: "Xanh mòng két", light: "oklch(0.48 0.13 195)", dark: "oklch(0.74 0.14 195)" },
  { key: "slate", label: "Đen than", light: "oklch(0.24 0.012 260)", dark: "oklch(0.93 0.006 260)" },
];

/**
 * Các mức mật độ trong phần Tuỳ chỉnh. Mật độ chỉ là `--density-spacing`, gắn vào đơn vị khoảng cách của Tailwind
 * nên mọi `p-*`, `gap-*`, `h-*`, `size-*` co giãn theo. `hint` là dòng chữ dưới nhãn.
 */
export const DENSITY_OPTIONS: Array<{
  key: Density;
  label: string;
  hint: string;
}> = [
  { key: "compact", label: "Gọn", hint: "85%" },
  { key: "comfortable", label: "Vừa", hint: "100%" },
  { key: "spacious", label: "Rộng", hint: "115%" },
];

export const RADIUS_OPTIONS: Array<{ key: Radius; label: string }> = [
  { key: "none", label: "0" },
  { key: "sm", label: "sm" },
  { key: "md", label: "md" },
  { key: "lg", label: "lg" },
  { key: "xl", label: "xl" },
];

const COLOR_PRESET_KEYS = COLOR_PRESETS.map((preset) => preset.key);
const RADIUS_KEYS = RADIUS_OPTIONS.map((option) => option.key);

function readStored<T extends string>(key: string, allowed: readonly T[], fallback: T): T {
  if (typeof window === "undefined") return fallback;
  try {
    const value = window.localStorage.getItem(key);
    return allowed.includes(value as T) ? (value as T) : fallback;
  } catch {
    // trình duyệt chặn lưu thì dùng giá trị mặc định
    return fallback;
  }
}

function writeStored(key: string, value: string) {
  try {
    window.localStorage.setItem(key, value);
  } catch {
    /* bỏ qua */
  }
}

export function getStoredMode(fallback: ThemeMode = DEFAULTS.mode): ThemeMode {
  return readStored(STORAGE_KEYS.mode, ["light", "dark", "system"] as const, fallback);
}

export function getStoredColorPreset(
  fallback: ColorPreset = DEFAULTS.colorPreset
): ColorPreset {
  return readStored(STORAGE_KEYS.colorPreset, COLOR_PRESET_KEYS, fallback);
}

export function getStoredRadius(fallback: Radius = DEFAULTS.radius): Radius {
  return readStored(STORAGE_KEYS.radius, RADIUS_KEYS, fallback);
}

export function getStoredSidebarTone(
  fallback: SidebarTone = DEFAULTS.sidebarTone
): SidebarTone {
  return readStored(STORAGE_KEYS.sidebarTone, ["dark", "light"] as const, fallback);
}

export function getStoredDensity(fallback: Density = DEFAULTS.density): Density {
  return readStored(
    STORAGE_KEYS.density,
    ["compact", "comfortable", "spacious"] as const,
    fallback
  );
}

export function prefersDark(): boolean {
  if (typeof window === "undefined" || !window.matchMedia) return false;
  return window.matchMedia("(prefers-color-scheme: dark)").matches;
}

export function resolveMode(mode: ThemeMode): ResolvedMode {
  if (mode === "system") return prefersDark() ? "dark" : "light";
  return mode;
}

/** Tắt hiệu ứng trong một khung hình để đổi sáng tối là đổi ngay, không mờ dần cả trang. */
function withoutTransitions(apply: () => void) {
  const root = document.documentElement;
  root.classList.add("theme-transition-suppressed");
  apply();
  window.requestAnimationFrame(() => {
    window.requestAnimationFrame(() => {
      root.classList.remove("theme-transition-suppressed");
    });
  });
}

export function applyMode(mode: ThemeMode) {
  const resolved = resolveMode(mode);
  withoutTransitions(() => {
    const root = document.documentElement;
    root.classList.toggle("dark", resolved === "dark");
    root.style.colorScheme = resolved;
  });
  writeStored(STORAGE_KEYS.mode, mode);
}

export function applyColorPreset(preset: ColorPreset) {
  document.documentElement.setAttribute("data-color-preset", preset);
  writeStored(STORAGE_KEYS.colorPreset, preset);
}

export function applyRadius(radius: Radius) {
  document.documentElement.setAttribute("data-radius", radius);
  writeStored(STORAGE_KEYS.radius, radius);
}

export function applySidebarTone(tone: SidebarTone) {
  document.documentElement.setAttribute("data-sidebar-tone", tone);
  writeStored(STORAGE_KEYS.sidebarTone, tone);
}

export function applyDensity(density: Density) {
  document.documentElement.setAttribute("data-density", density);
  writeStored(STORAGE_KEYS.density, density);
}

export function getStoredMotion(fallback: Motion = DEFAULTS.motion): Motion {
  return readStored(STORAGE_KEYS.motion, ["system", "on", "off"] as const, fallback);
}

function systemReducesMotion(): boolean {
  return typeof window !== "undefined" && !!window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
}

/** Ghi lựa chọn lên `<html data-motion>` và kết quả lên `data-reduce-motion`. */
export function applyMotion(motion: Motion) {
  const root = document.documentElement;
  const reduce = motion === "off" || (motion === "system" && systemReducesMotion());
  root.setAttribute("data-motion", motion);
  root.toggleAttribute("data-reduce-motion", reduce);
  writeStored(STORAGE_KEYS.motion, motion);
}

/** Có đang giảm chuyển động không, theo lựa chọn trong Tuỳ chỉnh. */
export function isMotionReduced(): boolean {
  return typeof document !== "undefined" && document.documentElement.hasAttribute("data-reduce-motion");
}
