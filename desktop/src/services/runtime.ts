// The only path from the UI to real data (ADR-009). Inside the Tauri app it calls the
// Rust backend; in a plain browser it reports "unavailable" and never invents data.
import { invoke } from "@tauri-apps/api/core";
import { listen, type UnlistenFn } from "@tauri-apps/api/event";

export const inTauri = typeof window !== "undefined" && "__TAURI_INTERNALS__" in window;

export interface Status {
  running: boolean;
  error: string | null;
  port: number;
  pcName: string;
  deviceId: string;
  addresses: string[];
  pairingMode: boolean;
}

export interface Disk { mount: string; total: number; free: number }
export interface Stats {
  cpu: number;
  ramUsed: number;
  ramTotal: number;
  disks: Disk[];
  netRx: number;
  netTx: number;
  volume?: number;
  muted?: boolean;
}

export interface Device { fingerprint: string; id: string; name: string; pairedAt: number; online: boolean }
export interface Activity { at: number; kind: string; text: string }
export interface App { id: string; name: string; exe: string }

export type Step =
  | { type: "volume"; level: number }
  | { type: "mute"; muted: boolean }
  | { type: "media"; action: "play_pause" | "next" | "previous" | "stop" }
  | { type: "launch"; appId: string }
  | { type: "keys"; keys: string[] }
  | { type: "delay"; ms: number };
export interface Macro { id: string; name: string; steps: Step[] }

export type LinkEvent =
  | { kind: "pairingRequest"; code: string; peerName: string }
  | { kind: "pairingFinished"; ok: boolean; peerName: string; reason: string }
  | { kind: "connected" | "disconnected"; fingerprint: string; name: string }
  | { kind: "commandRan"; name: string; command: string; ok: boolean; detail: string };

function call<T>(cmd: string, args?: Record<string, unknown>): Promise<T> {
  if (!inTauri) return Promise.reject(new Error("runtime_unavailable"));
  return invoke<T>(cmd, args);
}

export const api = {
  status: () => call<Status>("get_status"),
  stats: () => call<Stats>("get_stats"),
  devices: () => call<Device[]>("list_devices"),
  revoke: (fingerprint: string) => call<void>("revoke_device", { fingerprint }),
  setPairingMode: (on: boolean) => call<void>("set_pairing_mode", { on }),
  respondPairing: (accept: boolean) => call<boolean>("respond_pairing", { accept }),
  apps: () => call<App[]>("list_apps"),
  addApp: (name: string, exe: string) => call<App>("add_app", { name, exe }),
  removeApp: (id: string) => call<void>("remove_app", { id }),
  macros: () => call<Macro[]>("list_macros"),
  saveMacro: (item: Macro) => call<Macro>("save_macro", { item }),
  deleteMacro: (id: string) => call<void>("delete_macro", { id }),
  test: (kind: "macro" | "app", id: string) => call<void>("test_control", { kind, id }),
  activity: () => call<Activity[]>("recent_activity"),
};

export async function on<T>(event: string, cb: (payload: T) => void): Promise<UnlistenFn> {
  if (!inTauri) return () => {};
  return listen<T>(event, (e) => cb(e.payload));
}

export function errorText(e: unknown): string {
  if (e instanceof Error) return e.message === "runtime_unavailable" ? "The ZENTRA desktop app isn't running." : e.message;
  return String(e);
}

export function bytes(n: number): string {
  const u = ["B", "KB", "MB", "GB", "TB"];
  let i = 0;
  while (n >= 1024 && i < u.length - 1) { n /= 1024; i++; }
  return `${n >= 100 || i === 0 ? n.toFixed(0) : n.toFixed(1)} ${u[i]}`;
}
