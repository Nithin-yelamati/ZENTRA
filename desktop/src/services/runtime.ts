// The only path from the UI to real data (ADR-009). Inside Tauri it calls Rust commands.
// Anywhere else it reports that the runtime is unavailable; it never fabricates devices.

export type ModuleId = "pc" | "cam" | "cloud" | "webcam";

export interface Device {
  id: string; // first 16 hex chars of the pinned certificate fingerprint
  name: string;
  androidVersion: string;
  modules: ModuleId[];
  status: "online" | "offline" | "connecting";
  transport: "wifi" | "usb";
}

export interface ActivityItem {
  at: number;
  text: string;
  kind: "pair" | "connect" | "disconnect" | "error" | "module";
}

export type RuntimeState =
  | { kind: "unavailable"; reason: string }
  | { kind: "ready" }
  | { kind: "error"; message: string };

type Invoke = <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;

function tauriInvoke(): Invoke | null {
  const internals = (globalThis as any).__TAURI_INTERNALS__;
  return internals && typeof internals.invoke === "function" ? (internals.invoke as Invoke) : null;
}

export function runtimeState(): RuntimeState {
  return tauriInvoke()
    ? { kind: "ready" }
    : { kind: "unavailable", reason: "The ZENTRA desktop service isn't running. This window is a browser preview, so it can't find or pair devices." };
}

async function call<T>(cmd: string, args?: Record<string, unknown>): Promise<T> {
  const inv = tauriInvoke();
  if (!inv) throw new Error("runtime_unavailable");
  return inv<T>(cmd, args);
}

export const runtime = {
  listDevices: () => call<Device[]>("list_devices"),
  recentActivity: () => call<ActivityItem[]>("recent_activity"),
  startDiscovery: () => call<void>("start_discovery"),
  revokeDevice: (id: string) => call<void>("revoke_device", { id }),
};
