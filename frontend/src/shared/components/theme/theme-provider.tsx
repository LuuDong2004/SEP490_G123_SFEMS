"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type PropsWithChildren,
} from "react";

import {
  applyColorPreset,
  applyDensity,
  applyMotion,
  applyMode,
  applyRadius,
  applySidebarTone,
  DEFAULTS,
  getStoredColorPreset,
  getStoredDensity,
  getStoredMotion,
  getStoredMode,
  getStoredRadius,
  getStoredSidebarTone,
  resolveMode,
  type ColorPreset,
  type Density,
  type Motion,
  type Radius,
  type ResolvedMode,
  type SidebarTone,
  type ThemeMode,
} from "@/shared/lib/theme";

type ThemeProviderState = {
  /** Chế độ đang chọn, gồm cả `system`. */
  mode: ThemeMode;
  setMode: (mode: ThemeMode) => void;
  /** Chế độ thực tế khi chọn `system`. */
  resolvedMode: ResolvedMode;

  colorPreset: ColorPreset;
  setColorPreset: (preset: ColorPreset) => void;

  radius: Radius;
  setRadius: (radius: Radius) => void;

  sidebarTone: SidebarTone;
  setSidebarTone: (tone: SidebarTone) => void;

  density: Density;
  setDensity: (density: Density) => void;

  motion: Motion;
  setMotion: (motion: Motion) => void;

  /** Về các giá trị mặc định (`DEFAULTS`). */
  reset: () => void;

  /** Tên khác của `mode` và `setMode`, dùng cho các component có sẵn của refine-ui. */
  theme: ThemeMode;
  setTheme: (mode: ThemeMode) => void;
};

const ThemeProviderContext = createContext<ThemeProviderState | undefined>(
  undefined
);

export type ThemeProviderProps = PropsWithChildren<{
  defaultMode?: ThemeMode;
  defaultColorPreset?: ColorPreset;
  defaultRadius?: Radius;
  defaultSidebarTone?: SidebarTone;
  defaultDensity?: Density;
}>;

export function ThemeProvider({
  children,
  defaultMode = DEFAULTS.mode,
  defaultColorPreset = DEFAULTS.colorPreset,
  defaultRadius = DEFAULTS.radius,
  defaultSidebarTone = DEFAULTS.sidebarTone,
  defaultDensity = DEFAULTS.density,
}: ThemeProviderProps) {
  // Script trong index.html đã áp các giá trị này trước lần vẽ đầu. Đọc lại cùng nơi lưu để không bị nháy.
  const [mode, setModeState] = useState<ThemeMode>(
    () => getStoredMode(defaultMode)
  );
  const [colorPreset, setColorPresetState] = useState<ColorPreset>(
    () => getStoredColorPreset(defaultColorPreset)
  );
  const [radius, setRadiusState] = useState<Radius>(
    () => getStoredRadius(defaultRadius)
  );
  const [sidebarTone, setSidebarToneState] = useState<SidebarTone>(
    () => getStoredSidebarTone(defaultSidebarTone)
  );
  const [density, setDensityState] = useState<Density>(
    () => getStoredDensity(defaultDensity)
  );
  const [motion, setMotionState] = useState<Motion>(() => getStoredMotion());
  const [resolvedMode, setResolvedMode] = useState<ResolvedMode>(() =>
    resolveMode(mode)
  );

  // Áp lại khi mount, cho trường hợp không có script ở index.html (test).
  useEffect(() => {
    applyMode(mode);
    applyColorPreset(colorPreset);
    applyRadius(radius);
    applySidebarTone(sidebarTone);
    applyDensity(density);
    applyMotion(motion);
    setResolvedMode(resolveMode(mode));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Đang chọn `system` thì đổi theo hệ điều hành.
  useEffect(() => {
    if (mode !== "system" || !window.matchMedia) return;

    const query = window.matchMedia("(prefers-color-scheme: dark)");
    const onChange = () => {
      applyMode("system");
      setResolvedMode(resolveMode("system"));
    };

    query.addEventListener("change", onChange);
    return () => query.removeEventListener("change", onChange);
  }, [mode]);

  // Windows bật, tắt hiệu ứng lúc đang mở ứng dụng thì đổi theo.
  useEffect(() => {
    if (motion !== "system" || !window.matchMedia) return;
    const query = window.matchMedia("(prefers-reduced-motion: reduce)");
    const onChange = () => applyMotion("system");
    query.addEventListener("change", onChange);
    return () => query.removeEventListener("change", onChange);
  }, [motion]);

  const setMode = useCallback((next: ThemeMode) => {
    applyMode(next);
    setModeState(next);
    setResolvedMode(resolveMode(next));
  }, []);

  const setColorPreset = useCallback((next: ColorPreset) => {
    applyColorPreset(next);
    setColorPresetState(next);
  }, []);

  const setRadius = useCallback((next: Radius) => {
    applyRadius(next);
    setRadiusState(next);
  }, []);

  const setSidebarTone = useCallback((next: SidebarTone) => {
    applySidebarTone(next);
    setSidebarToneState(next);
  }, []);

  const setDensity = useCallback((next: Density) => {
    applyDensity(next);
    setDensityState(next);
  }, []);

  const setMotion = useCallback((next: Motion) => {
    applyMotion(next);
    setMotionState(next);
  }, []);

  const reset = useCallback(() => {
    setMode(DEFAULTS.mode);
    setColorPreset(DEFAULTS.colorPreset);
    setRadius(DEFAULTS.radius);
    setSidebarTone(DEFAULTS.sidebarTone);
    setDensity(DEFAULTS.density);
    setMotion(DEFAULTS.motion);
  }, [setColorPreset, setDensity, setMode, setMotion, setRadius, setSidebarTone]);

  const value = useMemo<ThemeProviderState>(
    () => ({
      mode,
      setMode,
      resolvedMode,
      colorPreset,
      setColorPreset,
      radius,
      setRadius,
      sidebarTone,
      setSidebarTone,
      density,
      setDensity,
      motion,
      setMotion,
      reset,
      theme: mode,
      setTheme: setMode,
    }),
    [
      mode,
      setMode,
      resolvedMode,
      colorPreset,
      setColorPreset,
      radius,
      setRadius,
      sidebarTone,
      setSidebarTone,
      density,
      setDensity,
      motion,
      setMotion,
      reset,
    ]
  );

  return (
    <ThemeProviderContext.Provider value={value}>
      {children}
    </ThemeProviderContext.Provider>
  );
}

export function useTheme() {
  const context = useContext(ThemeProviderContext);

  if (!context) {
    throw new Error("useTheme must be used within a ThemeProvider");
  }

  return context;
}

ThemeProvider.displayName = "ThemeProvider";
