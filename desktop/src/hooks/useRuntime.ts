import { useCallback, useEffect, useState } from "react";
import { api, inTauri, on, type Activity, type Device, type Stats, type Status } from "../services/runtime";

/** Status, devices and activity, refreshed by backend events (no polling). */
export function useRuntime() {
  const [status, setStatus] = useState<Status | null>(null);
  const [devices, setDevices] = useState<Device[]>([]);
  const [activity, setActivity] = useState<Activity[]>([]);
  const [error, setError] = useState<string | null>(null);

  const refresh = useCallback(async () => {
    if (!inTauri) return;
    try {
      const s = await api.status();
      setStatus(s);
      setActivity(await api.activity());
      if (s.running) setDevices(await api.devices());
      setError(null);
    } catch (e) {
      setError(String(e));
    }
  }, []);

  useEffect(() => {
    refresh();
    const subs = [
      on("zentra-status", refresh),
      on("zentra-devices", refresh),
      on<Activity>("zentra-activity", (a) => setActivity((prev) => [a, ...prev].slice(0, 50))),
    ];
    return () => { subs.forEach((p) => p.then((u) => u())); };
  }, [refresh]);

  return { status, devices, activity, error, refresh, available: inTauri };
}

/** Live PC stats while the dashboard is visible (local IPC, 1 Hz, paused when hidden). */
export function useStats(enabled: boolean) {
  const [stats, setStats] = useState<Stats | null>(null);
  useEffect(() => {
    if (!enabled || !inTauri) return;
    let alive = true;
    const tick = async () => {
      if (document.visibilityState !== "visible") return;
      try { const s = await api.stats(); if (alive) setStats(s); } catch { /* shown via status */ }
    };
    tick();
    const t = setInterval(tick, 1000);
    return () => { alive = false; clearInterval(t); };
  }, [enabled]);
  return stats;
}

export type RuntimeData = ReturnType<typeof useRuntime>;
