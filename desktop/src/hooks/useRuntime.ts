import { useEffect, useState } from "react";
import { runtime, runtimeState, type ActivityItem, type Device, type RuntimeState } from "../services/runtime";

export interface RuntimeData {
  state: RuntimeState;
  devices: Device[];
  activity: ActivityItem[];
  loading: boolean;
}

/** Loads devices and activity from the desktop runtime. Empty arrays mean "none", never "sample". */
export function useRuntime(): RuntimeData {
  const initial = runtimeState();
  const [data, setData] = useState<RuntimeData>({ state: initial, devices: [], activity: [], loading: initial.kind === "ready" });
  useEffect(() => {
    if (initial.kind !== "ready") return;
    let alive = true;
    Promise.all([runtime.listDevices(), runtime.recentActivity()])
      .then(([devices, activity]) => alive && setData({ state: initial, devices, activity, loading: false }))
      .catch((e: unknown) => alive && setData({ state: { kind: "error", message: String(e) }, devices: [], activity: [], loading: false }));
    return () => { alive = false; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  return data;
}
