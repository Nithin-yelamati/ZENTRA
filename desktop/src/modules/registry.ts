import type { IconType } from "react-icons";
import { LuGauge, LuCctv, LuHardDrive, LuVideo } from "react-icons/lu";
import type { ModuleId } from "../services/runtime";

export interface ModuleMeta {
  id: ModuleId;
  name: string;
  summary: string;
  icon: IconType;
  accent: "blue" | "violet" | "teal" | "coral";
  needs: string;
  limits?: string;
}

export const MODULES: ModuleMeta[] = [
  {
    id: "pc",
    name: "PC Control Panel",
    summary: "See CPU, memory and storage on your phone, and control volume, media and your chosen apps.",
    icon: LuGauge,
    accent: "blue",
    needs: "A paired phone or tablet with the ZENTRA app open.",
    limits: "Temperature appears only if your PC exposes a readable sensor.",
  },
  {
    id: "cam",
    name: "Security Camera",
    summary: "Watch a live feed, record clips to the phone and get alerts when motion is detected.",
    icon: LuCctv,
    accent: "violet",
    needs: "Camera permission on the phone. Keep it plugged in for long sessions.",
    limits: "Some phones stop the camera when the screen turns off.",
  },
  {
    id: "cloud",
    name: "Personal Cloud",
    summary: "Browse, upload and download files stored on the phone, over your own network.",
    icon: LuHardDrive,
    accent: "teal",
    needs: "A storage folder chosen on the phone.",
  },
  {
    id: "webcam",
    name: "Wireless Webcam",
    summary: "Use the phone camera in a ZENTRA preview window, or as a camera for other apps.",
    icon: LuVideo,
    accent: "coral",
    needs: "Camera permission on the phone.",
    limits: "Showing up as a camera in Zoom or Teams needs the optional virtual camera on Windows 11.",
  },
];

export const accentClasses: Record<ModuleMeta["accent"], { fg: string; soft: string; dot: string }> = {
  blue: { fg: "text-blue", soft: "bg-blue-soft", dot: "bg-blue" },
  violet: { fg: "text-violet", soft: "bg-violet-soft", dot: "bg-violet" },
  teal: { fg: "text-teal", soft: "bg-teal-soft", dot: "bg-teal" },
  coral: { fg: "text-coral", soft: "bg-coral-soft", dot: "bg-coral" },
};
